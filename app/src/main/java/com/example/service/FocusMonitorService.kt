package com.example.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.FocusLockApplication
import com.example.MainActivity
import com.example.R
import com.example.domain.BlockDecision
import com.example.domain.DayWindowCalculator
import com.example.domain.MonitorEngineState
import com.example.domain.WarningKind
import com.example.domain.WarningTrigger
import com.example.ui.overlay.BlockOverlayUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Screen-aware specialUse foreground service that samples UsageStatsManager.queryEvents
 * about once per second while the screen is on, enforces the blocking overlay via
 * BlockOverlayManager, and stops polling/dismisses overlays cleanly when the screen turns off.
 */
class FocusMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var pollingJob: Job? = null
    private var lastNotificationText: String = ""
    private var lastRevokedAlertMessage: String? = null
    private var receiversRegistered = false

    @Volatile
    private var dismissedPackageName: String? = null

    @Volatile
    private var dismissedAtElapsedMs: Long = 0L

    private val repository by lazy {
        (application as FocusLockApplication).container.focusRepository
    }

    private val overlayManager by lazy {
        BlockOverlayManager(
            context = this,
            onOverlayDismissedByUser = { pkg ->
                dismissedPackageName = pkg
                dismissedAtElapsedMs = SystemClock.elapsedRealtime()
            },
        )
    }

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    overlayManager.dismiss()
                    repository.setScreenInteractive(false)
                    stopPollingLoop(persistFinal = true)
                }

                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT,
                -> {
                    repository.setScreenInteractive(true)
                    startPollingLoop()
                }

                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_DATE_CHANGED,
                -> {
                    dismissedPackageName = null
                    serviceScope.launch {
                        val updated = repository.refreshUsageSnapshot(
                            forcePersist = true,
                            screenInteractive = isScreenInteractive(),
                        )
                        applyBlockDecision(repository.blockDecision.value)
                        updateNotificationIfChanged(updated)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
        registerSystemReceivers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            overlayManager.dismiss()
            serviceScope.launch {
                repository.setMonitoringEnabled(false)
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val initialNotification = buildNotification(repository.engineState.value)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, initialNotification)
            }
        } catch (_: SecurityException) {
            repository.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        } catch (_: IllegalStateException) {
            repository.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        } catch (e: RuntimeException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                repository.setServiceRunning(false)
                stopSelf()
                return START_NOT_STICKY
            }
            throw e
        }

        repository.setServiceRunning(true)
        val interactive = isScreenInteractive()
        repository.setScreenInteractive(interactive)

        if (interactive) {
            startPollingLoop()
        } else {
            overlayManager.dismiss()
            serviceScope.launch {
                val snapshot = repository.refreshUsageSnapshot(forcePersist = true, screenInteractive = false)
                updateNotificationIfChanged(snapshot)
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        overlayManager.dismiss()
        stopPollingLoop(persistFinal = true)
        unregisterSystemReceivers()
        repository.setServiceRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startPollingLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = serviceScope.launch {
            while (isActive && isScreenInteractive()) {
                val state = repository.refreshUsageSnapshot(
                    forcePersist = false,
                    screenInteractive = true,
                )
                applyBlockDecision(repository.blockDecision.value)
                dispatchPendingWarnings(repository.pendingWarnings.value)
                updateNotificationIfChanged(state)
                delay(POLL_INTERVAL_MS)
            }
            overlayManager.dismiss()
        }
    }

    private fun applyBlockDecision(decision: BlockDecision) {
        when (decision) {
            is BlockDecision.Allow -> {
                dismissedPackageName = null
                overlayManager.dismiss()
                val revoked = decision.revokedPermissionMessage
                if (!revoked.isNullOrBlank()) {
                    postRevokedPermissionAlertOnce(revoked)
                } else {
                    clearRevokedPermissionAlert()
                }
            }

            is BlockDecision.Block -> {
                clearRevokedPermissionAlert()
                val nowElapsed = SystemClock.elapsedRealtime()
                val inHomeTransitionGrace = dismissedPackageName == decision.packageName &&
                    (nowElapsed - dismissedAtElapsedMs) in 0L..HOME_TRANSITION_GRACE_MS
                if (inHomeTransitionGrace) {
                    return
                }
                val appLabel = repository.installedAppsProvider.resolveLabel(decision.packageName)
                val shown = overlayManager.showOrUpdate(
                    BlockOverlayUiState(
                        packageName = decision.packageName,
                        appLabel = appLabel,
                        millisUntilReset = decision.millisUntilReset,
                        triggeredRuleName = decision.triggeredRuleName,
                        sourceKind = decision.sourceKind,
                        endsLabel = decision.endsLabel,
                    ),
                )
                if (!shown) {
                    overlayManager.dismiss()
                    postRevokedPermissionAlertOnce(
                        "Display over other apps was turned off. App blocking is paused.",
                    )
                }
            }
        }
    }

    private fun stopPollingLoop(persistFinal: Boolean) {
        pollingJob?.cancel()
        pollingJob = null
        if (persistFinal) {
            serviceScope.launch {
                repository.refreshUsageSnapshot(
                    forcePersist = true,
                    screenInteractive = isScreenInteractive(),
                )
            }
        }
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm?.isInteractive ?: true
    }

    private fun registerSystemReceivers() {
        if (receiversRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiversRegistered = true
    }

    private fun unregisterSystemReceivers() {
        if (!receiversRegistered) return
        try {
            unregisterReceiver(systemStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered.
        }
        receiversRegistered = false
    }

    private fun ensureNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val monitorChannel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notif_channel_monitor_desc)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        val alertsChannel = NotificationChannel(
            ALERTS_CHANNEL_ID,
            "Permission & limit alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Alerts if a required permission is turned off while blocking is active."
        }
        manager.createNotificationChannel(monitorChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    private fun postRevokedPermissionAlertOnce(message: String) {
        if (lastRevokedAlertMessage == message) return
        lastRevokedAlertMessage = message
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_monitor_shield)
            .setContentTitle("FocusLock needs attention")
            .setContentText(message)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(ALERT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS may also be denied; Home shows the prompt safely.
        }
    }

    private fun clearRevokedPermissionAlert() {
        if (lastRevokedAlertMessage == null) return
        lastRevokedAlertMessage = null
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(ALERT_NOTIFICATION_ID)
    }

    private suspend fun dispatchPendingWarnings(warnings: List<WarningTrigger>) {
        if (warnings.isEmpty()) return
        val manager = getSystemService(NotificationManager::class.java)
        val openAppIntent = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        for (warning in warnings) {
            val title = when (warning.kind) {
                WarningKind.EIGHTY_PERCENT -> "80% of ${warning.limitName} used"
                WarningKind.ONE_MINUTE_LEFT -> "1 minute left for ${warning.limitName}"
            }
            val body = "${DayWindowCalculator.formatCountdown(warning.remainingMs)} remaining before today's limit."
            val notifId = 2000 + (warning.dedupeKey.hashCode() and 0x7FFF)
            val notification = NotificationCompat.Builder(this, ALERTS_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_monitor_shield)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(openAppIntent)
                .setAutoCancel(true)
                .build()
            try {
                manager?.notify(notifId, notification)
            } catch (_: SecurityException) {
                // Continue safely if notifications permission is revoked.
            }
        }
        repository.markWarningsSent(warnings)
    }

    private fun buildNotification(state: MonitorEngineState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FocusMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val contentText = notificationBodyText(state)
        lastNotificationText = contentText

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_monitor_shield)
            .setContentTitle(getString(R.string.notif_monitor_title))
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.notif_monitor_stop_action), stopIntent)
            .build()
    }

    private fun updateNotificationIfChanged(state: MonitorEngineState) {
        val body = notificationBodyText(state)
        if (body == lastNotificationText) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(NOTIFICATION_ID, buildNotification(state))
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS may be revoked at runtime; continue safely without crashing.
        }
    }

    private fun notificationBodyText(state: MonitorEngineState): String {
        val health = repository.permissionChecker.checkHealth()
        if (!health.hasUsageAccess) {
            return getString(R.string.notif_monitor_permission_needed)
        }
        val activeLabel = state.primaryForegroundLabel
        val activePkg = state.primaryForegroundPackage
        return if (!activeLabel.isNullOrBlank() && !activePkg.isNullOrBlank()) {
            val activeMs = state.appUsages.firstOrNull { it.packageName == activePkg }?.usageTodayMs ?: 0L
            getString(
                R.string.notif_monitor_active_app,
                activeLabel,
                DayWindowCalculator.formatDuration(activeMs),
            )
        } else {
            getString(R.string.notif_monitor_idle)
        }
    }

    companion object {
        const val CHANNEL_ID = "focuslock_monitor"
        const val ALERTS_CHANNEL_ID = "focuslock_alerts"
        const val NOTIFICATION_ID = 1001
        const val ALERT_NOTIFICATION_ID = 1002
        const val ACTION_START = "com.aistudio.focuslock.action.START_MONITOR"
        const val ACTION_STOP = "com.aistudio.focuslock.action.STOP_MONITOR"
        private const val POLL_INTERVAL_MS = 1_000L
        private const val HOME_TRANSITION_GRACE_MS = 1_500L

        fun start(context: Context): Boolean {
            val intent = Intent(context, FocusMonitorService::class.java).apply {
                action = ACTION_START
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                false
            } catch (e: RuntimeException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                    false
                } else {
                    false
                }
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, FocusMonitorService::class.java))
            } catch (_: RuntimeException) {
                // Safe no-op if service is already gone.
            }
        }
    }
}

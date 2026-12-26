package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.FocusLockApplication
import com.example.service.FocusMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores monitoring cleanly after reboot, app updates, wall-clock edits, or time-zone changes.
 */
class SystemEventReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val app = context.applicationContext as? FocusLockApplication ?: return
        val pendingResult = goAsync()
        val repository = app.container.focusRepository

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefs = repository.currentPreferences()
                val health = repository.refreshPermissionHealth()
                repository.refreshUsageSnapshot(forcePersist = true)

                if (prefs.monitoringEnabled && health.hasUsageAccess) {
                    FocusMonitorService.start(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}

package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.ui.overlay.BlockOverlayContent
import com.example.ui.overlay.BlockOverlayUiState
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Manages the lifecycle and WindowManager attachment of the full-screen blocking overlay.
 *
 * Fail-safe guarantees:
 * - Always runs WindowManager mutations on the main thread.
 * - Attaches proper Lifecycle, SavedStateRegistry, and ViewModelStore owners.
 * - Handles Back key events cleanly by sending the user Home and dismissing.
 * - Never leaves a stale view stuck on screen if permissions are revoked or service stops.
 */
class BlockOverlayManager(
    private val context: Context,
    private val onOverlayDismissedByUser: (packageName: String) -> Unit = {},
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager: WindowManager? = context.getSystemService(WindowManager::class.java)
    private val overlayState = MutableStateFlow<BlockOverlayUiState?>(null)

    @Volatile
    private var rootView: View? = null

    @Volatile
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    @Volatile
    var currentPackageName: String? = null
        private set

    val isShowing: Boolean
        get() = rootView != null

    /**
     * Shows or updates the blocking overlay. Returns false if the overlay could not be
     * displayed (e.g., SYSTEM_ALERT_WINDOW revoked), so the caller can notify the user safely.
     */
    fun showOrUpdate(state: BlockOverlayUiState): Boolean {
        if (!canDrawOverlaysSafe()) {
            dismiss()
            return false
        }
        overlayState.value = state
        currentPackageName = state.packageName

        if (Looper.myLooper() == Looper.getMainLooper()) {
            return attachIfNeeded()
        }

        mainHandler.post {
            if (overlayState.value != null) {
                if (!attachIfNeeded()) {
                    dismissInternal()
                }
            }
        }
        return true
    }

    fun dismiss() {
        currentPackageName = null
        overlayState.value = null
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dismissInternal()
        } else {
            mainHandler.post { dismissInternal() }
        }
    }

    fun goHomeAndDismiss() {
        val blockedPkg = currentPackageName
        launchHome()
        dismiss()
        if (blockedPkg != null) {
            onOverlayDismissedByUser(blockedPkg)
        }
    }

    private fun attachIfNeeded(): Boolean {
        if (rootView != null) return true
        val wm = windowManager ?: return false
        if (!canDrawOverlaysSafe()) return false

        return try {
            val owner = OverlayLifecycleOwner()
            val container = BackInterceptFrameLayout(context) { goHomeAndDismiss() }
            val composeView = ComposeView(context).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setViewTreeLifecycleOwner(owner)
                setViewTreeSavedStateRegistryOwner(owner)
                setViewTreeViewModelStoreOwner(owner)
                setContent {
                    val current by overlayState.collectAsState()
                    val rendered = current ?: return@setContent
                    BlockOverlayContent(
                        state = rendered,
                        onGoHome = { goHomeAndDismiss() },
                    )
                }
            }

            // Mirror owners onto the wrapper too so any subtree lookup finds them reliably.
            container.setViewTreeLifecycleOwner(owner)
            container.setViewTreeSavedStateRegistryOwner(owner)
            container.setViewTreeViewModelStoreOwner(owner)
            container.isFocusable = true
            container.isFocusableInTouchMode = true
            container.addView(
                composeView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                screenOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                title = "FocusLockOverlay"
            }

            owner.start()
            wm.addView(container, params)
            container.requestFocus()
            rootView = container
            lifecycleOwner = owner
            true
        } catch (_: SecurityException) {
            dismissInternal()
            false
        } catch (_: WindowManager.BadTokenException) {
            dismissInternal()
            false
        } catch (_: RuntimeException) {
            dismissInternal()
            false
        }
    }

    private fun dismissInternal() {
        val view = rootView
        val owner = lifecycleOwner
        rootView = null
        lifecycleOwner = null
        currentPackageName = null

        if (view != null) {
            try {
                windowManager?.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // View was already detached by the system.
            } catch (_: RuntimeException) {
                // Safe fail-closed cleanup.
            }
        }
        owner?.destroy()
    }

    private fun canDrawOverlaysSafe(): Boolean {
        return try {
            Settings.canDrawOverlays(context)
        } catch (_: RuntimeException) {
            false
        }
    }

    private fun launchHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        try {
            context.startActivity(homeIntent)
        } catch (_: RuntimeException) {
            // Safe no-op; overlay is still dismissed so the user is never trapped.
        }
    }

    private class BackInterceptFrameLayout(
        context: Context,
        private val onBackPressed: () -> Unit,
    ) : FrameLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                onBackPressed()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }
}

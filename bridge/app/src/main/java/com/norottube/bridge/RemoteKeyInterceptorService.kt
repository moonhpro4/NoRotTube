package com.norottube.bridge

import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Two ways to catch the remote's YouTube button, whichever the TV firmware uses:
 *  1. the key itself (learned in Bridge Setup)  -> consumed, NoRot Tube opens
 *  2. the app the TV opens for it (e.g. FlareHub's YouTube) -> NoRot Tube opens on top at once
 */
class RemoteKeyInterceptorService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastRedirect = 0L

    private val navKeys = setOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BACK,
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
        KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_POWER
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        BridgeState.serviceConnected = true
        BridgeState.version++
    }

    override fun onUnbind(intent: Intent?): Boolean {
        BridgeState.serviceConnected = false
        BridgeState.version++
        return super.onUnbind(intent)
    }

    private fun launcherPackage(): String? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    }

    private fun ignorable(pkg: String): Boolean =
        pkg == packageName || pkg == Launcher.TARGET_PKG || pkg == "com.android.systemui" || pkg == "android" ||
            pkg.contains("inputmethod") || pkg.contains("keyboard") || pkg == launcherPackage()

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val id = "$code:${event.scanCode}"
        val cfg = Config(this)

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && code !in navKeys) {
            BridgeState.addKey(BridgeState.Key(code, event.scanCode))
            if (BridgeState.isLearning()) {
                cfg.addKey(id)
                BridgeState.learnedText = "Remote key $id saved"
            }
        }
        if (id in cfg.keys()) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) redirect(null)
            return true // the TV's own YouTube never sees this key
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (ignorable(pkg)) return
        BridgeState.addWin(BridgeState.Win(pkg, event.className?.toString() ?: ""))

        val cfg = Config(this)
        if (BridgeState.isLearning()) {
            cfg.addRedirect(pkg)
            BridgeState.learnedText = (BridgeState.learnedText + "  App $pkg saved").trim()
        }
        if (pkg in cfg.redirects()) redirect(pkg)
    }

    private fun redirect(pkg: String?) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRedirect < 2000) return
        lastRedirect = now
        try {
            Launcher.open(this)
        } catch (_: Throwable) {
        }
        if (pkg != null) {
            // once NoRot Tube is in front, stop the TV's own YouTube from lingering in the background
            handler.postDelayed({
                try {
                    (getSystemService(ACTIVITY_SERVICE) as ActivityManager).killBackgroundProcesses(pkg)
                } catch (_: Throwable) {
                }
            }, 1500)
        }
    }

    override fun onInterrupt() {}
}

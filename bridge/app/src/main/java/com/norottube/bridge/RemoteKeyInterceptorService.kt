package com.norottube.bridge

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class RemoteKeyInterceptorService : AccessibilityService() {
    // Common OEM "YouTube" / shortcut keys. An extra code can be stored in prefs "bridge"/"extra_key".
    private val keys = setOf(
        KeyEvent.KEYCODE_PROG_RED,
        KeyEvent.KEYCODE_BUTTON_1,
        KeyEvent.KEYCODE_PROG_GREEN,
        KeyEvent.KEYCODE_PROG_YELLOW,
        KeyEvent.KEYCODE_PROG_BLUE
    )

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val extra = getSharedPreferences("bridge", MODE_PRIVATE).getInt("extra_key", -1)
        if (event.keyCode in keys || event.keyCode == extra) {
            if (event.action == KeyEvent.ACTION_UP) {
                try {
                    Launcher.open(this)
                } catch (_: Throwable) {
                }
            }
            return true
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}

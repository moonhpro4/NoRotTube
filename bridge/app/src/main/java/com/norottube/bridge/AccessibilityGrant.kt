package com.norottube.bridge

import android.content.ContentResolver
import android.content.Context
import android.provider.Settings

/**
 * Turns the accessibility service on/off by writing the system setting directly, bypassing the
 * Settings app entirely. Needs the WRITE_SECURE_SETTINGS permission, granted once over ADB:
 *   adb shell pm grant com.norottube.bridge android.permission.WRITE_SECURE_SETTINGS
 * This works even when the TV's Settings app is locked down by the firmware (e.g. Wisdom Share).
 */
object AccessibilityGrant {
    private const val SERVICE = "com.norottube.bridge/com.norottube.bridge.RemoteKeyInterceptorService"

    fun hasPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun isEnabled(resolver: ContentResolver): Boolean {
        val enabled = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
        return enabled.split(':').any { it.equals(SERVICE, ignoreCase = true) }
    }

    /** Returns null on success, otherwise a message to show. */
    fun enable(ctx: Context): String? {
        if (!hasPermission(ctx)) return "Permission not granted yet. Run the adb command below, then try again."
        val resolver = ctx.contentResolver
        val current = (Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: "")
            .split(':').filter { it.isNotBlank() && !it.equals(SERVICE, ignoreCase = true) }
        val next = (current + SERVICE).joinToString(":")
        return try {
            Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, next)
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            null
        } catch (t: Throwable) {
            "Could not write the setting: ${t.message}"
        }
    }
}

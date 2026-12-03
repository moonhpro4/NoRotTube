package com.norottube.bridge

import android.content.Context
import android.content.Intent

object Launcher {
    const val TARGET_PKG = "com.norottube.tv"
    private const val SPLASH = "com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity"

    /** Opens NoRot Tube's home screen. Returns null on success, otherwise a readable error. */
    fun open(ctx: Context): String? {
        var error = "NoRot Tube ($TARGET_PKG) is not installed"
        val attempts: List<() -> Intent?> = listOf(
            { Intent().setClassName(TARGET_PKG, SPLASH) },
            { ctx.packageManager.getLaunchIntentForPackage(TARGET_PKG) },
            { ctx.packageManager.getLeanbackLaunchIntentForPackage(TARGET_PKG) }
        )
        for (attempt in attempts) {
            try {
                val intent = attempt() ?: continue
                intent.action = Intent.ACTION_MAIN
                intent.addCategory(Intent.CATEGORY_LAUNCHER)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                ctx.startActivity(intent)
                return null
            } catch (t: Throwable) {
                error = "${t.javaClass.simpleName}: ${t.message}"
            }
        }
        return error
    }
}

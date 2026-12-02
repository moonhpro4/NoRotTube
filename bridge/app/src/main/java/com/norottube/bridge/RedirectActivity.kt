package com.norottube.bridge

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

const val TARGET_PKG = "com.norottube.tv"

class RedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launchTarget(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchTarget(intent)
        finish()
    }

    private fun launchTarget(src: Intent?) {
        val data = src?.data
        val out = if (data != null && src.action == Intent.ACTION_VIEW) {
            Intent(Intent.ACTION_VIEW, data).setPackage(TARGET_PKG)
        } else {
            packageManager.getLaunchIntentForPackage(TARGET_PKG)
        }
        if (out == null) {
            Toast.makeText(this, "App not installed", Toast.LENGTH_LONG).show()
            return
        }
        out.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        try { startActivity(out) } catch (e: Exception) {
            Toast.makeText(this, "Could not open app", Toast.LENGTH_LONG).show()
        }
    }
}

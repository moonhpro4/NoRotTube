package com.norottube.bridge

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Invisible activity: whatever launched it (menu tile, YouTube link, remote button) just opens NoRot Tube.
 * The link itself is dropped on purpose: Kids Mode must never open a video straight from outside.
 */
class RedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forward()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        forward()
    }

    private fun forward() {
        try {
            val error = Launcher.open(this)
            if (error != null) Toast.makeText(this, error, Toast.LENGTH_LONG).show()
        } catch (t: Throwable) {
            Toast.makeText(this, "Bridge error: ${t.javaClass.simpleName}: ${t.message}", Toast.LENGTH_LONG).show()
        } finally {
            finish()
        }
    }
}

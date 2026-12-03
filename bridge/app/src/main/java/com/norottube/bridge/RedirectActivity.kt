package com.norottube.bridge

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * Shows a plain black "Opening YouTube..." screen, waits until it is really on top, then opens NoRot Tube.
 * (Android 15 silently blocks launches made before the caller is visible, which looked like
 * "goes black, then back to the launcher".) The incoming link is ignored on purpose.
 */
class RedirectActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private var launched = false
    private var leftScreen = false
    private lateinit var status: TextView
    private lateinit var box: LinearLayout

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(dp(48), dp(32), dp(48), dp(32))
        }
        status = TextView(this).apply {
            text = "Opening YouTube..."
            setTextColor(Color.WHITE)
            textSize = 26f
            gravity = Gravity.CENTER
        }
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        root.addView(status)
        root.addView(box)
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (!launched) handler.postDelayed({ launch() }, 300)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launched = false
        leftScreen = false
        handler.postDelayed({ launch() }, 300)
    }

    override fun onPause() {
        super.onPause()
        if (launched) leftScreen = true
    }

    override fun onStop() {
        super.onStop()
        if (leftScreen) finish() // NoRot Tube is now in front
    }

    private fun launch() {
        if (isFinishing) return
        launched = true
        leftScreen = false
        box.visibility = View.GONE
        status.text = "Opening YouTube..."

        val error = try {
            Launcher.open(this)
        } catch (t: Throwable) {
            "${t.javaClass.simpleName}: ${t.message}"
        }
        if (error != null) {
            showProblem(error)
            return
        }
        // If we are still in front a moment later, Android blocked the launch without telling us.
        handler.postDelayed({
            if (!leftScreen && !isFinishing) {
                showProblem("Android did not allow Bridge to open NoRot Tube.\nTry again, or tap \"Allow display over other apps\".")
            }
        }, 1800)
    }

    private fun showProblem(message: String) {
        status.text = message
        box.removeAllViews()

        fun button(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(dp(320), dp(52)).also { it.topMargin = dp(10) }
        }

        val retry = button("Try again") { launch() }
        box.addView(retry)
        box.addView(button("Allow display over other apps") {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (t: Throwable) {
                Toast.makeText(
                    this,
                    "Not available on this TV. Via ADB: appops set $packageName SYSTEM_ALERT_WINDOW allow",
                    Toast.LENGTH_LONG
                ).show()
            }
        })
        box.addView(button("Close") { finish() })
        box.visibility = View.VISIBLE
        retry.requestFocus()
    }
}

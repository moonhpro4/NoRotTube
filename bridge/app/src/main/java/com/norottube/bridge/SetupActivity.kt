package com.norottube.bridge

import android.app.Activity
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Parent screen: enable the service, learn the remote's YouTube button, pick which TV app to redirect. */
class SetupActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var list: LinearLayout
    private lateinit var countdown: TextView
    private var lastSignature = ""

    private val tick = object : Runnable {
        override fun run() {
            val left = BridgeState.learnLeftMs()
            countdown.text = if (left > 0) "Listening... press the YouTube button on the remote now (${(left + 999) / 1000} s)"
            else BridgeState.learnedText
            val sig = signature()
            if (sig != lastSignature) {
                lastSignature = sig
                build()
            }
            handler.postDelayed(this, 700)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun serviceEnabled(): Boolean {
        return BridgeState.serviceConnected || AccessibilityGrant.isEnabled(contentResolver)
    }

    private fun signature(): String {
        val c = Config(this)
        return "${BridgeState.version}|${serviceEnabled()}|${BridgeState.isLearning()}|${c.keys().sorted()}|${c.redirects().sorted()}"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#111111")); isFillViewport = true }
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(28), dp(48), dp(28))
        }
        scroll.addView(list)
        setContentView(scroll)
        countdown = TextView(this)
    }

    override fun onResume() {
        super.onResume()
        lastSignature = ""
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    private fun text(s: String, size: Float = 16f, color: Int = Color.WHITE, top: Int = 6) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); setPadding(0, dp(top), 0, dp(2))
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)).also { it.topMargin = dp(6) }
    }

    private fun build() {
        val cfg = Config(this)
        list.removeAllViews()
        list.addView(text("Bridge Setup (parents)", 28f, Color.WHITE, 0))
        list.addView(text("Makes the remote's YouTube button open NoRot Tube instead of the TV's own YouTube.", 15f, Color.parseColor("#BBBBBB")))

        // step 1 -- zero-ADB: jump straight into Android's own Settings screens by intent,
        // bypassing the Wisdom Share launcher entirely (it only hides the gear icon, the
        // underlying Settings app is still there).
        list.addView(text("1. Turn on the \"YouTube button\" accessibility service", 20f, Color.WHITE, 18))
        list.addView(text(if (serviceEnabled()) "Status: ON" else "Status: OFF — follow the two steps below once.", 14f,
            if (serviceEnabled()) Color.parseColor("#2FBF71") else Color.parseColor("#F0A020")))

        list.addView(text("Step A — only needed if step B shows a “restricted setting” warning:", 14f, Color.parseColor("#BBBBBB"), 10))
        list.addView(text("Opens Bridge's app info screen directly (works even though Wisdom Share hides Settings). Tap the ⋮ menu in the top corner, then “Allow restricted settings”.", 13f, Color.parseColor("#999999")))
        list.addView(button("Open Bridge's app info") {
            try {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (t: Throwable) {
                Toast.makeText(this, "Could not open it: ${t.message}", Toast.LENGTH_LONG).show()
            }
        })

        list.addView(text("Step B — turn the service on:", 14f, Color.parseColor("#BBBBBB"), 14))
        list.addView(text("Opens Android's real Accessibility settings. Find “YouTube button” (it may be under “Downloaded apps”) and turn it on.", 13f, Color.parseColor("#999999")))
        list.addView(button("Open Accessibility settings") {
            try {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (t: Throwable) {
                Toast.makeText(this, "Not available on this TV: ${t.message}", Toast.LENGTH_LONG).show()
            }
        })

        if (AccessibilityGrant.hasPermission(this)) {
            list.addView(text("Advanced (ADB already granted on this device):", 13f, Color.parseColor("#777777"), 14))
            list.addView(button("Enable automatically") {
                val err = AccessibilityGrant.enable(this)
                Toast.makeText(this, err ?: "Enabled.", Toast.LENGTH_LONG).show()
                lastSignature = ""
            })
        }

        // step 2
        list.addView(text("2. Learn the YouTube button", 20f, Color.WHITE, 18))
        list.addView(text("Tap the button below, then press the YouTube button on the remote once. Bridge remembers the key and the app the TV opens.", 14f, Color.parseColor("#BBBBBB")))
        list.addView(button("Learn the YouTube button (15 s)") { BridgeState.startLearning(15_000) })
        countdown = text("", 15f, Color.parseColor("#7CC4FF"))
        list.addView(countdown)

        // saved
        list.addView(text("Saved", 20f, Color.WHITE, 18))
        val keys = cfg.keys(); val apps = cfg.redirects()
        if (keys.isEmpty() && apps.isEmpty()) list.addView(text("Nothing saved yet.", 14f, Color.parseColor("#999999")))
        for (k in keys.sorted()) list.addView(row("Remote key $k", "Remove") { cfg.removeKey(k); lastSignature = "" })
        for (a in apps.sorted()) list.addView(row("Redirect app $a", "Remove") { cfg.removeRedirect(a); lastSignature = "" })

        // seen
        val wins = BridgeState.recentWins(); val ks = BridgeState.recentKeys()
        list.addView(text("Seen recently", 20f, Color.WHITE, 18))
        if (wins.isEmpty() && ks.isEmpty()) list.addView(text("Nothing yet. Press the remote's YouTube button, then come back here.", 14f, Color.parseColor("#999999")))
        for (w in wins) if (w.pkg !in apps) list.addView(row("App opened: ${w.pkg}", "Redirect") { cfg.addRedirect(w.pkg); lastSignature = "" })
        for (k in ks) { val id = "${k.code}:${k.scan}"; if (id !in keys) list.addView(row("Key pressed: $id (${android.view.KeyEvent.keyCodeToString(k.code)})", "Use this key") { cfg.addKey(id); lastSignature = "" }) }

        // installed lookalikes
        list.addView(text("Apps on this TV that look like YouTube", 20f, Color.WHITE, 18))
        val keywords = listOf("youtube", "flare", "wisdom")
        val found = packageManager.getInstalledApplications(0).filter { ai ->
            ai.packageName != packageName && ai.packageName != Launcher.TARGET_PKG &&
                keywords.any { ai.packageName.contains(it, true) || packageManager.getApplicationLabel(ai).toString().contains(it, true) }
        }.take(12)
        if (found.isEmpty()) list.addView(text("None found.", 14f, Color.parseColor("#999999")))
        for (ai in found) {
            val label = packageManager.getApplicationLabel(ai).toString()
            val system = if (ai.flags and ApplicationInfo.FLAG_SYSTEM != 0) " [system]" else ""
            if (ai.packageName in apps) list.addView(row("$label (${ai.packageName})$system", "Remove") { cfg.removeRedirect(ai.packageName); lastSignature = "" })
            else list.addView(row("$label (${ai.packageName})$system", "Redirect") { cfg.addRedirect(ai.packageName); lastSignature = "" })
        }

        // test
        list.addView(text("3. Test", 20f, Color.WHITE, 18))
        list.addView(button("Open NoRot Tube now") {
            val err = Launcher.open(this)
            if (err != null) Toast.makeText(this, err, Toast.LENGTH_LONG).show()
        })
        list.addView(button("Close") { finish() })
    }

    private fun row(label: String, action: String, onClick: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(context).apply { text = label; textSize = 14f; setTextColor(Color.WHITE) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(Button(context).apply { text = action; isAllCaps = false; setOnClickListener { onClick() } })
    }
}

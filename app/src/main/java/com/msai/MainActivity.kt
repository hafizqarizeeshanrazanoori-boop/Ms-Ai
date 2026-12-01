package com.msai

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.*
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private var tts: TextToSpeech? = null
    private lateinit var greet: TextView
    private lateinit var reply: TextView
    private lateinit var replyScroll: ScrollView
    private lateinit var chip: TextView
    private lateinit var input: EditText

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val BLUE = Color.parseColor("#1E88FF")
    private val GOLD = Color.parseColor("#FFC107")
    private val NAVY = Color.parseColor("#0A1440")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(fill: Int, stroke: Int, radiusDp: Int, oval: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            if (oval) setShape(GradientDrawable.OVAL) else setCornerRadius(dp(radiusDp).toFloat())
            setColor(fill)
            setStroke(dp(2), stroke)
        }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = getSharedPreferences("msai", MODE_PRIVATE)
        window.statusBarColor = Color.parseColor("#050B1F")
        window.navigationBarColor = Color.parseColor("#050B1F")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        tts = TextToSpeech(this) { tts?.language = Locale("hi", "IN") }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#050B1F"), Color.parseColor("#0B1B52"), Color.parseColor("#050B1F"))
            )
        }

        // ---- हेडर ----
        val title = TextView(this).apply {
            val s = SpannableString("MS AI")
            s.setSpan(ForegroundColorSpan(Color.WHITE), 0, 2, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(BLUE), 3, 5, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = s
            textSize = 36f
            setTypeface(null, Typeface.BOLD_ITALIC)
        }
        val tag = TextView(this).apply {
            text = "Your Personal Assistant"
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(tag)
        }
        val profile = TextView(this).apply {
            text = "👤"
            textSize = 22f
            gravity = Gravity.CENTER
            background = shape(NAVY, GOLD, 0, true)
            setOnClickListener { showMenu(it) }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(profile, LinearLayout.LayoutParams(dp(52), dp(52)))
        }
        root.addView(header)

        // ---- Hello ----
        greet = TextView(this).apply {
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
        }
        val sub = TextView(this).apply {
            text = "How can I help you today?"
            setTextColor(Color.parseColor("#C8D4F5"))
            textSize = 16f
        }
        root.addView(greet, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(24) })
        root.addView(sub)
        refreshGreeting()

        // ---- बीच का हिस्सा: जवाब + माइक ----
        reply = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(Color.parseColor("#14225A"), BLUE, 14)
        }
        replyScroll = ScrollView(this).apply {
            visibility = View.GONE
            addView(reply)
        }
        val ring = View(this).apply {
            background = shape(Color.TRANSPARENT, Color.parseColor("#661E88FF"), 0, true)
        }
        val btn = FrameLayout(this).apply {
            background = shape(Color.parseColor("#0A1640"), BLUE, 0, true)
            setOnClickListener { micTap() }
        }
        val micIcon = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.WHITE)
        }
        btn.addView(micIcon, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
        val micBox = FrameLayout(this)
        micBox.addView(ring, FrameLayout.LayoutParams(dp(190), dp(190), Gravity.CENTER))
        micBox.addView(btn, FrameLayout.LayoutParams(dp(150), dp(150), Gravity.CENTER))
        val tap = TextView(this).apply {
            text = "Tap to Talk"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
        }
        val middle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(replyScroll, LinearLayout.LayoutParams(MATCH, dp(170)).apply { bottomMargin = dp(12) })
            addView(micBox, LinearLayout.LayoutParams(dp(190), dp(190)))
            addView(tap)
        }
        root.addView(middle, LinearLayout.LayoutParams(MATCH, 0, 1f))

        ObjectAnimator.ofPropertyValuesHolder(
            ring,
            PropertyValuesHolder.ofFloat("scaleX", 1f, 1.12f),
            PropertyValuesHolder.ofFloat("scaleY", 1f, 1.12f),
            PropertyValuesHolder.ofFloat("alpha", 1f, 0.35f)
        ).apply {
            duration = 1400
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            start()
        }

        // ---- Hi MS चालू/बंद ----
        chip = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { toggleWake() }
        }
        root.addView(chip, LinearLayout.LayoutParams(WRAP, WRAP).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        })
        updateChip()

        // ---- मैसेज टाइप करने की पट्टी ----
        input = EditText(this).apply {
            hint = "Type your message..."
            setHintTextColor(Color.parseColor("#8896C8"))
            setTextColor(Color.WHITE)
            background = null
        }
        val send = FrameLayout(this).apply {
            background = shape(Color.parseColor("#1565FF"), Color.parseColor("#1565FF"), 0, true)
            setOnClickListener { sendTyped() }
        }
        send.addView(ImageView(this).apply {
            setImageResource(android.R.drawable.ic_menu_send)
            setColorFilter(Color.WHITE)
        }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(NAVY, BLUE, 30)
            setPadding(dp(16), dp(6), dp(6), dp(6))
            addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(send, LinearLayout.LayoutParams(dp(46), dp(46)))
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))

        setContentView(root)

        if ((prefs.getString("key", "") ?: "").isBlank()) showSettings()
    }

    private fun refreshGreeting() {
        val n = prefs.getString("name", "") ?: ""
        if (n.isBlank()) {
            greet.text = "Hello!"
            greet.setTextColor(Color.WHITE)
        } else {
            val full = "Hello Mr. $n!"
            val s = SpannableString(full)
            s.setSpan(ForegroundColorSpan(Color.WHITE), 0, 5, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(GOLD), 6, full.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            greet.text = s
        }
    }

    private fun updateChip() {
        val on = prefs.getBoolean("wake_on", false)
        chip.text = if (on) "● 'Hi MS' सुन रहा है" else "○ 'Hi MS' बंद है (दबाकर चालू करो)"
        chip.background = shape(NAVY, if (on) Color.parseColor("#2ECC71") else Color.parseColor("#5A6A9A"), 20)
    }

    private fun showMenu(v: View) {
        val m = PopupMenu(this, v)
        m.menu.add(0, 1, 0, "⚙  Settings")
        m.menu.add(0, 2, 1, "↗  Share App")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> showSettings()
                2 -> share()
            }
            true
        }
        m.show()
    }

    private fun share() {
        val i = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "MS AI - मेरा पर्सनल असिस्टेंट")
        startActivity(Intent.createChooser(i, "Share"))
    }

    private fun showSettings() {
        val name = EditText(this).apply {
            hint = "आपका नाम (जैसे सैफ़ी)"
            setText(prefs.getString("name", ""))
        }
        val key = EditText(this).apply {
            hint = "Gemini API Key"
            setText(prefs.getString("key", ""))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(name)
            addView(key)
        }
        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                prefs.edit()
                    .putString("name", name.text.toString().trim())
                    .putString("key", key.text.toString().filter { !it.isWhitespace() })
                    .apply()
                refreshGreeting()
                if (prefs.getBoolean("wake_on", false)) {
                    stopService(Intent(this, WakeService::class.java))
                    startWake()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun toggleWake() {
        if (prefs.getBoolean("wake_on", false)) {
            stopService(Intent(this, WakeService::class.java))
            prefs.edit().putBoolean("wake_on", false).apply()
            updateChip()
        } else startWake()
    }

    private fun startWake() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1
            )
            return
        }
        startForegroundService(Intent(this, WakeService::class.java))
        prefs.edit().putBoolean("wake_on", true).apply()
        updateChip()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startWake()
    }

    private fun micTap() {
        if (prefs.getBoolean("wake_on", false)) {
            stopService(Intent(this, WakeService::class.java))
            prefs.edit().putBoolean("wake_on", false).apply()
            updateChip()
        }
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        try {
            startActivityForResult(i, 7)
        } catch (e: Exception) {
            Toast.makeText(this, "वॉइस इनपुट नहीं मिला", Toast.LENGTH_LONG).show()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7 && resultCode == RESULT_OK) {
            val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!t.isNullOrBlank()) ask(t)
        }
    }

    private fun sendTyped() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        ask(t)
    }

    private fun ask(q: String) {
        val key = prefs.getString("key", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        if (key.isBlank()) {
            Toast.makeText(this, "पहले Settings में Gemini key डालो", Toast.LENGTH_LONG).show()
            showSettings()
            return
        }
        replyScroll.visibility = View.VISIBLE
        reply.text = "आप: $q\n\nMS AI: सोच रहा हूँ..."
        Thread {
            val ans = Brain.ask(q, name, key)
            runOnUiThread {
                reply.text = "आप: $q\n\nMS AI: $ans"
                tts?.speak(ans, TextToSpeech.QUEUE_FLUSH, null, "ans")
            }
        }.start()
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}

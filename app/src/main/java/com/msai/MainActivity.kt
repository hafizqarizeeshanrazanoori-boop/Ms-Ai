package com.msai

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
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
    private lateinit var chat: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var emptyHint: TextView
    private lateinit var input: EditText
    private var thinking: View? = null
    private var wakeWasOn = false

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
            setPadding(dp(16), dp(4), dp(16), dp(12))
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
            textSize = 30f
            setTypeface(null, Typeface.BOLD_ITALIC)
        }
        val tag = TextView(this).apply {
            text = "Your Personal Assistant"
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(tag)
        }
        val profile = TextView(this).apply {
            text = "👤"
            textSize = 20f
            gravity = Gravity.CENTER
            background = shape(NAVY, GOLD, 0, true)
            setOnClickListener { showMenu(it) }
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(profile, LinearLayout.LayoutParams(dp(44), dp(44)))
        }
        root.addView(header)

        // ---- चैट (पूरी बची जगह) ----
        chat = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        emptyHint = TextView(this).apply {
            text = "कुछ भी पूछो या बोलकर कमांड दो\nजैसे: \"यूट्यूब खोलो\", \"टॉर्च चालू करो\""
            setTextColor(Color.parseColor("#8896C8"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(80), dp(8), dp(8))
        }
        chat.addView(emptyHint)
        scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(chat)
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // ---- नीचे की पट्टी: टाइप + माइक + भेजो ----
        input = EditText(this).apply {
            hint = "Type your message..."
            setHintTextColor(Color.parseColor("#8896C8"))
            setTextColor(Color.WHITE)
            background = null
            maxLines = 4
        }
        val mic = FrameLayout(this).apply {
            background = shape(Color.parseColor("#14225A"), BLUE, 0, true)
            setOnClickListener { micTap() }
        }
        mic.addView(ImageView(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.WHITE)
        }, FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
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
            setPadding(dp(16), dp(5), dp(5), dp(5))
            addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(mic, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(6) })
            addView(send, LinearLayout.LayoutParams(dp(42), dp(42)))
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        setContentView(root)

        // पुरानी बातचीत दिखाओ और नई बातचीत सुनो
        val old = synchronized(Brain.msgs) { ArrayList(Brain.msgs) }
        old.forEach { addBubble(it) }
        Brain.listener = { m -> runOnUiThread { addBubble(m) } }

        if ((prefs.getString("key", "") ?: "").isBlank()) {
            showSettings()
        } else if (!Settings.canDrawOverlays(this) && !prefs.getBoolean("asked_overlay", false)) {
            prefs.edit().putBoolean("asked_overlay", true).apply()
            showPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        MsaiApp.fg = true
    }

    override fun onPause() {
        MsaiApp.fg = false
        super.onPause()
    }

    // ---- चैट के बुलबुले ----
    private fun addBubble(m: Brain.Msg) {
        emptyHint.visibility = View.GONE
        val isUser = m.role == "user"
        if (!isUser) removeThinking()
        val tv = TextView(this).apply {
            text = m.text
            textSize = 16f
            setTextColor(Color.WHITE)
            setTextIsSelectable(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            maxWidth = (resources.displayMetrics.widthPixels * 0.82).toInt()
            background = if (isUser) shape(Color.parseColor("#1565FF"), Color.parseColor("#1565FF"), 18)
            else shape(Color.parseColor("#14225A"), Color.parseColor("#2A4BB0"), 18)
        }
        chat.addView(tv, LinearLayout.LayoutParams(WRAP, WRAP).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
            topMargin = dp(8)
        })
        if (isUser) addThinking()
        scrollDown()
    }

    private fun addThinking() {
        if (thinking != null) return
        val tv = TextView(this).apply {
            text = "● ● ●"
            setTextColor(Color.parseColor("#8896C8"))
            textSize = 14f
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }
        thinking = tv
        chat.addView(tv, LinearLayout.LayoutParams(WRAP, WRAP).apply {
            gravity = Gravity.START
            topMargin = dp(6)
        })
    }

    private fun removeThinking() {
        thinking?.let { chat.removeView(it) }
        thinking = null
    }

    private fun scrollDown() {
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun newChat() {
        Brain.clear()
        chat.removeAllViews()
        thinking = null
        chat.addView(emptyHint)
        emptyHint.visibility = View.VISIBLE
    }

    // ---- प्रोफ़ाइल मेनू ----
    private fun showMenu(v: View) {
        val on = prefs.getBoolean("wake_on", false)
        val m = PopupMenu(this, v)
        m.menu.add(0, 1, 0, if (on) "● Hi MS: चालू (बंद करो)" else "○ Hi MS: बंद (चालू करो)")
        m.menu.add(0, 2, 1, "🔐  Permissions")
        m.menu.add(0, 3, 2, "🗑  नई चैट")
        m.menu.add(0, 4, 3, "⚙  Settings")
        m.menu.add(0, 5, 4, "↗  Share App")
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> toggleWake()
                2 -> showPermissions()
                3 -> newChat()
                4 -> showSettings()
                5 -> share()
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

    private fun showPermissions() {
        val ov = Settings.canDrawOverlays(this)
        val msg = (if (ov) "✅" else "❌") + " Display over other apps\n\n" +
            "ऐप से बाहर ('Hi MS' से) कोई ऐप खुलवाने के लिए यह इजाज़त ज़रूरी है।\n\n" +
            "Xiaomi/Redmi/Poco फ़ोन में App info → Other permissions में जाकर " +
            "'Display pop-up windows while running in the background' (या मिलता-जुलता नाम) भी चालू करो।"
        AlertDialog.Builder(this)
            .setTitle("Permissions")
            .setMessage(msg)
            .setPositiveButton("Overlay खोलो") { _, _ ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            .setNeutralButton("App info") { _, _ ->
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
            .setNegativeButton("बंद", null)
            .show()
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
                if (prefs.getBoolean("wake_on", false)) {
                    stopService(Intent(this, WakeService::class.java))
                    startWake()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- Hi MS ----
    private fun toggleWake() {
        if (prefs.getBoolean("wake_on", false)) {
            stopService(Intent(this, WakeService::class.java))
            prefs.edit().putBoolean("wake_on", false).apply()
            Toast.makeText(this, "Hi MS बंद", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(this, "Hi MS चालू (पहली बार नेट चालू रखो)", Toast.LENGTH_LONG).show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startWake()
    }

    // ---- माइक ----
    private fun micTap() {
        wakeWasOn = prefs.getBoolean("wake_on", false)
        if (wakeWasOn) stopService(Intent(this, WakeService::class.java))
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        try {
            startActivityForResult(i, 7)
        } catch (e: Exception) {
            Toast.makeText(this, "वॉइस इनपुट नहीं मिला", Toast.LENGTH_LONG).show()
            if (wakeWasOn) { wakeWasOn = false; startWake() }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 7) {
            if (resultCode == RESULT_OK) {
                val t = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!t.isNullOrBlank()) ask(t, true)
            }
            if (wakeWasOn) { wakeWasOn = false; startWake() }
        }
    }

    private fun sendTyped() {
        val t = input.text.toString().trim()
        if (t.isEmpty()) return
        input.setText("")
        ask(t, false)
    }

    private fun ask(q: String, voice: Boolean) {
        val key = prefs.getString("key", "") ?: ""
        val name = prefs.getString("name", "") ?: ""
        if (key.isBlank()) {
            Toast.makeText(this, "पहले Settings में Gemini key डालो", Toast.LENGTH_LONG).show()
            showSettings()
            return
        }
        Thread {
            val ans = Brain.ask(q, name, key)
            if (voice) runOnUiThread { tts?.speak(ans, TextToSpeech.QUEUE_FLUSH, null, "ans") }
        }.start()
    }

    override fun onDestroy() {
        Brain.listener = null
        tts?.shutdown()
        super.onDestroy()
    }
}

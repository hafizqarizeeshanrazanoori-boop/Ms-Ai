package com.msai

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("msai", MODE_PRIVATE)
        val pad = 48
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val title = TextView(this).apply { text = "MSAI"; textSize = 28f }
        val name = EditText(this).apply {
            hint = "आपका नाम (जैसे सैफ़ी)"
            setText(prefs.getString("name", ""))
        }
        val key = EditText(this).apply {
            hint = "Picovoice AccessKey"
            setText(prefs.getString("key", ""))
        }
        val start = Button(this).apply { text = "शुरू करो" }
        val stop = Button(this).apply { text = "बंद करो" }
        start.setOnClickListener {
            prefs.edit()
                .putString("name", name.text.toString().trim())
                .putString("key", key.text.toString().trim())
                .apply()
            requestPermissions(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS), 1
            )
            startForegroundService(Intent(this, WakeService::class.java))
            Toast.makeText(this, "MSAI चालू है", Toast.LENGTH_SHORT).show()
        }
        stop.setOnClickListener { stopService(Intent(this, WakeService::class.java)) }
        listOf(title, name, key, start, stop).forEach { root.addView(it) }
        setContentView(root)
    }
}

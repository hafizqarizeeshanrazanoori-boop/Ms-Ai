package com.msai

import android.app.*
import android.content.pm.ServiceInfo
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import ai.picovoice.porcupine.PorcupineManager
import java.util.Locale

class WakeService : Service() {
    private var porcupine: PorcupineManager? = null
    private var tts: TextToSpeech? = null

    override fun onCreate() {
        super.onCreate()
        val ch = "msai"
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(ch, "MSAI", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, ch)
            .setContentTitle("MSAI सुन रहा है")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, n)

        tts = TextToSpeech(this) { tts?.language = Locale("hi", "IN") }

        val prefs = getSharedPreferences("msai", MODE_PRIVATE)
        try {
            porcupine = PorcupineManager.Builder()
                .setAccessKey(prefs.getString("key", ""))
                .setKeywordPath("hi_ms.ppn")
                .build(this) { _ ->
                    val name = prefs.getString("name", "") ?: ""
                    tts?.speak("हाय मिस्टर $name, क्या हाल है?", TextToSpeech.QUEUE_FLUSH, null, "greet")
                }
            porcupine?.start()
        } catch (e: Exception) {
            tts?.speak("गड़बड़ है: " + e.message, TextToSpeech.QUEUE_FLUSH, null, "err")
        }
    }

    override fun onDestroy() {
        porcupine?.stop(); porcupine?.delete()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}

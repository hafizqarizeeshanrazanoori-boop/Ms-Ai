package com.msai

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

class WakeService : Service(), RecognitionListener {
    private var model: Model? = null
    private var speech: SpeechService? = null
    private var tts: TextToSpeech? = null
    private var name = ""
    private val modelName = "vosk-model-small-en-us-0.15"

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

        name = getSharedPreferences("msai", MODE_PRIVATE).getString("name", "") ?: ""

        tts = TextToSpeech(this) {
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { speech?.setPause(false) }
                override fun onError(id: String?) { speech?.setPause(false) }
            })
        }

        Thread {
            try {
                val dir = File(filesDir, modelName)
                if (!File(dir, "am").exists()) download()
                model = Model(dir.absolutePath)
                val rec = Recognizer(
                    model, 16000.0f,
                    "[\"hi m s\", \"hi miss\", \"hi ms\", \"hi mrs\", \"[unk]\"]"
                )
                speech = SpeechService(rec, 16000.0f)
                speech?.startListening(this)
                say("MSAI तैयार है", "ready")
            } catch (e: Exception) {
                say("गड़बड़ है: " + e.message, "err")
            }
        }.start()
    }

    private fun download() {
        ZipInputStream(URL("https://alphacephei.com/vosk/models/$modelName.zip").openStream()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val f = File(filesDir, e.name)
                if (e.isDirectory) f.mkdirs()
                else {
                    f.parentFile?.mkdirs()
                    f.outputStream().use { zin.copyTo(it) }
                }
                e = zin.nextEntry
            }
        }
    }

    private fun say(t: String, id: String) {
        tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    override fun onResult(hypothesis: String?) {
        val text = try { JSONObject(hypothesis ?: "").optString("text") } catch (e: Exception) { "" }
        if (text.contains("hi")) {
            speech?.setPause(true)
            say("हाय मिस्टर $name, क्या हाल है?", "greet")
        }
    }

    override fun onPartialResult(hypothesis: String?) {}
    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(e: Exception?) {}
    override fun onTimeout() {}

    override fun onDestroy() {
        speech?.shutdown()
        model?.close()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}

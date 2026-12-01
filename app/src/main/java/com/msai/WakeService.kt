package com.msai

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.ZipInputStream

class WakeService : Service(), RecognitionListener {
    private var model: Model? = null
    private var speech: SpeechService? = null
    private var tts: TextToSpeech? = null
    private var sr: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())
    private var name = ""
    private var apiKey = ""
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

        val prefs = getSharedPreferences("msai", MODE_PRIVATE)
        name = prefs.getString("name", "") ?: ""
        apiKey = (prefs.getString("key", "") ?: "").filter { !it.isWhitespace() }

        tts = TextToSpeech(this) {
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { after(id) }
                override fun onError(id: String?) { after(id) }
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
                main.post { speech?.startListening(this) }
                say("MSAI तैयार है", "ready")
            } catch (e: Exception) {
                say("गड़बड़ है: " + e.message, "err")
            }
        }.start()
    }

    private fun after(id: String?) {
        when (id) {
            "greet" -> listenCommand()
            "answer", "err2" -> resumeWake()
        }
    }

    private fun resumeWake() {
        main.post {
            try { sr?.destroy() } catch (e: Exception) {}
            sr = null
            speech?.startListening(this)
        }
    }

    private fun listenCommand() {
        main.post {
            try {
                sr?.destroy()
                sr = SpeechRecognizer.createSpeechRecognizer(this)
                sr?.setRecognitionListener(object : android.speech.RecognitionListener {
                    override fun onResults(r: Bundle?) {
                        val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if (t.isNullOrBlank()) resumeWake()
                        else Thread { say(Brain.ask(t, name, apiKey), "answer") }.start()
                    }
                    override fun onError(error: Int) { resumeWake() }
                    override fun onReadyForSpeech(p: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(v: Float) {}
                    override fun onBufferReceived(b: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onPartialResults(p: Bundle?) {}
                    override fun onEvent(t: Int, p: Bundle?) {}
                })
                val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                sr?.startListening(i)
            } catch (e: Exception) {
                resumeWake()
            }
        }
    }

    private fun askGemini(q: String): String {
        return try {
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put(
                    "text", "तुम MSAI हो, $name के फ़ोन का असिस्टेंट। हिंदी में 2-3 छोटे वाक्यों में जवाब दो।"))))
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", q)))))
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-flash-latest:generateContent")
                .openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", apiKey)
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)
                .bufferedReader().readText()
            if (code !in 200..299) {
                val m = try { JSONObject(txt).getJSONObject("error").getString("message") } catch (e: Exception) { txt }
                return "एरर $code. " + m.take(120)
            }
            val ans = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            ans.replace("*", "").replace("#", "")
        } catch (e: Exception) {
            "गड़बड़: " + (e.message ?: "नेट नहीं है").take(100)
        }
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
        if (Regex("^hi (m s|ms|miss|mrs)$").matches(text.trim())) {
            speech?.stop()
            say("हाय मिस्टर $name, मैं आपकी क्या मदद कर सकता हूँ?", "greet")
        }
    }

    override fun onPartialResult(hypothesis: String?) {}
    override fun onFinalResult(hypothesis: String?) {}
    override fun onError(e: Exception?) {}
    override fun onTimeout() {}

    override fun onDestroy() {
        try { sr?.destroy() } catch (e: Exception) {}
        speech?.shutdown()
        model?.close()
        tts?.shutdown()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}

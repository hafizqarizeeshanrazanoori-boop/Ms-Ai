package com.msai

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Brain {
    private val models = listOf("gemini-flash-latest", "gemini-flash-lite-latest")

    private class R(val ok: Boolean, val text: String, val code: Int)

    fun ask(q: String, name: String, rawKey: String): String {
        Actions.tryRun(q)?.let { return it }
        val key = rawKey.filter { !it.isWhitespace() }
        var last = "जवाब नहीं मिला।"
        for (round in 0..1) {
            for (m in models) {
                val r = call(m, q, name, key)
                if (r.ok) return r.text
                last = r.text
                if (r.code in 400..403) return last
            }
            try { Thread.sleep(1500) } catch (e: Exception) {}
        }
        return last
    }

    private fun call(model: String, q: String, name: String, key: String): R {
        return try {
            val rules = "तुम MS AI हो, $name के फ़ोन का असिस्टेंट। हिंदी में 2-3 छोटे वाक्यों में जवाब दो। " +
                "तुम सिर्फ़ बातचीत और जानकारी देते हो। कभी मत कहना कि तुमने कोई ऐप खोला या फ़ोन का कोई काम किया। " +
                "अगर फ़ोन का कोई ऐसा काम माँगा जाए जो तुम नहीं कर सकते, तो साफ़ कहो कि यह अभी नहीं कर सकता।"
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", rules))))
                .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", q)))))
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 40000
            c.requestMethod = "POST"
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.doOutput = true
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val txt = (if (code in 200..299) c.inputStream else c.errorStream)
                .bufferedReader().readText()
            if (code !in 200..299) {
                val m = try { JSONObject(txt).getJSONObject("error").getString("message") } catch (e: Exception) { txt }
                return R(false, "एरर $code. " + m.take(120), code)
            }
            val ans = JSONObject(txt).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
            R(true, ans.replace("*", "").replace("#", ""), code)
        } catch (e: Exception) {
            R(false, "गड़बड़: " + (e.message ?: "नेट नहीं है").take(100), 0)
        }
    }
}

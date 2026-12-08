package com.msai

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Brain {
    class Msg(val role: String, val text: String, var ctx: Boolean = true)

    val msgs = ArrayList<Msg>()
    @Volatile var listener: ((Msg) -> Unit)? = null

    init { load() }

    private val file get() = File(MsaiApp.ctx.filesDir, "chat.json")

    private fun load() {
        try {
            if (!file.exists()) return
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                msgs.add(Msg(o.getString("r"), o.getString("t"), o.optBoolean("c", true)))
            }
        } catch (e: Exception) {
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            synchronized(msgs) {
                msgs.takeLast(200).forEach {
                    arr.put(JSONObject().put("r", it.role).put("t", it.text).put("c", it.ctx))
                }
            }
            file.writeText(arr.toString())
        } catch (e: Exception) {
        }
    }

    private val models = listOf(
        "gemini-flash-latest", "gemini-flash-lite-latest",
        "gemini-2.5-flash", "gemini-2.5-flash-lite"
    )

    private class R(val ok: Boolean, val text: String, val code: Int)

    private fun add(m: Msg) {
        synchronized(msgs) { msgs.add(m) }
        save()
        listener?.invoke(m)
    }

    fun clear() {
        synchronized(msgs) { msgs.clear() }
        save()
    }

    fun ask(q: String, name: String, rawKey: String): String {
        val userMsg = Msg("user", q)
        add(userMsg)

        val local = Actions.tryRun(q)
        if (local != null) {
            add(Msg("model", local))
            return local
        }

        val key = rawKey.filter { !it.isWhitespace() }
        var last = R(false, "जवाब नहीं मिला।", 0)
        var ans: String? = null
        loop@ for (round in 0..2) {
            for (m in models) {
                val r = call(m, name, key)
                if (r.ok) { ans = r.text; break@loop }
                if (r.code != 404) last = r
                if (r.code == 400 || r.code == 401 || r.code == 403) break@loop
            }
            try { Thread.sleep(2000L * (round + 1)) } catch (e: Exception) {}
        }
        if (ans != null) {
            add(Msg("model", ans))
            return ans
        }
        userMsg.ctx = false
        val msg = friendly(last)
        add(Msg("model", msg, false))
        return msg
    }

    private fun friendly(r: R): String = when (r.code) {
        429, 500, 502, 503, 504 -> "अभी Google का सर्वर व्यस्त है। थोड़ी देर बाद दोबारा पूछो।"
        401, 403 -> "Gemini की चाबी सही नहीं लग रही। Settings में दोबारा डालो।"
        400 -> if (r.text.contains("key", true)) "Gemini की चाबी सही नहीं लग रही। Settings में दोबारा डालो।" else r.text
        0 -> "नेट से जुड़ नहीं पाया। इंटरनेट जाँचो।"
        else -> r.text
    }

    private fun call(model: String, name: String, key: String): R {
        return try {
            val rules = "तुम MS AI हो, $name के फ़ोन का असिस्टेंट। हिंदी में 2-3 छोटे वाक्यों में जवाब दो। " +
                "अपने को Microsoft का असिस्टेंट मत बताना। " +
                "तुम सिर्फ़ बातचीत और जानकारी देते हो। कभी मत कहना कि तुमने कोई ऐप खोला या फ़ोन का कोई काम किया। " +
                "अगर फ़ोन का कोई ऐसा काम माँगा जाए जो तुम नहीं कर सकते, तो साफ़ कहो कि यह अभी नहीं कर सकता।"
            val contents = JSONArray()
            val hist = synchronized(msgs) {
                msgs.filter { it.ctx }.takeLast(24).dropWhile { it.role != "user" }
            }
            for (m in hist) {
                contents.put(
                    JSONObject().put("role", m.role)
                        .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                )
            }
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", rules))))
                .put("contents", contents)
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

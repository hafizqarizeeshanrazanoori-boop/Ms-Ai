package com.msai

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import android.provider.Settings

object Actions {
    private val apps = mapOf(
        listOf("यूट्यूब", "youtube") to "com.google.android.youtube",
        listOf("व्हाट्सएप", "व्हाट्सऐप", "वाट्सएप", "वॉट्सऐप", "वॉट्सएप", "whatsapp") to "com.whatsapp",
        listOf("क्रोम", "chrome") to "com.android.chrome",
        listOf("जीमेल", "gmail") to "com.google.android.gm",
        listOf("गूगलमैप", "googlemaps", "maps") to "com.google.android.apps.maps",
        listOf("गूगलपे", "googlepay", "gpay", "जीपे") to "com.google.android.apps.nbu.paisa.user",
        listOf("इंस्टाग्राम", "instagram") to "com.instagram.android",
        listOf("फेसबुक", "facebook") to "com.facebook.katana",
        listOf("प्लेस्टोर", "playstore") to "com.android.vending",
        listOf("टेलीग्राम", "telegram") to "org.telegram.messenger"
    )

    fun tryRun(q: String): String? {
        val ctx = MsaiApp.ctx
        val t = q.lowercase().replace(" ", "")
        fun has(vararg w: String) = w.any { t.contains(it) }
        try {
            if (has("टॉर्च", "टार्च", "फ्लैशलाइट", "फ़्लैशलाइट", "flashlight", "torch")) {
                val on = !has("बंद", "बुझा", "ऑफ", "off")
                return torch(ctx, on)
            }
            val verb = has("खोल", "open", "ओपन", "चालू", "बंद", "ऑन", "ऑफ", "करो")
            if (verb && has("वाईफाई", "वायफाय", "वाईफ़ाई", "वाई-फाई", "wifi", "wi-fi")) {
                launch(ctx, Intent(Settings.ACTION_WIFI_SETTINGS))
                return "Android के नियमों की वजह से मैं वाई-फ़ाई सीधे चालू या बंद नहीं कर सकता, इसलिए उसकी सेटिंग खोल दी है।"
            }
            if (verb && has("ब्लूटूथ", "bluetooth")) {
                launch(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                return "ब्लूटूथ की सेटिंग खोल दी है।"
            }
            if (has("खोल", "open", "ओपन", "चला")) {
                if (has("सेटिंग", "settings")) {
                    launch(ctx, Intent(Settings.ACTION_SETTINGS))
                    return "सेटिंग खोल दी।"
                }
                if (has("कैमरा", "camera")) {
                    launch(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                    return "कैमरा खोल दिया।"
                }
                if (has("डायलर", "dialer")) {
                    launch(ctx, Intent(Intent.ACTION_DIAL))
                    return "डायलर खोल दिया।"
                }
                for ((names, pkg) in apps) {
                    if (names.any { t.contains(it) }) {
                        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                            ?: return "यह ऐप इस फ़ोन में नहीं मिला।"
                        launch(ctx, i)
                        return names[0] + " खोल रहा हूँ।"
                    }
                }
                val pm = ctx.packageManager
                val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                for (ri in pm.queryIntentActivities(main, 0)) {
                    val label = ri.loadLabel(pm).toString()
                    val l = label.lowercase().replace(" ", "")
                    if (l.length >= 3 && t.contains(l)) {
                        val i = pm.getLaunchIntentForPackage(ri.activityInfo.packageName)
                        if (i != null) {
                            launch(ctx, i)
                            return label + " खोल रहा हूँ।"
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return "यह काम नहीं हो पाया: " + (e.message ?: "").take(80)
        }
        return null
    }

    private fun launch(ctx: Context, i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    private fun torch(ctx: Context, on: Boolean): String {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return "इस फ़ोन में फ़्लैशलाइट नहीं मिली।"
        cm.setTorchMode(id, on)
        return if (on) "टॉर्च चालू कर दी।" else "टॉर्च बंद कर दी।"
    }
}

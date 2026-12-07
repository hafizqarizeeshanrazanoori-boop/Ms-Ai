package com.msai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import android.provider.Settings

object Actions {
    private fun norm(s: String) =
        s.lowercase().replace(" ", "").replace("-", "").replace("\u093C", "")

    private val apps: List<Pair<List<String>, String>> = listOf(
        listOf("यूट्यूब", "youtube") to "com.google.android.youtube",
        listOf("व्हाट्सएप", "व्हाट्सऐप", "वाट्सएप", "वॉट्सऐप", "वॉट्सएप", "whatsapp") to "com.whatsapp",
        listOf("क्रोम", "chrome") to "com.android.chrome",
        listOf("जीमेल", "gmail") to "com.google.android.gm",
        listOf("गूगलमैप", "googlemaps", "maps", "मैप") to "com.google.android.apps.maps",
        listOf("गूगलपे", "googlepay", "gpay", "जीपे") to "com.google.android.apps.nbu.paisa.user",
        listOf("फोनपे", "phonepe") to "com.phonepe.app",
        listOf("पेटीएम", "paytm") to "net.one97.paytm",
        listOf("इंस्टाग्राम", "instagram") to "com.instagram.android",
        listOf("फेसबुक", "facebook") to "com.facebook.katana",
        listOf("स्नैपचैट", "snapchat") to "com.snapchat.android",
        listOf("टेलीग्राम", "telegram") to "org.telegram.messenger",
        listOf("स्पॉटिफाई", "spotify") to "com.spotify.music",
        listOf("नेटफ्लिक्स", "netflix") to "com.netflix.mediaclient",
        listOf("अमेज़न", "amazon") to "in.amazon.mShop.android.shopping",
        listOf("फ्लिपकार्ट", "flipkart") to "com.flipkart.android",
        listOf("प्लेस्टोर", "playstore") to "com.android.vending"
    )

    private val cats: List<Pair<List<String>, String>> = listOf(
        listOf("कैलकुलेटर", "calculator") to Intent.CATEGORY_APP_CALCULATOR,
        listOf("गैलरी", "gallery") to Intent.CATEGORY_APP_GALLERY,
        listOf("मैसेज", "संदेश", "messages", "sms") to Intent.CATEGORY_APP_MESSAGING,
        listOf("कॉन्टैक्ट", "contacts", "संपर्क") to Intent.CATEGORY_APP_CONTACTS,
        listOf("कैलेंडर", "calendar") to Intent.CATEGORY_APP_CALENDAR
    )

    fun tryRun(q: String): String? {
        val ctx = MsaiApp.ctx
        val t = norm(q)
        fun has(vararg w: String) = w.any { t.contains(norm(it)) }
        try {
            val openV = has("खोल", "open", "ओपन", "चला", "जाओ", "स्टार्ट", "शुरू", "launch", "लगा")
            val onOff = has("चालू", "बंद", "ऑन", "ऑफ", "जला", "बुझा", "करो", "on", "off")

            if (has("टॉर्च", "टार्च", "फ्लैशलाइट", "flashlight", "torch") && (openV || onOff)) {
                val off = has("बंद", "बुझा", "ऑफ", "off")
                return torch(ctx, !off)
            }
            if (has("वाईफाई", "वायफाय", "wifi") && (openV || onOff)) {
                return open(
                    ctx, Intent(Settings.ACTION_WIFI_SETTINGS), "वाई-फ़ाई सेटिंग",
                    "Android के नियमों की वजह से मैं वाई-फ़ाई सीधे चालू या बंद नहीं कर सकता, इसलिए उसकी सेटिंग खोल रहा हूँ।"
                )
            }
            if (has("ब्लूटूथ", "bluetooth") && (openV || onOff)) {
                return open(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "ब्लूटूथ सेटिंग")
            }
            if (openV) {
                if (has("सेटिंग", "settings")) return open(ctx, Intent(Settings.ACTION_SETTINGS), "सेटिंग")
                if (has("कैमरा", "camera")) return open(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "कैमरा")
                if (has("डायलर", "dialer")) return open(ctx, Intent(Intent.ACTION_DIAL), "डायलर")
                for ((names, pkg) in apps) {
                    if (names.any { t.contains(norm(it)) }) {
                        val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
                            ?: return "यह ऐप इस फ़ोन में नहीं मिला।"
                        return open(ctx, i, names[0])
                    }
                }
                for ((names, cat) in cats) {
                    if (names.any { t.contains(norm(it)) }) {
                        return open(ctx, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat), names[0])
                    }
                }
                val pm = ctx.packageManager
                val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                for (ri in pm.queryIntentActivities(main, 0)) {
                    val label = ri.loadLabel(pm).toString()
                    val l = norm(label)
                    if (l.length >= 3 && t.contains(l)) {
                        val i = pm.getLaunchIntentForPackage(ri.activityInfo.packageName)
                        if (i != null) return open(ctx, i, label)
                    }
                }
            }
        } catch (e: Exception) {
            return "यह काम नहीं हो पाया: " + (e.message ?: "").take(80)
        }
        return null
    }

    private fun open(ctx: Context, i: Intent, label: String, okMsg: String? = null): String {
        val ok = launch(ctx, i, label)
        return if (ok) (okMsg ?: "$label खोल रहा हूँ।")
        else "$label सीधे नहीं खुल पाया। नोटिफ़िकेशन दबाओ, या प्रोफ़ाइल मेनू के Permissions में 'Display over other apps' चालू करो।"
    }

    private fun launch(ctx: Context, i: Intent, label: String): Boolean {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        var ok = MsaiApp.fg || Settings.canDrawOverlays(ctx)
        if (ok) {
            try { ctx.startActivity(i) } catch (e: Exception) { ok = false }
        }
        if (!MsaiApp.fg) notify(ctx, i, label)
        return ok
    }

    private fun notify(ctx: Context, i: Intent, label: String) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel("msai_act", "MSAI कमांड", NotificationManager.IMPORTANCE_HIGH)
            )
            val pi = PendingIntent.getActivity(
                ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(ctx, "msai_act")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("$label खोलने के लिए दबाओ")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setTimeoutAfter(10000)
                .build()
            nm.notify(2, n)
        } catch (e: Exception) {
        }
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

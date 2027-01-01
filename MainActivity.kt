package com.example.jarvis

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Button
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var tts: TextToSpeech

    // Hindi names -> the app's English name
    private val hindi = mapOf(
        "इंस्टाग्राम" to "instagram", "यूट्यूब" to "youtube", "फेसबुक" to "facebook",
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "टेलीग्राम" to "telegram",
        "स्नैपचैट" to "snapchat", "कैमरा" to "camera"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) {}
        val button = Button(this)
        button.text = "🎤 JARVIS से बोलें"
        button.textSize = 24f
        button.setOnClickListener { listen() }
        setContentView(button)
    }

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        try { startActivityForResult(i, 1) } catch (e: Exception) { say("वॉइस सेवा नहीं मिली") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        run(heard.lowercase(Locale.ROOT))
    }

    private fun run(command: String) {
        var c = command
        hindi.forEach { (h, e) -> c = c.replace(h, e) }

        // "9876543210 पर कॉल करो" opens the dialer with the number filled in
        val number = Regex("\\d{10,13}").find(c.replace(" ", ""))?.value
        if (number != null && (c.contains("call") || c.contains("कॉल"))) {
            startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
            return
        }

        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = packageManager.queryIntentActivities(launcher, 0)
            .map { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) to it.activityInfo.packageName }
            .filter { it.first.length > 1 && c.contains(it.first) }
            .maxByOrNull { it.first.length }
        val open = app?.let { packageManager.getLaunchIntentForPackage(it.second) }
        if (open != null) {
            say("${app!!.first} खोल रहा हूँ")
            startActivity(open)
        } else say("यह ऐप नहीं मिला")
    }

    private fun say(text: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}

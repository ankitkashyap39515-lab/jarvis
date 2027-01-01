package com.example.jarvis

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.*
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.speech.*
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.*
import java.util.Locale
import kotlin.math.sin

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.BLACK)
        root.setPadding(40, 60, 40, 60)
        root.addView(Orb(this), LinearLayout.LayoutParams(-1, 0, 1f))
        fun button(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.textSize = 20f
            b.setOnClickListener { action() }
            root.addView(b, LinearLayout.LayoutParams(-1, -2))
        }
        button("▶ JARVIS चालू करें") { begin() }
        button("■ बंद करें") { stopService(Intent(this, JarvisService::class.java)) }
        setContentView(root)
    }

    private fun begin() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(needed.toTypedArray(), 1)
        } else if (!Settings.canDrawOverlays(this)) {
            // Needed so JARVIS can open apps while another app is on screen
            Toast.makeText(this, "JARVIS को 'Appear on top' की अनुमति दें", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else {
            startForegroundService(Intent(this, JarvisService::class.java))
            Toast.makeText(this, "चालू है। बोलें: जार्विस, यूट्यूब खोलो", Toast.LENGTH_LONG).show()
        }
    }
}

// Animated red and blue rings; they move faster while JARVIS is listening
class Orb(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(canvas: Canvas) {
        val t = SystemClock.uptimeMillis() / if (JarvisService.running) 250.0 else 900.0
        val x = width / 2f
        val y = height / 2f
        val r = minOf(width, height) / 3f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 10f
        for (i in 0..4) {
            paint.color = if (i % 2 == 0) Color.rgb(255, 42, 77) else Color.rgb(42, 123, 255)
            canvas.drawCircle(x, y, r * (0.4f + i * 0.15f + 0.06f * sin(t + i).toFloat()), paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = r / 5
        canvas.drawText("JARVIS", x, y + r / 14, paint)
        postInvalidateOnAnimation()
    }
}

class JarvisService : Service(), RecognitionListener {
    companion object { var running = false }

    private var recognizer: SpeechRecognizer? = null
    private lateinit var tts: TextToSpeech
    private val handler = Handler(Looper.getMainLooper())
    private val wake = Regex("jarvis|जार्विस|जारविस|चार्विस")
    private val hindi = mapOf(
        "इंस्टाग्राम" to "instagram", "यूट्यूब" to "youtube", "फेसबुक" to "facebook",
        "व्हाट्सएप" to "whatsapp", "व्हाट्सऐप" to "whatsapp", "टेलीग्राम" to "telegram",
        "स्नैपचैट" to "snapchat", "कैमरा" to "camera"
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        running = true
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("jarvis", "JARVIS", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0,
            Intent(this, JarvisService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
        val note = Notification.Builder(this, "jarvis")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS सुन रहा है")
            .addAction(Notification.Action.Builder(null, "बंद करें", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 30) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(1, note)
        listen()
        return START_NOT_STICKY
    }

    private fun listen() {
        if (!running) return
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(this)
        recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN"))
    }

    private fun again(delay: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ listen() }, delay)
    }

    override fun onResults(results: Bundle?) {
        val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()?.lowercase(Locale.ROOT) ?: ""
        if (wake.containsMatchIn(heard)) command(heard.replace(wake, ""))
        again(1500)
    }

    override fun onError(error: Int) {
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) stopSelf() else again(1000)
    }

    private fun command(text: String) {
        var c = text
        hindi.forEach { (h, e) -> c = c.replace(h, e) }
        val number = Regex("\\d{10,13}").find(c.replace(" ", ""))?.value
        if (number != null && (c.contains("call") || c.contains("कॉल"))) {
            open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
            return
        }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val app = packageManager.queryIntentActivities(launcher, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { it.loadLabel(packageManager).toString().lowercase(Locale.ROOT) to it.activityInfo.packageName }
            .filter { it.first.length > 1 && c.contains(it.first) }
            .maxByOrNull { it.first.length }
        val intent = app?.let { packageManager.getLaunchIntentForPackage(it.second) }
        if (intent != null) open(intent) else say("यह ऐप नहीं मिला")
    }

    private fun open(intent: Intent) {
        say("जी, खोल रहा हूँ")
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun say(text: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}

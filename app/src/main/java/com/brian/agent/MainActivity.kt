package com.brian.agent

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.graphics.Typeface
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var input: EditText
    private lateinit var scroll: ScrollView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var speakReplies = true
    private val history = StringBuilder()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildUi()
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 26, 22, 18)
            setBackgroundColor(0xFFF5F7FC.toInt())
        }
        val heading = TextView(this).apply {
            text = "Brian"
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF172554.toInt())
        }
        status = TextView(this).apply {
            text = "Alpha 0.2 • Ready"
            textSize = 14f
            setPadding(0, 5, 0, 12)
        }
        transcript = TextView(this).apply {
            text = "Hello! I'm Brian. I can now answer a few basic questions and perform some phone actions.\n\nTry: “What time is it?”, “Open settings”, or “Search for Kolkata weather”."
            textSize = 16f
            setTextColor(0xFF1F2937.toInt())
            setPadding(16, 16, 16, 16)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(transcript)
        }
        input = EditText(this).apply {
            hint = "Type a message or command"
            textSize = 16f
            minLines = 1
            maxLines = 3
        }
        val send = Button(this).apply {
            text = "Send"
            setOnClickListener { handleText(input.text.toString()) }
        }
        val listen = Button(this).apply {
            text = "Listen"
            setOnClickListener { startListening() }
        }
        val voice = Button(this).apply {
            text = "Voice replies: ON"
            setOnClickListener {
                speakReplies = !speakReplies
                text = if (speakReplies) "Voice replies: ON" else "Voice replies: OFF"
                if (!speakReplies) tts?.stop()
            }
        }
        val help = Button(this).apply {
            text = "What can Brian do?"
            setOnClickListener { reply("I can tell you the time and date, open Android settings, open Wi-Fi or Bluetooth settings, open the camera or dialer, and search the web. I do not have a connected AI brain yet.") }
        }
        page.addView(heading)
        page.addView(status)
        page.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ).apply { bottomMargin = 10 })
        page.addView(input)
        page.addView(send)
        page.addView(listen)
        page.addView(voice)
        page.addView(help)
        setContentView(page)
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition is unavailable on this device."
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { sr ->
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing…" }
                override fun onError(error: Int) { status.text = "Didn't catch that. Tap Listen to try again." }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    input.setText(words)
                    handleText(words)
                    status.text = "Ready"
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Talk to Brian")
            }
            sr.startListening(intent)
        }
    }

    private fun handleText(message: String) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        input.setText("")
        val q = clean.lowercase(Locale.getDefault())
        val answer = when {
            q in listOf("hi", "hello", "hey", "hello brian", "hey brian") ->
                "Hello! I'm here. What would you like me to do?"
            q.contains("what time") || q == "time" || q.contains("current time") ->
                "It is " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + "."
            q.contains("what date") || q.contains("today's date") || q == "date" ->
                "Today is " + SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date()) + "."
            q.contains("open settings") || q == "settings" -> {
                launch(Intent(Settings.ACTION_SETTINGS)); "Opening Android settings."
            }
            q.contains("open wi-fi") || q.contains("open wifi") || q.contains("wifi settings") -> {
                launch(Intent(Settings.ACTION_WIFI_SETTINGS)); "Opening Wi-Fi settings."
            }
            q.contains("open bluetooth") || q.contains("bluetooth settings") -> {
                launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); "Opening Bluetooth settings."
            }
            q.contains("open camera") || q == "camera" -> {
                launch(Intent("android.media.action.IMAGE_CAPTURE")); "Opening the camera."
            }
            q.contains("open dialer") || q.contains("open phone") || q == "dialer" -> {
                launch(Intent(Intent.ACTION_DIAL)); "Opening the phone dialer."
            }
            q.startsWith("search for ") || q.startsWith("search ") -> {
                val term = clean.substringAfter("search", "").trim().removePrefix("for").trim()
                if (term.isBlank()) "What would you like me to search for?"
                else {
                    val url = "https://www.google.com/search?q=" + Uri.encode(term)
                    launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    "Searching the web for $term."
                }
            }
            q.startsWith("open website ") -> {
                val site = clean.substringAfter("open website ").trim()
                val url = if (site.startsWith("http")) site else "https://$site"
                launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                "Opening $site."
            }
            q.contains("help") || q.contains("what can you do") ->
                "I can tell you the time and date, open Android settings, Wi-Fi settings, Bluetooth settings, camera and dialer, and search the web. AI chat and deeper app control are still being built."
            else ->
                "I don't know how to do that yet. Try asking for the time, date, settings, camera, dialer, or a web search. My AI connection is coming in a later version."
        }
        appendExchange(clean, answer)
        if (speakReplies && answer.isNotBlank()) tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "brian-reply")
    }

    private fun launch(intent: Intent) {
        try { startActivity(intent) }
        catch (_: Exception) { status.text = "That action isn't available on this phone." }
    }

    private fun reply(answer: String) {
        appendExchange("What can Brian do?", answer)
        if (speakReplies) tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "brian-help")
    }

    private fun appendExchange(user: String, answer: String) {
        history.append("You: ").append(user).append("\nBrian: ").append(answer).append("\n\n")
        transcript.text = history.toString()
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
        status.text = "Ready"
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                status.text = "Voice output language unavailable."
            }
        }
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }
}

package com.brian.agent

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var transcript: LinearLayout
    private lateinit var input: EditText
    private lateinit var scroll: ScrollView
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var speakReplies = true
    private var apiKey = ""
    private var endpoint = "https://api.openai.com/v1/chat/completions"
    private var model = "gpt-4o-mini"
    private val messages = JSONArray()
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        buildUi()
        addBubble("Brian", "Hi! I'm Brian. I'm ready to chat. Add your AI provider key in Settings to enable intelligent answers. You can also try basic phone commands.")
    }

    private fun buildUi() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 22, 18, 14)
            setBackgroundColor(0xFFF3F5FA.toInt())
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heading = TextView(this).apply {
            text = "Brian"
            textSize = 30f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF172554.toInt())
        }
        val settings = Button(this).apply {
            text = "Settings"
            setOnClickListener { showSettings() }
        }
        top.addView(heading, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(settings)
        status = TextView(this).apply {
            text = "Ready • AI not configured"
            textSize = 13f
            setTextColor(0xFF526078.toInt())
            setPadding(2, 2, 2, 10)
        }
        transcript = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(8, 10, 8, 10)
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(transcript)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        input = EditText(this).apply {
            hint = "Message Brian..."
            textSize = 16f
            minLines = 1
            maxLines = 4
            setPadding(12, 8, 12, 8)
        }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val listen = Button(this).apply {
            text = "Mic"
            setOnClickListener { startListening() }
        }
        val send = Button(this).apply {
            text = "Send"
            setOnClickListener { handleText(input.text.toString()) }
        }
        controls.addView(listen, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        controls.addView(send, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val bottom = Button(this).apply {
            text = "Voice replies: ON"
            setOnClickListener {
                speakReplies = !speakReplies
                text = if (speakReplies) "Voice replies: ON" else "Voice replies: OFF"
                if (!speakReplies) tts?.stop()
            }
        }
        page.addView(top)
        page.addView(status)
        page.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { bottomMargin = 8 })
        page.addView(input)
        page.addView(controls)
        page.addView(bottom)
        setContentView(page)
    }

    private fun addBubble(who: String, text: String) {
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 10, 14, 10)
            setBackgroundColor(if (who == "You") 0xFFE4ECFF.toInt() else 0xFFF0F2F6.toInt())
        }
        val label = TextView(this).apply {
            this.text = who
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(0xFF526078.toInt())
        }
        val body = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTextColor(0xFF182235.toInt())
            setPadding(0, 3, 0, 0)
        }
        bubble.addView(label)
        bubble.addView(body)
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (who == "You") Gravity.END else Gravity.START
            setPadding(2, 5, 2, 5)
            addView(bubble, LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * 0.82).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        transcript.addView(wrapper)
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "Speech recognition unavailable on this device."
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { sr ->
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing speech…" }
                override fun onError(error: Int) { status.text = "Didn't catch that. Tap Mic to try again." }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    input.setText(words)
                    handleText(words)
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

    private fun handleText(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        input.setText("")
        addBubble("You", clean)
        val q = clean.lowercase(Locale.getDefault())
        val local = when {
            q in listOf("hi", "hello", "hey", "hello brian", "hey brian") -> "Hello! It's good to hear from you. What's on your mind?"
            q.contains("what time") || q == "time" || q.contains("current time") ->
                "It's " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + "."
            q.contains("what date") || q.contains("today's date") || q == "date" ->
                "Today is " + SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault()).format(Date()) + "."
            q.contains("open settings") || q == "settings" -> { launch(Intent(Settings.ACTION_SETTINGS)); "Opening Android settings." }
            q.contains("open wi-fi") || q.contains("open wifi") || q.contains("wifi settings") -> { launch(Intent(Settings.ACTION_WIFI_SETTINGS)); "Opening Wi-Fi settings." }
            q.contains("open bluetooth") || q.contains("bluetooth settings") -> { launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); "Opening Bluetooth settings." }
            q.contains("open camera") || q == "camera" -> { launch(Intent("android.media.action.IMAGE_CAPTURE")); "Opening the camera." }
            q.contains("open dialer") || q.contains("open phone") || q == "dialer" -> { launch(Intent(Intent.ACTION_DIAL)); "Opening the phone dialer." }
            q.startsWith("search for ") || q.startsWith("search ") -> {
                val term = clean.substringAfter("search", "").trim().removePrefix("for").trim()
                if (term.isBlank()) "What would you like me to search for?" else {
                    launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(term))))
                    "Searching the web for $term."
                }
            }
            q.startsWith("open website ") -> {
                val site = clean.substringAfter("open website ").trim()
                launch(Intent(Intent.ACTION_VIEW, Uri.parse(if (site.startsWith("http")) site else "https://$site")))
                "Opening $site."
            }
            else -> null
        }
        if (local != null) answer(local)
        else if (apiKey.isBlank()) answer("I can help with that once an AI provider is connected. Open Settings and add your provider API key. Your key is kept in memory for this app session only.")
        else askAi(clean)
    }

    private fun askAi(userText: String) {
        status.text = "Brian is thinking…"
        messages.put(JSONObject().put("role", "user").put("content", userText))
        while (messages.length() > 12) messages.remove(0)
        val requestMessages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", "You are Brian, a helpful, friendly personal Android assistant. Be clear and concise. Never claim to have performed a phone action unless the app actually did it."))
        for (i in 0 until messages.length()) requestMessages.put(messages.getJSONObject(i))
        val payload = JSONObject().put("model", model).put("messages", requestMessages).put("temperature", 0.7)
        val keyForRequest = apiKey
        val urlForRequest = endpoint
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(urlForRequest)
                require(url.protocol == "https") { "Provider endpoint must use HTTPS." }
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setRequestProperty("Authorization", "Bearer $keyForRequest")
                }
                connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) throw Exception("Provider returned HTTP $code. Check your key, model, and provider settings.")
                val response = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                messages.put(JSONObject().put("role", "assistant").put("content", response))
                runOnUiThread { status.text = "Ready • AI connected"; answer(response) }
            } catch (e: Exception) {
                if (messages.length() > 0) messages.remove(messages.length() - 1)
                runOnUiThread { status.text = "AI request failed"; answer("I couldn't reach your AI provider: " + (e.message ?: "unknown error")) }
            } finally { connection?.disconnect() }
        }
    }

    private fun answer(text: String) {
        addBubble("Brian", text)
        if (speakReplies) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "brian-response")
        if (status.text.toString().contains("thinking")) status.text = "Ready"
    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 8, 22, 0) }
        val endpointField = EditText(this).apply { setText(endpoint); hint = "HTTPS chat completions URL"; textSize = 14f }
        val modelField = EditText(this).apply { setText(model); hint = "Model name"; textSize = 14f }
        val keyField = EditText(this).apply {
            hint = if (apiKey.isBlank()) "Paste API key (not saved)" else "Enter new key or leave blank to keep current"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val note = TextView(this).apply {
            text = "Compatible chat-completions provider. The API key stays in app memory only and is cleared when Brian closes. API usage may cost money depending on your provider."
            textSize = 12f
        }
        panel.addView(TextView(this).apply { text = "Provider endpoint"; textSize = 13f })
        panel.addView(endpointField)
        panel.addView(TextView(this).apply { text = "Model"; textSize = 13f })
        panel.addView(modelField)
        panel.addView(TextView(this).apply { text = "API key"; textSize = 13f })
        panel.addView(keyField)
        panel.addView(note)
        AlertDialog.Builder(this)
            .setTitle("Brian AI settings")
            .setView(panel)
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Clear key") { _, _ -> apiKey = ""; status.text = "AI key cleared" }
            .setPositiveButton("Save for this session") { _, _ ->
                val newEndpoint = endpointField.text.toString().trim()
                val newModel = modelField.text.toString().trim()
                if (!newEndpoint.startsWith("https://") || newModel.isBlank()) {
                    status.text = "Enter a valid HTTPS endpoint and model."
                } else {
                    endpoint = newEndpoint
                    model = newModel
                    if (keyField.text.toString().isNotBlank()) apiKey = keyField.text.toString().trim()
                    status.text = if (apiKey.isBlank()) "Settings saved • Add API key to chat" else "Ready • AI configured"
                    answer(if (apiKey.isBlank()) "Provider settings saved. Add an API key to enable AI chat." else "AI provider settings saved for this session. You can start chatting.")
                }
            }.show()
    }

    private fun launch(intent: Intent) {
        try { startActivity(intent) } catch (_: Exception) { status.text = "That action isn't available on this phone." }
    }

    override fun onInit(statusCode: Int) {
        if (statusCode == TextToSpeech.SUCCESS) tts?.language = Locale.US
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.shutdown()
        executor.shutdownNow()
        apiKey = ""
        super.onDestroy()
    }
}

package com.brian.agent

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.BatteryManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Brian Alpha 1.1: local assistant with on-device conversational AI. */
class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val navy = Color.rgb(13, 20, 39)
    private val panel = Color.rgb(25, 35, 59)
    private val accent = Color.rgb(119, 142, 255)
    private val muted = Color.rgb(164, 176, 204)
    private val ink = Color.WHITE
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var chatList: LinearLayout
    private lateinit var input: EditText
    private var tts: TextToSpeech? = null
    private var aiModel: LlamaModel? = null
    private var modelLoading = false
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var voiceReplies = true
    private val speechRequestCode = 4101
    private var currentTab = "Chat"
    private val prefs by lazy { getSharedPreferences("brian_local", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        tts = TextToSpeech(this, this)
        buildShell()
        showChat()
        if (modelFile().exists() && modelFile().length() > 200_000_000L) loadAiModel(modelFile()) else status.text = "●  MODEL NOT INSTALLED"
        if (prefs.getString("history", "").isNullOrBlank()) {
            appendMessage("Brian", "Hello! I'm Brian. I'm running in offline mode, so you can use me without an API key or internet connection. Try asking for the time, a calculation, or a phone action.")
        } else restoreChat()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private fun rounded(color: Int, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun label(text: String, size: Float = 15f, color: Int = ink, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(2))
        }

    private fun buildShell() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(navy); setPadding(dp(18), dp(12), dp(18), 0) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("BRIAN", 12f, accent, true))
        brand.addView(label("Your pocket assistant", 21f, ink, true))
        status = label("●  CHECKING LOCAL AI…", 11f, Color.rgb(126, 220, 176), true)
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = rounded(panel, 20); setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        listOf("Chat", "Settings").forEach { tab ->
            val b = TextView(this).apply {
                text = tab; gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (tab == currentTab) ink else muted)
                background = if (tab == currentTab) rounded(accent, 15) else rounded(Color.TRANSPARENT, 15)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener { currentTab = tab; when(tab) { "Chat" -> showChat(); else -> showSettings() }; refreshNav(this@apply.parent as LinearLayout, tab) }
            }
            nav.addView(b, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(4) })
        }
        root.addView(header)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(18); bottomMargin = dp(12) })
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        setContentView(root)
    }

    private fun refreshNav(nav: LinearLayout, selected: String) {
        for (i in 0 until nav.childCount) (nav.getChildAt(i) as TextView).apply {
            val active = text.toString() == selected
            setTextColor(if (active) ink else muted); background = if (active) rounded(accent, 15) else rounded(Color.TRANSPARENT, 15)
        }
    }

    private fun clearContent() { content.removeAllViews() }
    private fun showChat() {
        clearContent()
        val welcome = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(Color.rgb(35, 49, 83), 24); setPadding(dp(18), dp(18), dp(18), dp(18)) }
        welcome.addView(label("YOUR PERSONAL AI COMPANION", 10f, Color.rgb(174, 190, 255), true))
        welcome.addView(label("Hey, I'm Brian.", 25f, ink, true))
        welcome.addView(label("Talk naturally. I'll listen, understand, and help you get things done.", 13f, muted))
        content.addView(welcome, LinearLayout.LayoutParams(-1, -2))
        val quick = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, dp(10)) }
        listOf("What can you help me understand?", "Explain something simply", "Let’s brainstorm ideas").forEach { prompt ->
            val chip = TextView(this).apply {
                text = prompt; textSize = 12f; setTextColor(ink); background = rounded(panel, 18)
                setPadding(dp(14), dp(10), dp(14), dp(10)); isClickable = true; isFocusable = true
                setOnClickListener { if (::input.isInitialized) { input.setText(prompt); sendMessage() } }
            }
            chips.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        quick.addView(chips)
        content.addView(quick, LinearLayout.LayoutParams(-1, -2))
        val aiSetup = TextView(this).apply {
            text = if (aiModel != null) "✓  Offline AI is ready" else "↓  Download AI model · ~271 MB"
            textSize = 13f; setTextColor(ink); gravity = Gravity.CENTER
            background = rounded(if (aiModel != null) Color.rgb(35, 93, 73) else Color.rgb(66, 84, 153), 18)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setOnClickListener { if (aiModel == null) downloadAiModel() }
        }
        content.addView(aiSetup, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        val scroll = ScrollView(this).apply { isFillViewport = true }
        chatList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), dp(10), dp(2), dp(10)) }
        scroll.addView(chatList)
        content.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val composer = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL; background = rounded(panel, 22); setPadding(dp(5), dp(4), dp(5), dp(4)) }
        input = EditText(this).apply {
            hint = "Message Brian…"; setHintTextColor(muted); setTextColor(ink); textSize = 15f
            setSingleLine(true); imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(14), dp(12), dp(10), dp(12)); background = rounded(Color.TRANSPARENT)
            setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEND) { sendMessage(); true } else false }
        }
        val mic = actionButton("🎙", Color.rgb(57, 75, 112)) { startVoiceInput() }
        val send = actionButton("➤", Color.rgb(75, 101, 220)) { sendMessage() }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(52), 1f))
        composer.addView(mic, LinearLayout.LayoutParams(dp(46), dp(48)).apply { marginStart = dp(4) })
        composer.addView(send, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(5) })
        content.addView(composer)
        if (::chatList.isInitialized) { restoreChat(); scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
    }

    private fun actionButton(text: String, color: Int, action: () -> Unit) = TextView(this).apply {
        this.text = text; gravity = Gravity.CENTER; textSize = 18f; setTextColor(ink); background = rounded(color, 16)
        setOnClickListener { action() }
    }

    private fun appendMessage(who: String, body: String) {
        if (!::chatList.isInitialized) return
        val bubble = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(10)); background = rounded(if (who == "You") Color.rgb(49, 67, 119) else panel, 16) }
        bubble.addView(label(who.uppercase(Locale.getDefault()), 10f, if (who == "You") Color.rgb(194, 207, 255) else accent, true))
        bubble.addView(label(body, 15f, ink))
        val row = LinearLayout(this).apply { gravity = if (who == "You") Gravity.END else Gravity.START; setPadding(0, dp(4), 0, dp(4)) }
        row.addView(bubble, LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * .78f).toInt(), -2))
        chatList.addView(row)
    }

    private fun persist(who: String, body: String) {
        val a = try { JSONArray(prefs.getString("history", "[]")) } catch (_: Exception) { JSONArray() }
        a.put(JSONObject().put("who", who).put("body", body))
        while (a.length() > 60) a.remove(0)
        prefs.edit().putString("history", a.toString()).apply()
    }

    private fun restoreChat() {
        if (!::chatList.isInitialized) return
        chatList.removeAllViews()
        val a = try { JSONArray(prefs.getString("history", "[]")) } catch (_: Exception) { JSONArray() }
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; appendMessage(o.optString("who"), o.optString("body")) }
    }


    private fun startVoiceInput() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), speechRequestCode)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is unavailable on this device.", Toast.LENGTH_LONG).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Brian")
        }
        try { startActivityForResult(intent, speechRequestCode) }
        catch (e: Exception) { Toast.makeText(this, "Could not start speech recognition.", Toast.LENGTH_LONG).show() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == speechRequestCode && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoiceInput()
        else if (requestCode == speechRequestCode) Toast.makeText(this, "Microphone permission is required for voice input.", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Android speech recognition activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == speechRequestCode && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); sendMessage() }
        }
    }

    private fun phoneAction(raw: String): Boolean {
        val q = raw.lowercase(Locale.ROOT).trim()
        fun say(message: String) {
            appendMessage("Brian", message); persist("Brian", message)
            if (voiceReplies) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "brian-action")
        }

        // Fast deterministic answers for common device questions.
        if (q == "time" || q == "what time is it" || q == "tell me the time" || q == "current time") {
            val now = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
            say("The time is $now.")
            return true
        }
        if (q.contains("battery") && (q.contains("how") || q.contains("what") || q == "battery")) {
            val battery = getSystemService(BATTERY_SERVICE) as BatteryManager
            val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            val charging = if (battery.isCharging) " and charging" else ""
            say(if (level >= 0) "Your battery is at $level percent$charging." else "I cannot read the battery level right now.")
            return true
        }
        if (q.contains("internet") || q.contains("network status") || q.contains("am i online")) {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val kind = when {
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "mobile data"
                connected -> "a network"
                else -> "no internet connection"
            }
            say(if (connected) "You are connected through $kind." else "It looks like you are offline.")
            return true
        }
        val turnOn = q.contains("turn on flashlight") || q.contains("flashlight on") || q.contains("torch on")
        val turnOff = q.contains("turn off flashlight") || q.contains("flashlight off") || q.contains("torch off")
        if (turnOn || turnOff) {
            try {
                val manager = getSystemService(CAMERA_SERVICE) as CameraManager
                val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                if (id == null) say("This phone has no available flashlight.")
                else { manager.setTorchMode(id, turnOn); say(if (turnOn) "Flashlight turned on." else "Flashlight turned off.") }
            } catch (e: Exception) { say("I couldn't change the flashlight: " + (e.message ?: "hardware error")) }
            return true
        }
        if (q.startsWith("call ")) {
            val contact = raw.trim().substringAfter(" ", "").trim()
            if (contact.isBlank()) say("Who would you like to call?")
            else try {
                startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(contact))))
                say("Opening the dialer for $contact. You can review and place the call there.")
            } catch (_: Exception) { say("I couldn't open the phone dialer.") }
            return true
        }
        if (q.startsWith("set an alarm") || q.startsWith("set alarm")) {
            val alarm = Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false)
            try { startActivity(alarm); say("Opening the alarm screen so you can confirm the alarm time.") }
            catch (_: Exception) { say("I couldn't open the alarm screen.") }
            return true
        }
        val panelIntent = when {
            q.contains("bluetooth") -> Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
            q.contains("wifi") || q.contains("wi-fi") || q.contains("internet settings") -> Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            q.contains("sound settings") || q.contains("volume settings") -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
            q.contains("brightness settings") || q.contains("display settings") -> Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
            else -> null
        }
        if (panelIntent != null) {
            try { startActivity(panelIntent); say("Opening phone settings.") }
            catch (_: Exception) { say("Android couldn't open those settings.") }
            return true
        }
        val prefixes = listOf("open ", "launch ", "start ")
        val prefix = prefixes.firstOrNull { q.startsWith(it) } ?: return false
        val requested = q.removePrefix(prefix).removeSuffix(" app").trim()
        val aliases = mapOf("whatsapp" to "com.whatsapp", "youtube" to "com.google.android.youtube", "chrome" to "com.android.chrome", "instagram" to "com.instagram.android", "facebook" to "com.facebook.katana", "gmail" to "com.google.android.gm", "maps" to "com.google.android.apps.maps", "google maps" to "com.google.android.apps.maps", "messages" to "com.google.android.apps.messaging", "telegram" to "org.telegram.messenger", "spotify" to "com.spotify.music", "settings" to "com.android.settings", "play store" to "com.android.vending", "clock" to "com.google.android.deskclock", "photos" to "com.google.android.apps.photos")
        val pkg = aliases[requested]
        val launch = if (pkg != null) packageManager.getLaunchIntentForPackage(pkg) else packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).firstOrNull { it.loadLabel(packageManager).toString().equals(requested, true) }?.activityInfo?.let { Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(it.packageName, it.name) }
        if (launch == null) say("I couldn't find $requested. Check that the app is installed.")
        else try { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(launch); say("Opening $requested.") }
        catch (_: Exception) { say("Android didn't allow me to open $requested.") }
        return true
    }

    private fun sendMessage() {
        val q = input.text.toString().trim()
        if (q.isEmpty()) return
        input.setText("")
        respond(q)
    }

    private fun buildDeviceContext(): String {
        val now = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.getDefault()).format(Date())
        val battery = getSystemService(BATTERY_SERVICE) as BatteryManager
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val connection = when {
            caps == null -> "offline or unavailable"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "connected"
        }
        return "Local time: $now\nBattery: " + (if (level >= 0) "$level%" else "unknown") +
            (if (battery.isCharging) " (charging)" else "") + "\nNetwork: $connection"
    }

    private fun modelFile(): File {
        val folder = File(getExternalFilesDir("models"), "brian")
        if (!folder.exists()) folder.mkdirs()
        return File(folder, "smollm2-360m-instruct-q4_k_m.gguf")
    }

    private fun respond(raw: String) {
        appendMessage("You", raw)
        persist("You", raw)
        if (phoneAction(raw)) return
        val model = aiModel
        if (model == null) {
            appendMessage("Brian", "I need my offline AI brain before I can answer freely. Tap “Download AI model” above to install it once (about 271 MB).")
            return
        }
        status.text = "●  THINKING LOCALLY"
        input.isEnabled = false
        appScope.launch {
            try {
                val history = withContext(Dispatchers.IO) {
                    val items = try { JSONArray(prefs.getString("history", "[]")) } catch (_: Exception) { JSONArray() }
                    val from = maxOf(0, items.length() - 6)
                    buildString {
                        for (i in from until items.length()) {
                            val item = items.optJSONObject(i) ?: continue
                            val who = item.optString("who")
                            val body = item.optString("body")
                            if (body.isNotBlank()) append(if (who == "You") "User: " else "Assistant: ").append(body).append("\n")
                        }
                    }
                }
                val deviceContext = withContext(Dispatchers.IO) { buildDeviceContext() }
                val reply = withContext(Dispatchers.Default) {
                    Llama.complete(
                        model = model,
                        prompt = history + "Assistant:",
                        systemPrompt = "You are Brian, a warm, thoughtful and concise on-device phone assistant. Speak naturally in English and answer directly. You may use the trusted device context below for questions about the phone's current time, battery and connectivity. It is a snapshot, not continuous monitoring. Never invent sensor readings, contacts, notifications or app contents. Never claim an action happened unless the Android action handler confirmed it. Ask a short clarification when an action is ambiguous. Keep answers useful and brief.\n\nDEVICE CONTEXT:\n" + deviceContext,
                        maxTokens = 180
                    ).text.trim().ifBlank { "I couldn't form a response. Please try asking another way." }
                }
                appendMessage("Brian", reply)
                persist("Brian", reply)
                status.text = "●  LOCAL AI  ·  READY"
                if (voiceReplies) tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "brian-local")
            } catch (error: Exception) {
                appendMessage("Brian", "I ran into a problem while generating that reply. You can try again. (" + (error.message ?: "unknown error") + ")")
                status.text = "●  AI ERROR  ·  CHECK MODEL"
            } finally {
                input.isEnabled = true
            }
        }
    }

    private fun downloadAiModel() {
        if (modelLoading) return
        val file = modelFile()
        if (file.exists() && file.length() > 200_000_000L) {
            loadAiModel(file)
            return
        }
        modelLoading = true
        status.text = "●  DOWNLOADING AI MODEL"
        Toast.makeText(this, "Downloading Brian's English AI model (~271 MB). Keep the app open and use Wi-Fi if possible.", Toast.LENGTH_LONG).show()
        appScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val part = File(file.parentFile, file.name + ".part")
                    // Pin to a commit where Hugging Face lists this exact 271 MB file.
                    val modelUrls = listOf(
                        "https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/ddde4293f6050e8b81cca2ea2438c2fe444a0d5b/SmolLM2-360M-Instruct-Q4_K_M.gguf"
                    )
                    var downloaded = false
                    var lastDownloadError = "No model source available"
                    for (modelUrl in modelUrls) {
                        val connection = (URL(modelUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 30000
                            readTimeout = 120000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "Brian-Android-Agent/0.8")
                            setRequestProperty("Accept", "application/octet-stream")
                        }
                        try {
                            connection.connect()
                            if (connection.responseCode !in 200..299) {
                                lastDownloadError = "Model source returned HTTP " + connection.responseCode
                                part.delete()
                                continue
                            }
                            val total = connection.contentLengthLong
                            connection.inputStream.use { source ->
                                part.outputStream().buffered().use { target ->
                                    val buffer = ByteArray(1024 * 128)
                                    var received = 0L
                                    while (true) {
                                        val count = source.read(buffer)
                                        if (count < 0) break
                                        if (count == 0) continue
                                        target.write(buffer, 0, count)
                                        received += count
                                        if (total > 0) {
                                            val percent = (received * 100 / total).toInt()
                                            runOnUiThread { status.text = "●  DOWNLOADING AI  ·  " + percent + "%" }
                                        }
                                    }
                                }
                            }
                            if (part.length() < 200_000_000L) {
                                lastDownloadError = "Downloaded file is incomplete (" + part.length() + " bytes)"
                                part.delete()
                                continue
                            }
                            if (!part.renameTo(file)) throw IllegalStateException("Could not save downloaded model")
                            downloaded = true
                            break
                        } finally {
                            connection.disconnect()
                        }
                    }
                    if (!downloaded) throw IllegalStateException(lastDownloadError)
                }
                modelLoading = false
                loadAiModel(file)
            } catch (error: Exception) {
                status.text = "●  MODEL DOWNLOAD FAILED"
                Toast.makeText(this@MainActivity, "Model download failed: " + (error.message ?: "network error"), Toast.LENGTH_LONG).show()
            } finally {
                modelLoading = false
            }
        }
    }

    private fun loadAiModel(file: File) {
        if (modelLoading) return
        modelLoading = true
        status.text = "●  LOADING LOCAL AI"
        appScope.launch {
            try {
                aiModel = Llama.loadModel(
                    modelPath = file.absolutePath,
                    config = LlamaConfig(contextSize = 1024, threads = 2, temperature = 0.7f, topP = 0.9f, topK = 40)
                )
                status.text = "●  LOCAL AI  ·  READY"
                if (currentTab == "Chat") showChat()
                Toast.makeText(this@MainActivity, "Brian's offline AI is ready.", Toast.LENGTH_SHORT).show()
            } catch (error: Exception) {
                status.text = "●  MODEL LOAD FAILED"
                Toast.makeText(this@MainActivity, "Could not load AI model: " + (error.message ?: "unknown error"), Toast.LENGTH_LONG).show()
            } finally {
                modelLoading = false
            }
        }
    }

    private fun showSettings() {
        clearContent()
        content.addView(label("PREFERENCES", 12f, accent, true))
        content.addView(label("Brian settings", 22f, ink, true))
        val mode = settingCard("Intelligence mode", "Offline baseline is active. No API key is required.")
        content.addView(mode)
        val voice = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(panel); setPadding(dp(14), dp(14), dp(14), dp(14)) }
        val vtext = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        vtext.addView(label("Spoken replies", 16f, ink, true)); vtext.addView(label("Read Brian's answers aloud", 12f, muted))
        val toggle = Switch(this).apply { isChecked = voiceReplies; setOnCheckedChangeListener { _, checked -> voiceReplies = checked; if (!checked) tts?.stop() } }
        voice.addView(vtext, LinearLayout.LayoutParams(0, -2, 1f)); voice.addView(toggle)
        content.addView(voice, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val clear = settingCard("Clear conversation", "Remove saved chat history from this device.")
        clear.setOnClickListener { prefs.edit().remove("history").apply(); Toast.makeText(this, "Conversation cleared", Toast.LENGTH_SHORT).show(); currentTab = "Chat"; showChat() }
        content.addView(clear, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val about = settingCard("About Brian", "Alpha 1.1 · On-device conversational AI\nSmolLM2 360M Instruct · Q4_K_M\nNo API key · Runs locally on this device.")
        content.addView(about, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun settingCard(title: String, subtitle: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = rounded(panel); setPadding(dp(14), dp(13), dp(14), dp(13))
        addView(label(title, 16f, ink, true)); addView(label(subtitle, 12f, muted))
    }

    override fun onInit(code: Int) { if (code == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault() }
    override fun onDestroy() { aiModel?.let { Llama.releaseModel(it) }; tts?.shutdown(); super.onDestroy() }
}

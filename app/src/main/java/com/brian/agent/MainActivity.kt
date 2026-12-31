package com.brian.agent

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.os.BatteryManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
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

/** Brian Alpha 0.4: native, offline-first Android assistant. No WebView or API key gate. */
class MainActivity : Activity(), TextToSpeech.OnInitListener, RecognitionListener {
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
    private var voskModel: Model? = null
    private var speechService: SpeechService? = null
    private var voiceLoading = false
    private var voiceReplies = true
    private var currentTab = "Chat"
    private val prefs by lazy { getSharedPreferences("brian_local", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        tts = TextToSpeech(this, this)
        org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARN)
        buildShell()
        showChat()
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
        status = label("●  OFFLINE MODE  ·  READY", 11f, Color.rgb(126, 220, 176), true)
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = rounded(panel, 20); setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        listOf("Chat", "Tools", "Settings").forEach { tab ->
            val b = TextView(this).apply {
                text = tab; gravity = Gravity.CENTER; textSize = 13f; setTypeface(null, Typeface.BOLD)
                setTextColor(if (tab == currentTab) ink else muted)
                background = if (tab == currentTab) rounded(accent, 15) else rounded(Color.TRANSPARENT, 15)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                setOnClickListener { currentTab = tab; when(tab) { "Chat" -> showChat(); "Tools" -> showTools(); else -> showSettings() }; refreshNav(this@apply.parent as LinearLayout, tab) }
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
        listOf("What can you do?", "Tell me the time", "Open settings", "Save a note").forEach { prompt ->
            val chip = TextView(this).apply {
                text = prompt; textSize = 12f; setTextColor(ink); background = rounded(panel, 18)
                setPadding(dp(14), dp(10), dp(14), dp(10)); isClickable = true; isFocusable = true
                setOnClickListener { if (::input.isInitialized) { input.setText(prompt); sendMessage() } }
            }
            chips.addView(chip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
        quick.addView(chips)
        content.addView(quick, LinearLayout.LayoutParams(-1, -2))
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
        val mic = actionButton("🎙", accent) { startListening() }
        val send = actionButton("➤", Color.rgb(75, 101, 220)) { sendMessage() }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(52), 1f))
        composer.addView(mic, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
        composer.addView(send, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(6) })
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

    private fun sendMessage() {
        val q = input.text.toString().trim()
        if (q.isEmpty()) return
        input.setText("")
        respond(q)
    }

    private fun respond(raw: String) {
        appendMessage("You", raw); persist("You", raw)
        val reply = localBrain(raw)
        appendMessage("Brian", reply); persist("Brian", reply)
        status.text = "●  OFFLINE MODE  ·  READY"
        if (voiceReplies) tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "brian-local")
    }

    /** Deterministic on-device baseline. This is not a large language model. */
    private fun localBrain(raw: String): String {
        val q = raw.lowercase(Locale.getDefault()).trim()
        return when {
            q.matches(Regex("^(hi|hello|hey)( brian)?[!. ]*$")) -> "Hey! I'm here. What would you like to do?"
            q.contains("your name") || q.contains("who are you") -> "I'm Brian, your offline-first Android assistant. I can answer basic questions and help with supported phone actions."
            q.contains("what can you do") || q == "help" || q == "commands" -> "Here are some things I can do offline:\n• Tell the time and date\n• Calculate expressions like 24 * 8 / 3\n• Open Android settings, Wi-Fi, Bluetooth, camera or dialer\n• Set an alarm\n• Search the web when you are online\n• Open installed apps by name\n• Save a quick note"
            q.contains("what time") || q == "time" || q.contains("current time") -> "It's " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + "."
            q.contains("what date") || q.contains("today's date") || q == "date" || q.contains("what day") -> "Today is " + SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date()) + "."
            q.startsWith("calculate ") || q.startsWith("what is ") && q.any { it.isDigit() } -> {
                val expression = raw.substringAfter("calculate ", raw.substringAfter("what is ", "")).replace("×", "*").replace("÷", "/").trim()
                calculate(expression) ?: "I can calculate simple expressions using +, -, *, / and parentheses. Try: calculate 12 * (4 + 2)."
            }
            q.startsWith("open app ") -> openInstalledApp(raw.substringAfter("open app ").trim())
            q.contains("battery") -> batterySummary()
            q == "notes" || q.contains("show all notes") -> listNotes()
            q.contains("copy my note") || q.contains("copy note") -> copyLatestNote()
            q.contains("share my note") || q.contains("share note") -> shareLatestNote()
            q.contains("open settings") || q == "settings" -> launch(Intent(Settings.ACTION_SETTINGS), "Opening Android settings.")
            q.contains("open wi-fi") || q.contains("open wifi") || q.contains("wifi settings") -> launch(Intent(Settings.ACTION_WIFI_SETTINGS), "Opening Wi-Fi settings.")
            q.contains("open bluetooth") || q.contains("bluetooth settings") -> launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Opening Bluetooth settings.")
            q.contains("open camera") || q == "camera" -> launch(Intent("android.media.action.IMAGE_CAPTURE"), "Opening the camera.")
            q.contains("open dialer") || q.contains("open phone") || q == "dialer" -> launch(Intent(Intent.ACTION_DIAL), "Opening the phone dialer.")
            q.startsWith("set an alarm") || q.startsWith("set alarm") -> {
                val h = Regex("(\\d{1,2})").find(q)?.groupValues?.get(1)?.toIntOrNull()
                if (h == null || h !in 0..23) "Tell me the hour from 0 to 23, for example: set alarm for 7."
                else { val i = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, 0).putExtra(AlarmClock.EXTRA_MESSAGE, "Alarm from Brian").putExtra(AlarmClock.EXTRA_SKIP_UI, false); launch(i, "Opening the alarm screen for $h:00.") }
            }
            q.startsWith("search ") || q.startsWith("search for ") -> {
                val term = raw.substringAfter("search", "").trim().removePrefix("for").trim()
                if (term.isBlank()) "What should I search for?" else launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(term))), "Opening a web search for $term. Internet access is needed for results.")
            }
            q.startsWith("open website ") -> {
                val site = raw.substringAfter("open website ").trim()
                if (site.isBlank()) "Tell me which website to open." else launch(Intent(Intent.ACTION_VIEW, Uri.parse(if (site.startsWith("http")) site else "https://$site")), "Opening $site.")
            }
            q.startsWith("note ") || q.startsWith("remember ") -> saveNote(raw.substringAfter(" ").trim())
            q.contains("my note") || q.contains("show note") -> "Your latest note: " + (prefs.getString("last_note", null) ?: "You haven't saved a note yet.")
            q.contains("thank") -> "You're welcome! I'm here whenever you need me."
            q.contains("how are you") -> "Doing well and ready to help. I'm running locally on your phone."
            q.contains("joke") -> "Why did the smartphone need glasses? It kept losing its contacts."
            else -> "I'm still learning. I can work offline for built-in commands, calculations, notes and basic conversation. Say “help” to see what I can do. For open-ended knowledge and advanced reasoning, a local language model or an optional API connection can be added later."
        }
    }


    private fun saveNote(note: String): String {
        if (note.isBlank()) return "Tell me what you want me to save."
        val notes = try { JSONArray(prefs.getString("notes", "[]")) } catch (_: Exception) { JSONArray() }
        notes.put(JSONObject().put("text", note).put("savedAt", System.currentTimeMillis()))
        while (notes.length() > 100) notes.remove(0)
        prefs.edit().putString("notes", notes.toString()).putString("last_note", note).apply()
        return "Saved note #${notes.length()}. You can say “notes” to view all saved notes."
    }

    private fun listNotes(): String {
        val notes = try { JSONArray(prefs.getString("notes", "[]")) } catch (_: Exception) { JSONArray() }
        if (notes.length() == 0) return "You haven't saved any notes yet. Say “note buy groceries” to save one."
        return buildString {
            append("Your saved notes (latest first):")
            for (i in notes.length() - 1 downTo maxOf(0, notes.length() - 12)) {
                append("\\n").append(notes.length() - i).append(". ").append(notes.optJSONObject(i)?.optString("text").orEmpty())
            }
        }
    }

    private fun copyLatestNote(): String {
        val note = prefs.getString("last_note", null) ?: return "There isn't a note to copy yet."
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Brian note", note))
        return "Copied your latest note to the clipboard."
    }

    private fun shareLatestNote(): String {
        val note = prefs.getString("last_note", null) ?: return "There isn't a note to share yet."
        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, note)
        return launch(Intent.createChooser(share, "Share note"), "Opening the Android share sheet.")
    }

    private fun batterySummary(): String {
        val manager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val statusIntent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = statusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = if (plugged != 0) "and the phone is connected to power" else "and the phone is not charging"
        return if (level in 0..100) "Battery is at $level% $charging." else "Open Android Settings → Battery to check battery details."
    }

    private fun openInstalledApp(name: String): String {
        if (name.isBlank()) return "Tell me the app name, for example: open app YouTube."
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = packageManager.queryIntentActivities(intent, 0)
        val match = matches.firstOrNull { it.loadLabel(packageManager).toString().equals(name, true) }
            ?: matches.firstOrNull { it.loadLabel(packageManager).toString().contains(name, true) }
        val launchIntent = match?.activityInfo?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
            ?: return "I couldn't find an installed app matching “$name”. Check the spelling or open it from your app drawer."
        return launch(launchIntent, "Opening ${match.loadLabel(packageManager)}.")
    }

    private fun calculate(expr: String): String? {
        if (expr.isBlank() || expr.length > 80 || !expr.matches(Regex("[0-9+*/(). %\\-]+"))) return null
        return try {
            val parser = ArithmeticParser(expr)
            val value = parser.parse()
            if (!value.isFinite()) "That calculation is not finite." else "= " + String.format(Locale.getDefault(), "%.6f", value).trimEnd('0').trimEnd('.')
        } catch (_: Exception) { null }
    }

    private class ArithmeticParser(private val s: String) {
        private var p = 0
        fun parse(): Double { val v = sum(); skip(); require(p == s.length); return v }
        private fun skip() { while (p < s.length && s[p].isWhitespace()) p++ }
        private fun eat(c: Char): Boolean { skip(); if (p < s.length && s[p] == c) { p++; return true }; return false }
        private fun sum(): Double { var v = product(); while (true) { if (eat('+')) v += product() else if (eat('-')) v -= product() else return v } }
        private fun product(): Double { var v = atom(); while (true) { if (eat('*')) v *= atom() else if (eat('/')) { val d = atom(); require(d != 0.0); v /= d } else return v } }
        private fun atom(): Double { if (eat('+')) return atom(); if (eat('-')) return -atom(); if (eat('(')) { val v = sum(); require(eat(')')); return v }; skip(); val start = p; while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++; require(start < p); return s.substring(start, p).toDouble() }
    }

    private fun launch(intent: Intent, message: String): String {
        return try { startActivity(intent); message } catch (_: Exception) { "That action isn't available on this phone." }
    }

    private fun startListening() {
        if (speechService != null) {
            speechService?.stop()
            speechService?.shutdown()
            speechService = null
            status.text = "●  OFFLINE VOICE  ·  READY"
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        if (voskModel != null) { beginVoskListening(); return }
        if (voiceLoading) { Toast.makeText(this, "Preparing the offline English voice model…", Toast.LENGTH_SHORT).show(); return }
        voiceLoading = true
        status.text = "●  PREPARING OFFLINE VOICE MODEL"
        StorageService.unpack(this, "model-en-us", "model-en-us",
            { model -> runOnUiThread { voskModel = model; voiceLoading = false; beginVoskListening() } },
            { error -> runOnUiThread { voiceLoading = false; status.text = "●  VOICE MODEL ERROR"; Toast.makeText(this, "Could not load English voice model: " + error.message, Toast.LENGTH_LONG).show() } }
        )
    }

    private fun beginVoskListening() {
        try {
            val model = voskModel ?: return
            val rec = Recognizer(model, 16000.0f)
            speechService = SpeechService(rec, 16000.0f).also { it.startListening(this) }
            status.text = "●  LISTENING · ENGLISH · OFFLINE"
        } catch (error: Exception) {
            status.text = "●  OFFLINE VOICE  ·  READY"
            Toast.makeText(this, "Voice could not start: " + error.message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onResult(hypothesis: String) {}
    override fun onPartialResult(hypothesis: String) {
        val words = try { JSONObject(hypothesis).optString("partial") } catch (_: Exception) { "" }
        if (words.isNotBlank()) status.text = "●  HEARING: " + words.take(42)
    }
    override fun onFinalResult(hypothesis: String) {
        val words = try { JSONObject(hypothesis).optString("text") } catch (_: Exception) { "" }
        speechService?.stop()
        speechService?.shutdown()
        speechService = null
        status.text = "●  OFFLINE VOICE  ·  READY"
        if (words.isNotBlank()) respond(words)
        else Toast.makeText(this, "I didn't catch that. Tap the microphone and try again.", Toast.LENGTH_SHORT).show()
    }
    override fun onError(exception: Exception) {
        speechService?.shutdown()
        speechService = null
        status.text = "●  OFFLINE VOICE  ·  READY"
        Toast.makeText(this, "Voice recognition error: " + exception.message, Toast.LENGTH_LONG).show()
    }
    override fun onTimeout() {
        speechService?.stop()
        speechService?.shutdown()
        speechService = null
        status.text = "●  OFFLINE VOICE  ·  READY"
    }

    private fun showTools() {
        clearContent()
        content.addView(label("QUICK ACTIONS", 12f, accent, true))
        content.addView(label("Things Brian can do on your phone", 21f, ink, true))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val actions = listOf(
            Triple("Clock & date", "Get the current time and date", "time"),
            Triple("Calculator", "Calculate a quick expression", "calc"),
            Triple("Wi-Fi settings", "Manage wireless connections", "wifi"),
            Triple("Bluetooth", "Manage paired devices", "bluetooth"),
            Triple("Camera", "Open the camera app", "camera"),
            Triple("Phone dialer", "Open the dial pad", "phone"),
            Triple("Set an alarm", "Create an alarm on this device", "alarm"),
            Triple("Quick note", "Save a note locally", "note"),
            Triple("My notes", "Browse saved notes", "notes"),
            Triple("Installed apps", "Launch an app by name", "apps"),
            Triple("Battery status", "Check battery percentage", "battery"),
            Triple("Share latest note", "Send a saved note to another app", "share")
        )
        actions.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { item ->
                val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(panel); setPadding(dp(13), dp(13), dp(13), dp(13)); isClickable = true; isFocusable = true
                    addView(label(item.first, 15f, ink, true)); addView(label(item.second, 12f, muted))
                    setOnClickListener { when(item.third) {
                        "time" -> { currentTab = "Chat"; showChat(); respond("what time is it") }
                        "calc" -> askInput("Calculator", "Enter an expression, e.g. 18 * (3 + 2)") { respond("calculate $it") }
                        "wifi" -> respond("open wifi settings")
                        "bluetooth" -> respond("open bluetooth settings")
                        "camera" -> respond("open camera")
                        "phone" -> respond("open dialer")
                        "alarm" -> askInput("Set alarm", "Enter hour (0–23), e.g. 7") { respond("set alarm for $it") }
                        "note" -> askInput("Quick note", "What should I save?") { respond("note $it") }
                        "notes" -> { currentTab = "Chat"; showChat(); respond("notes") }
                        "apps" -> askInput("Open installed app", "Enter the app name") { respond("open app $it") }
                        "battery" -> { currentTab = "Chat"; showChat(); respond("battery") }
                        "share" -> { currentTab = "Chat"; showChat(); respond("share note") }
                    } }
                }
                row.addView(card, LinearLayout.LayoutParams(0, dp(112), 1f).apply { marginEnd = dp(8); bottomMargin = dp(8) })
            }
            grid.addView(row)
        }
        content.addView(grid)
        content.addView(label("Actions that need internet, permissions or unavailable system apps may not work offline.", 12f, muted))
    }

    private fun askInput(title: String, hintText: String, done: (String) -> Unit) {
        val field = EditText(this).apply { hint = hintText; setTextColor(Color.BLACK) }
        AlertDialog.Builder(this).setTitle(title).setView(field).setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ -> val v = field.text.toString().trim(); if (v.isNotBlank()) { currentTab = "Chat"; showChat(); respond(v) } }.show()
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
        val about = settingCard("About Brian", "Alpha 0.6 · Native Android UI\nOffline English speech recognition (Vosk)\nSpoken replies use Android Text-to-Speech.")
        content.addView(about, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

    private fun settingCard(title: String, subtitle: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; background = rounded(panel); setPadding(dp(14), dp(13), dp(14), dp(13))
        addView(label(title, 16f, ink, true)); addView(label(subtitle, 12f, muted))
    }

    override fun onInit(code: Int) { if (code == TextToSpeech.SUCCESS) tts?.language = Locale.getDefault() }
    override fun onDestroy() { speechService?.stop(); speechService?.shutdown(); voskModel?.close(); tts?.shutdown(); super.onDestroy() }
}

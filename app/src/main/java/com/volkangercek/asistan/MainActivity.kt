package com.volkangercek.asistan

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView
    private lateinit var talk: Button
    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private var ttsReady = false
    private var active = false
    private var awake = false // false: yalnızca "Hey Jarvis" bekleniyor
    private val handler = Handler(Looper.getMainLooper())
    private val wakeWord = Regex("(jarvis|jarviz|carvis|carviz|çarvis|çarviz|jervis|cervis)", RegexOption.IGNORE_CASE)
    private var session = 0 // Durdurulan konuşmanın geç gelen cevaplarını yok saymak için
    private val history = mutableListOf<Message>()
    private val prefs by lazy { getSharedPreferences("jarvis", MODE_PRIVATE) }
    private val apiKey get() = prefs.getString("key", "").orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        tts = TextToSpeech(this) { result ->
            if (result == TextToSpeech.SUCCESS) {
                tts.language = Locale.forLanguageTag("tr-TR")
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        runOnUiThread { if (active && id == session.toString()) listen() }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(id: String?) {
                        runOnUiThread { stopTalking("Ses okunamadı") }
                    }
                })
                ttsReady = true
            }
        }
        if (apiKey.isEmpty()) askForKey()
    }

    private fun buildUi() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply {
            text = "Hazır"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.CYAN)
        }
        log = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
        }
        scroll = ScrollView(this).apply { addView(log) }
        talk = Button(this).apply {
            text = "Başlat"
            textSize = 20f
            setOnClickListener { if (active) stopTalking("Hazır") else startTalking() }
        }
        val settings = Button(this).apply {
            text = "API anahtarı"
            setOnClickListener { askForKey() }
        }
        val report = Button(this).apply {
            text = "Cevabı bildir"
            setOnClickListener { reportAnswer() }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(10, 14, 26))
            setPadding(pad, pad, pad, pad)
            // Android 15+ uygulamayı sistem çubuklarının altına çizer
            if (android.os.Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad + bars.bottom)
                insets
            }
            addView(status)
            addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(talk, LinearLayout.LayoutParams(-1, pad * 4))
            addView(report, LinearLayout.LayoutParams(-1, -2))
            addView(settings, LinearLayout.LayoutParams(-1, -2))
        })
    }

    private fun askForKey() {
        val input = EditText(this).apply {
            hint = "sk-ant-..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("Claude API anahtarı")
            .setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                val key = input.text.toString().trim()
                if (key.isNotEmpty()) prefs.edit().putString("key", key).apply()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun reportAnswer() {
        val answer = history.lastOrNull { it.role == "assistant" }?.text
        if (answer == null) return toast("Bildirilecek cevap yok")
        if (BuildConfig.REPORT_URL.isEmpty()) return toast("Bildirim adresi ayarlanmamış")
        if (active) stopTalking("Hazır")
        val note = EditText(this).apply { hint = "Sorun nedir? (isteğe bağlı)" }
        AlertDialog.Builder(this)
            .setTitle("Cevabı bildir")
            .setMessage("Son cevap ve notunuz geliştiriciye gönderilecek:\n\n$answer")
            .setView(note)
            .setPositiveButton("Gönder") { _, _ -> sendReport(answer, note.text.toString().trim()) }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun sendReport(answer: String, note: String) {
        val body = JSONObject().put("answer", answer).put("note", note).toString()
        thread {
            val sent = runCatching {
                val conn = URL(BuildConfig.REPORT_URL).openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 30_000
                    conn.doOutput = true
                    conn.setRequestProperty("content-type", "application/json")
                    conn.setRequestProperty("accept", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray()) }
                    conn.responseCode in 200..399
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
            runOnUiThread { toast(if (sent) "Bildiriminiz gönderildi" else "Gönderilemedi, tekrar deneyin") }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    /** Mikrofon izninden önce verinin nereye gittiğini açıklar ve onay alır. */
    private fun askConsent() {
        AlertDialog.Builder(this)
            .setTitle("Verileriniz")
            .setMessage(
                "Konuşmanız telefonunuzun konuşma tanıma servisiyle yazıya çevrilir. " +
                "\"Hey Jarvis\" sonrasında söyledikleriniz ve sohbet geçmişi, cevap üretmek için " +
                "Anthropic'e (Claude API) gönderilir."
            )
            .setPositiveButton("Kabul ediyorum") { _, _ ->
                prefs.edit().putBoolean("consent", true).apply()
                startTalking()
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun startTalking() {
        when {
            apiKey.isEmpty() -> askForKey()
            !prefs.getBoolean("consent", false) -> askConsent()
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            !SpeechRecognizer.isRecognitionAvailable(this) ->
                status.text = "Telefonda konuşma tanıma servisi yok"
            !ttsReady -> status.text = "Ses motoru hazır değil, tekrar deneyin"
            else -> {
                active = true
                awake = false
                talk.text = "Durdur"
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                listen()
            }
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) startTalking()
        else status.text = "Mikrofon izni gerekli"
    }

    private fun listen() {
        session++
        val current = session
        status.text = if (awake) "Dinliyorum..." else "\"Hey Jarvis\" deyin"
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    if (current != session) return
                    val heard = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (heard.isNullOrBlank()) retry(current) else handle(heard)
                }
                override fun onError(error: Int) {
                    if (current != session) return
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> retry(current)
                        else -> stopTalking("Dinleme hatası $error, tekrar dokunun")
                    }
                }
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            )
        }
    }

    /** Sessizlikte uyku moduna dönüp yeniden dinler. */
    private fun retry(current: Int) {
        awake = false
        handler.postDelayed({ if (active && current == session) listen() }, 500)
    }

    private fun handle(heard: String) {
        if (awake) return think(heard)
        val match = wakeWord.find(heard) ?: return retry(session)
        awake = true
        val command = heard.substring(match.range.last + 1).trim(' ', ',', '.', '!', '?')
        if (command.isNotEmpty()) return think(command)
        status.text = "Efendim?"
        tts.speak("Efendim?", TextToSpeech.QUEUE_FLUSH, null, session.toString())
    }

    private fun think(heard: String) {
        val current = session
        append("Sen", heard)
        status.text = "Düşünüyorum..."
        val request = history.takeLast(20).dropWhile { it.role != "user" } + Message("user", heard)
        val key = apiKey
        thread {
            val result = runCatching { ClaudeClient.ask(key, request) }
            runOnUiThread {
                if (current != session || !active) return@runOnUiThread
                result.onSuccess { answer ->
                    history.add(Message("user", heard))
                    history.add(Message("assistant", answer))
                    append("Jarvis", answer)
                    status.text = "Konuşuyorum..."
                    tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, current.toString())
                }.onFailure {
                    append("Hata", it.message ?: "Bağlantı kurulamadı")
                    stopTalking("Hata oluştu")
                }
            }
        }
    }

    private fun append(who: String, text: String) {
        log.append("$who: $text\n\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun stopTalking(message: String) {
        active = false
        session++
        recognizer?.destroy()
        recognizer = null
        tts.stop()
        talk.text = "Başlat"
        status.text = message
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onStop() {
        super.onStop()
        if (active) stopTalking("Hazır")
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts.shutdown()
        super.onDestroy()
    }
}

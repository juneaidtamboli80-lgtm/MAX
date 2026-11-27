package com.jarvis.assistant

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * Step 1 (UI) lives in assets/index.html. This activity connects it to
 * voice in (2), brain (3), voice out (4), phone control (5), wake word (6),
 * memory (7) and live stats (8).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private lateinit var memory: MemoryStore
    private lateinit var brain: Brain
    private lateinit var speaker: Speaker
    private lateinit var listener: Listener
    private lateinit var router: CommandRouter
    private lateinit var stats: SystemStats

    private var listening = false
    private var busy = false
    private var wakeMode = false
    private var awaitingCommand = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        memory = MemoryStore(this)
        brain = Brain(memory)
        speaker = Speaker(this)
        stats = SystemStats(this)
        router = CommandRouter(this, memory, stats)
        listener = Listener(this, { ui("partial", it) }, { onHeard(it) })

        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = WebViewClient()
        web.addJavascriptInterface(Bridge(), "Jarvis")
        web.loadUrl("file:///android_asset/index.html")

        WindowCompat.getInsetsController(window, web).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        val needed = mutableListOf<String>()
        if (!granted(Manifest.permission.RECORD_AUDIO)) needed.add(Manifest.permission.RECORD_AUDIO)
        if (!granted(Manifest.permission.CALL_PHONE)) needed.add(Manifest.permission.CALL_PHONE)
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1)
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    // ---------- JS bridge ----------
    inner class Bridge {
        @JavascriptInterface
        fun startListening() {
            runOnUiThread {
                awaitingCommand = true
                startListen(false)
            }
        }

        @JavascriptInterface
        fun stopListening() {
            runOnUiThread {
                listener.stop()
                listening = false
                ui(if (wakeMode) "standby" else "idle", "")
            }
        }

        @JavascriptInterface
        fun sendText(t: String) {
            runOnUiThread { handleUserText(t) }
        }

        @JavascriptInterface
        fun getStats(): String = stats.snapshot(listening).toString()

        @JavascriptInterface
        fun getSettings(): String = JSONObject()
            .put("hasKey", memory.key().isNotBlank())
            .put("model", memory.model())
            .put("wake", wakeMode)
            .put("phoneControl", JarvisAccessibilityService.instance != null)
            .toString()

        @JavascriptInterface
        fun saveSettings(key: String, model: String) {
            memory.setKey(key)
            memory.setModel(model)
        }

        @JavascriptInterface
        fun openAccessibility() {
            runOnUiThread { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }

        @JavascriptInterface
        fun setWake(on: Boolean) {
            runOnUiThread {
                wakeMode = on
                awaitingCommand = false
                if (on) {
                    startListen(true)
                } else {
                    listener.stop()
                    listening = false
                    ui("idle", "")
                }
            }
        }
    }

    // ---------- voice flow ----------
    private fun startListen(passive: Boolean) {
        if (!granted(Manifest.permission.RECORD_AUDIO)) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        speaker.stop()
        listening = true
        ui(if (passive) "standby" else "listening", "")
        listener.start()
    }

    private fun onHeard(text: String?) {
        listening = false
        if (text.isNullOrBlank()) {
            awaitingCommand = false
            if (wakeMode && !busy) scheduleWake() else if (!busy) ui("idle", "")
            return
        }
        if (wakeMode && !awaitingCommand) {
            val m = Regex("\\b(max|mac|maks|makes)\\b", RegexOption.IGNORE_CASE).find(text)
            if (m == null) {
                scheduleWake()
                return
            }
            val cmd = text.substring(m.range.last + 1).trim().trim(',', '.', '!')
            if (cmd.isNotEmpty()) {
                handleUserText(cmd)
            } else {
                awaitingCommand = true
                ui("wake", "")
                startListen(false)
            }
        } else {
            awaitingCommand = false
            handleUserText(text)
        }
    }

    private fun scheduleWake() {
        web.postDelayed({
            if (wakeMode && !busy && !listening) startListen(true)
        }, 400)
    }

    private fun handleUserText(text: String) {
        busy = true
        ui("user", text)
        val local = router.tryHandle(text)
        if (local != null) {
            say(local)
            return
        }
        ui("thinking", "")
        thread {
            val (ok, reply) = brain.ask(text)
            if (ok) {
                memory.addTurn("user", text)
                memory.addTurn("model", reply)
            }
            runOnUiThread { say(reply) }
        }
    }

    private fun say(text: String) {
        ui("reply", text)
        ui("speaking", "")
        speaker.speak(text) {
            runOnUiThread {
                busy = false
                ui(if (wakeMode) "standby" else "idle", "")
                if (wakeMode) scheduleWake()
            }
        }
    }

    private fun ui(state: String, text: String) {
        val js = "window.onJarvis && window.onJarvis(${JSONObject.quote(state)}, ${JSONObject.quote(text)})"
        runOnUiThread { web.evaluateJavascript(js, null) }
    }

    override fun onDestroy() {
        listener.stop()
        speaker.shutdown()
        super.onDestroy()
    }
}

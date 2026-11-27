package com.jarvis.assistant

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Step 4: voice output with Android TextToSpeech. */
class Speaker(ctx: Context) {
    private var ready = false
    private var done: (() -> Unit)? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("en", "IN")
                tts?.setPitch(0.9f)
                tts?.setSpeechRate(1.0f)
                ready = true
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finish() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish() }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finish() }
        })
    }

    private fun finish() {
        val cb = done
        done = null
        cb?.invoke()
    }

    /** onDone is called from a background thread. */
    fun speak(text: String, onDone: () -> Unit) {
        if (!ready) {
            onDone()
            return
        }
        done = onDone
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis")
    }

    fun stop() {
        done = null
        tts?.stop()
    }

    fun shutdown() {
        tts?.shutdown()
    }
}

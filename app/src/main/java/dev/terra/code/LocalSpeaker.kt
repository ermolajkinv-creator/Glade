package dev.terra.code

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** One engine per visible character. Do not select voices that need the network. */
internal class LocalSpeaker(
    private val context: Context,
    private val onTalking: (Boolean) -> Unit,
    private val pitch: Int,
    private val rate: Int,
    private val onUnavailable: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var initialized = false
    private var closed = false
    private var pending: String? = null
    private var serial = 0

    fun say(body: String) {
        if (closed) return
        stop()
        pending = answerPieces(body).filter { it.language == null }.joinToString(" ") { it.body }
            .replace(Regex("[*#`]+"), "").trim()
        if (pending.isNullOrEmpty()) return
        if (initialized) return speak()
        if (engine != null) return
        try {
            engine = TextToSpeech(context.applicationContext) { status ->
                handler.post {
                    if (closed) return@post
                    initialized = status == TextToSpeech.SUCCESS
                    if (!initialized) {
                        runCatching { engine?.shutdown() }
                        engine = null
                        if (pending != null) unavailable()
                    } else speak()
                }
            }
        } catch (_: RuntimeException) { unavailable() }
    }

    private fun unavailable() {
        stop()
        onUnavailable()
    }

    private fun speak() {
        val text = pending ?: return
        val tts = engine ?: return
        pending = null
        val generation = ++serial
        try {
            val language = if (text.any { it in 'А'..'я' || it == 'ё' || it == 'Ё' }) "ru"
                else if (text.any { it in 'A'..'Z' || it in 'a'..'z' }) "en" else Locale.getDefault().language
            val voice = tts.voices.orEmpty().filter {
                !it.isNetworkConnectionRequired && it.locale.language == language &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }.maxByOrNull { it.quality } ?: return unavailable()
            if (tts.setVoice(voice) != TextToSpeech.SUCCESS) return unavailable()
            tts.setPitch(pitch / 100f)
            tts.setSpeechRate(rate / 100f)
            val parts = speechParts(text, TextToSpeech.getMaxSpeechInputLength().coerceIn(64, 3500))
            val finalId = "$generation-${parts.lastIndex}"
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                private fun dispatch(id: String?, block: () -> Unit) {
                    if (id?.startsWith("$generation-") != true) return
                    handler.post { if (!closed && serial == generation) block() }
                }
                override fun onStart(id: String?) = dispatch(id) { onTalking(true) }
                override fun onDone(id: String?) = dispatch(id) { if (id == finalId) onTalking(false) }
                @Deprecated("Android TTS callback")
                override fun onError(id: String?) = dispatch(id, ::unavailable)
                override fun onStop(id: String?, interrupted: Boolean) = dispatch(id) { onTalking(false) }
            })
            for ((i, part) in parts.withIndex()) {
                if (tts.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                        null, "$generation-$i") != TextToSpeech.SUCCESS) return unavailable()
            }
        } catch (_: RuntimeException) { unavailable() }
    }

    fun stop() {
        serial++
        pending = null
        runCatching { engine?.stop() }
        onTalking(false)
    }

    fun close() {
        closed = true
        stop()
        handler.removeCallbacksAndMessages(null)
        runCatching { engine?.shutdown() }
        engine = null
    }
}

internal fun speechParts(text: String, limit: Int): List<String> = buildList {
    require(limit >= 2)
    var start = 0
    while (start < text.length) {
        var end = (start + limit).coerceAtMost(text.length)
        if (end < text.length) {
            val space = text.lastIndexOf(' ', end - 1)
            if (space > start + limit / 2) end = space + 1
            if (text[end - 1].isHighSurrogate()) end--
        }
        add(text.substring(start, end))
        start = end
    }
}

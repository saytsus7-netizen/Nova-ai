package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class NovaTtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    private var activeToken: String? = null
    private var onCompleteCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(appContext, this)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                if (utteranceId == activeToken) {
                    _speakingId.value = null
                    val cb = onCompleteCallback
                    onCompleteCallback = null
                    cb?.invoke()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == activeToken) {
                    _speakingId.value = null
                    val cb = onCompleteCallback
                    onCompleteCallback = null
                    cb?.invoke()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == activeToken) {
                    _speakingId.value = null
                    val cb = onCompleteCallback
                    onCompleteCallback = null
                    cb?.invoke()
                }
            }
        })
    }

    override fun onInit(status: Int) {
        isReady = status == TextToSpeech.SUCCESS
    }

    fun speak(
        id: String,
        rawText: String,
        preferredLang: String = "en-US",
        onComplete: (() -> Unit)? = null
    ) {
        val clean = rawText
            .replace(Regex("[*_#`>~|]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isEmpty() || !isReady) {
            onComplete?.invoke()
            return
        }

        stop()

        val hasDevanagari = Regex("[\\u0900-\\u097F]").containsMatchIn(clean)
        val locale = when {
            hasDevanagari -> Locale.forLanguageTag("hi-IN")
            preferredLang == "hi-IN" -> Locale.forLanguageTag("hi-IN")
            else -> Locale.US
        }
        tts?.language = locale
        tts?.setSpeechRate(0.95f)

        val chunks = splitChunks(clean)
        val finalToken = UUID.randomUUID().toString()
        activeToken = finalToken
        onCompleteCallback = onComplete
        _speakingId.value = id

        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val uttId = if (index == chunks.lastIndex) finalToken else "chunk_${index}_$finalToken"
            tts?.speak(chunk, mode, null, uttId)
        }
    }

    fun stop() {
        activeToken = null
        onCompleteCallback = null
        _speakingId.value = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isReady = false
    }

    private fun splitChunks(text: String): List<String> {
        val sentences = Regex("[^.!?\\u0964]+[.!?\\u0964]*\\s*")
            .findAll(text)
            .map { it.value }
            .toList()
            .ifEmpty { listOf(text) }
        val result = mutableListOf<String>()
        var current = StringBuilder()
        for (sentence in sentences) {
            if (current.isNotEmpty() && current.length + sentence.length > 200) {
                result.add(current.toString().trim())
                current = StringBuilder(sentence)
            } else {
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString().trim())
        }
        return result.ifEmpty { listOf(text) }
    }
}

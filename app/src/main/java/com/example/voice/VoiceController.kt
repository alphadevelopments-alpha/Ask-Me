package com.example.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceUiState(
    val speakingMessageId: String? = null
)

class VoiceController(
    context: Context,
    private val onSpeechError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeakRequest: Pair<String, String>? = null

    fun toggleSpeakMessage(messageId: String, markdownText: String) {
        if (_state.value.speakingMessageId == messageId) {
            stopSpeaking()
            return
        }
        speakMessage(messageId, markdownText)
    }

    fun speakMessage(messageId: String, markdownText: String) {
        val cleanText = cleanMarkdownForSpeech(markdownText)
        if (cleanText.isBlank()) return

        ensureTtsInitialized()
        if (!ttsReady) {
            pendingSpeakRequest = messageId to cleanText
            _state.value = _state.value.copy(speakingMessageId = messageId)
            return
        }

        _state.value = _state.value.copy(speakingMessageId = messageId)
        textToSpeech?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stopSpeaking() {
        pendingSpeakRequest = null
        runCatching { textToSpeech?.stop() }
        if (_state.value.speakingMessageId != null) {
            _state.value = _state.value.copy(speakingMessageId = null)
        }
    }

    private fun ensureTtsInitialized() {
        if (textToSpeech != null) return
        textToSpeech = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val tts = textToSpeech
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(speakingMessageId = utteranceId)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (_state.value.speakingMessageId == utteranceId) {
                                _state.value = _state.value.copy(speakingMessageId = null)
                            }
                        }
                    }
                })
                ttsReady = true
                val pending = pendingSpeakRequest
                pendingSpeakRequest = null
                if (pending != null) {
                    tts?.speak(pending.second, TextToSpeech.QUEUE_FLUSH, null, pending.first)
                }
            } else {
                ttsReady = false
                pendingSpeakRequest = null
                mainHandler.post {
                    _state.value = _state.value.copy(speakingMessageId = null)
                    onSpeechError("Text-to-speech is unavailable on this device.")
                }
            }
        }
    }

    fun release() {
        stopSpeaking()
        runCatching { textToSpeech?.shutdown() }
        textToSpeech = null
        ttsReady = false
    }

    companion object {
        fun cleanMarkdownForSpeech(markdown: String): String {
            return markdown
                .replace(Regex("```[\\s\\S]*?```"), " Code snippet included. ")
                .replace(Regex("`([^`]+)`"), "$1")
                .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
                .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
                .replace(Regex("[*_~>]+"), "")
                .replace(Regex("\\|"), ", ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}

package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.MediaAttachmentHelper
import com.example.data.local.ChatAttachment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceController"

enum class VoiceCaptureMode {
    NONE,
    DICTATION,
    AUDIO_CLIP
}

data class VoiceUiState(
    val captureMode: VoiceCaptureMode = VoiceCaptureMode.NONE,
    val liveTranscript: String = "",
    val audioLevel: Float = 0f,
    val speakingMessageId: String? = null
) {
    val isCapturing: Boolean get() = captureMode != VoiceCaptureMode.NONE
}

class VoiceController(
    private val context: Context,
    private val onTranscriptFinalized: (String) -> Unit,
    private val onAudioClipRecorded: (ChatAttachment) -> Unit,
    private val onVoiceError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaRecorder: MediaRecorder? = null
    private var activeRecordingFile: File? = null
    private var recordingStartMs: Long = 0L

    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeakRequest: Pair<String, String>? = null

    private val amplitudePollRunnable = object : Runnable {
        override fun run() {
            val recorder = mediaRecorder ?: return
            if (_state.value.captureMode == VoiceCaptureMode.AUDIO_CLIP) {
                val amp = runCatching { recorder.maxAmplitude }.getOrDefault(0)
                val normalized = (amp / 18000f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(audioLevel = normalized)
                mainHandler.postDelayed(this, 80L)
            }
        }
    }

    fun startVoiceInput() {
        stopSpeaking()
        if (_state.value.isCapturing) {
            stopVoiceInput(cancel = false)
            return
        }

        if (SpeechRecognizer.isRecognitionAvailable(appContext)) {
            startSpeechDictation()
        } else {
            startAudioClipRecording()
        }
    }

    fun stopVoiceInput(cancel: Boolean = false) {
        when (_state.value.captureMode) {
            VoiceCaptureMode.DICTATION -> stopSpeechDictation(cancel)
            VoiceCaptureMode.AUDIO_CLIP -> stopAudioClipRecording(cancel)
            VoiceCaptureMode.NONE -> Unit
        }
    }

    private fun startSpeechDictation() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            captureMode = VoiceCaptureMode.DICTATION,
                            liveTranscript = "",
                            audioLevel = 0.1f
                        )
                    }

                    override fun onBeginningOfSpeech() = Unit

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(audioLevel = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(audioLevel = 0f)
                    }

                    override fun onError(error: Int) {
                        Log.w(TAG, "SpeechRecognizer error code=$error")
                        val partial = _state.value.liveTranscript.trim()
                        cleanupRecognizer()
                        _state.value = _state.value.copy(
                            captureMode = VoiceCaptureMode.NONE,
                            liveTranscript = "",
                            audioLevel = 0f
                        )
                        if (partial.isNotEmpty()) {
                            onTranscriptFinalized(partial)
                        } else if (error == SpeechRecognizer.ERROR_CLIENT ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                        ) {
                            // Fall back seamlessly to direct Gemini audio recording on emulators/devices
                            startAudioClipRecording()
                        } else if (error != SpeechRecognizer.ERROR_NO_MATCH &&
                            error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        ) {
                            onVoiceError("Voice recognition unavailable right now. Recording voice note instead.")
                            startAudioClipRecording()
                        } else {
                            onVoiceError("Didn't catch any speech. Tap the mic to try again.")
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        val fallback = _state.value.liveTranscript.trim()
                        cleanupRecognizer()
                        _state.value = _state.value.copy(
                            captureMode = VoiceCaptureMode.NONE,
                            liveTranscript = "",
                            audioLevel = 0f
                        )
                        val finalResult = text.ifEmpty { fallback }
                        if (finalResult.isNotEmpty()) {
                            onTranscriptFinalized(finalResult)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty()
                        if (text.isNotEmpty()) {
                            _state.value = _state.value.copy(liveTranscript = text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }

                _state.value = _state.value.copy(
                    captureMode = VoiceCaptureMode.DICTATION,
                    liveTranscript = "",
                    audioLevel = 0.05f
                )
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer, falling back to audio clip", e)
                cleanupRecognizer()
                startAudioClipRecording()
            }
        }
    }

    private fun stopSpeechDictation(cancel: Boolean) {
        mainHandler.post {
            val pending = _state.value.liveTranscript.trim()
            if (cancel) {
                speechRecognizer?.cancel()
                cleanupRecognizer()
                _state.value = _state.value.copy(
                    captureMode = VoiceCaptureMode.NONE,
                    liveTranscript = "",
                    audioLevel = 0f
                )
            } else {
                speechRecognizer?.stopListening()
                if (pending.isNotEmpty()) {
                    cleanupRecognizer()
                    _state.value = _state.value.copy(
                        captureMode = VoiceCaptureMode.NONE,
                        liveTranscript = "",
                        audioLevel = 0f
                    )
                    onTranscriptFinalized(pending)
                }
            }
        }
    }

    private fun startAudioClipRecording() {
        try {
            val dir = MediaAttachmentHelper.getAttachmentsDir(appContext)
            val file = File(dir, "voice_${UUID.randomUUID()}.m4a")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(16_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }

            mediaRecorder = recorder
            activeRecordingFile = file
            recordingStartMs = System.currentTimeMillis()
            _state.value = _state.value.copy(
                captureMode = VoiceCaptureMode.AUDIO_CLIP,
                liveTranscript = "",
                audioLevel = 0.1f
            )
            mainHandler.post(amplitudePollRunnable)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaRecorder", e)
            cleanupRecorder(deleteFile = true)
            _state.value = _state.value.copy(
                captureMode = VoiceCaptureMode.NONE,
                liveTranscript = "",
                audioLevel = 0f
            )
            onVoiceError("Unable to access the microphone on this device.")
        }
    }

    private fun stopAudioClipRecording(cancel: Boolean) {
        mainHandler.removeCallbacks(amplitudePollRunnable)
        val file = activeRecordingFile
        val duration = (System.currentTimeMillis() - recordingStartMs).coerceAtLeast(0L)
        val recorder = mediaRecorder
        mediaRecorder = null
        activeRecordingFile = null

        _state.value = _state.value.copy(
            captureMode = VoiceCaptureMode.NONE,
            liveTranscript = "",
            audioLevel = 0f
        )

        val stoppedCleanly = runCatching {
            recorder?.stop()
        }.isSuccess
        runCatching { recorder?.release() }

        if (cancel || !stoppedCleanly || file == null || !file.exists() || file.length() == 0L || duration < 400L) {
            runCatching { file?.delete() }
            if (!cancel && duration < 400L) {
                onVoiceError("Recording was too short. Hold or speak a little longer.")
            }
            return
        }

        onAudioClipRecorded(
            ChatAttachment(
                localPath = file.absolutePath,
                mimeType = "audio/mp4",
                isVideo = false,
                isAudio = true,
                durationMs = duration,
                sizeBytes = file.length()
            )
        )
    }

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
                    onVoiceError("Text-to-speech is unavailable on this device.")
                }
            }
        }
    }

    private fun cleanupRecognizer() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun cleanupRecorder(deleteFile: Boolean) {
        mainHandler.removeCallbacks(amplitudePollRunnable)
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        if (deleteFile) {
            runCatching { activeRecordingFile?.delete() }
        }
        activeRecordingFile = null
    }

    fun release() {
        cleanupRecognizer()
        cleanupRecorder(deleteFile = true)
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

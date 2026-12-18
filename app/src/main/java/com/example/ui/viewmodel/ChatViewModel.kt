package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.LiveContextProvider
import com.example.data.MediaAttachmentHelper
import com.example.data.ThemeMode
import com.example.data.UserPreferencesRepository
import com.example.data.ai.GeminiChatService
import com.example.data.ai.StreamChunk
import com.example.data.local.AppDatabase
import com.example.data.local.AttachmentSerializer
import com.example.data.local.ChatAttachment
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatProjectEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.ChatSourceLink
import com.example.voice.VoiceController
import com.example.voice.VoiceUiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private const val TAG = "ChatViewModel"

sealed interface StreamingStatus {
    data object Idle : StreamingStatus
    data object Thinking : StreamingStatus
    data class Streaming(
        val sessionId: String,
        val text: String,
        val sources: List<ChatSourceLink> = emptyList()
    ) : StreamingStatus
}

enum class HistoryGroup(val label: String) {
    PINNED("Pinned"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    PREVIOUS_7_DAYS("Previous 7 Days"),
    OLDER("Older")
}

data class GroupedSessions(
    val group: HistoryGroup,
    val sessions: List<ChatSessionEntity>
)

data class AuthAccountUi(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String?
)

sealed interface AppEntryState {
    data object Loading : AppEntryState
    data object Login : AppEntryState
    data object Onboarding : AppEntryState
    data object MainChat : AppEntryState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(application: Application) : AndroidViewModel(application) {

    private val database by lazy { AppDatabase.getInstance(application) }
    private val attachmentsDir by lazy { File(application.filesDir, "attachments") }
    private val repository by lazy { ChatRepository(database.chatDao(), attachmentsDir) }
    private val preferencesRepository by lazy { UserPreferencesRepository(application) }
    private val geminiService = GeminiChatService()

    private val _startupResolved = MutableStateFlow(false)
    private val _firebaseUser = MutableStateFlow<FirebaseUser?>(null)
    private var authStateListener: FirebaseAuth.AuthStateListener? = null

    val themeMode: StateFlow<ThemeMode> = _startupResolved
        .filter { it }
        .flatMapLatest { preferencesRepository.themeMode }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ThemeMode.SYSTEM
        )

    val autoReadReplies: StateFlow<Boolean> = _startupResolved
        .filter { it }
        .flatMapLatest { preferencesRepository.autoReadReplies }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val currentAccount: StateFlow<AuthAccountUi?> = _firebaseUser
        .map { user ->
            user?.let {
                AuthAccountUi(
                    uid = it.uid,
                    displayName = it.displayName,
                    email = it.email,
                    photoUrl = it.photoUrl?.toString()
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    val appEntryState: StateFlow<AppEntryState> = combine(
        _startupResolved,
        _startupResolved.filter { it }.flatMapLatest { preferencesRepository.onboardingCompleted },
        _firebaseUser
    ) { resolved, onboardingDone, user ->
        when {
            !resolved -> AppEntryState.Loading
            user == null -> AppEntryState.Login
            !onboardingDone -> AppEntryState.Onboarding
            else -> AppEntryState.MainChat
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppEntryState.Loading
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val projects: StateFlow<List<ChatProjectEntity>> = _startupResolved
        .filter { it }
        .flatMapLatest { repository.observeAllProjects() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    val activeProject: StateFlow<ChatProjectEntity?> = combine(projects, _activeProjectId) { projectList, activeId ->
        if (activeId == null) null else projectList.firstOrNull { it.id == activeId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val sessions: StateFlow<List<ChatSessionEntity>> = combine(
        _startupResolved.filter { it },
        _searchQuery
    ) { _, query -> query }
        .flatMapLatest { query -> repository.observeSessions(query) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val activeProjectSessions: StateFlow<List<ChatSessionEntity>> = combine(
        sessions,
        _activeProjectId
    ) { allSessions, projectId ->
        if (projectId == null) emptyList() else allSessions.filter { it.projectId == projectId }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _currentSessionId = MutableStateFlow<String?>(null)
    val currentSessionId: StateFlow<String?> = _currentSessionId.asStateFlow()

    val currentMessages: StateFlow<List<ChatMessageEntity>> = combine(
        _startupResolved.filter { it },
        _currentSessionId
    ) { _, id -> id }
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _pendingAttachments = MutableStateFlow<List<ChatAttachment>>(emptyList())
    val pendingAttachments: StateFlow<List<ChatAttachment>> = _pendingAttachments.asStateFlow()

    private val _isAttachingMedia = MutableStateFlow(false)
    val isAttachingMedia: StateFlow<Boolean> = _isAttachingMedia.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessageEntity?>(null)
    val editingMessage: StateFlow<ChatMessageEntity?> = _editingMessage.asStateFlow()

    private val _streamingStatus = MutableStateFlow<StreamingStatus>(StreamingStatus.Idle)
    val streamingStatus: StateFlow<StreamingStatus> = _streamingStatus.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _hasLocationPermission = MutableStateFlow(false)
    val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

    private val _liveLocationLabel = MutableStateFlow<String?>(null)
    val liveLocationLabel: StateFlow<String?> = _liveLocationLabel.asStateFlow()

    private val voiceController by lazy {
        VoiceController(
            context = application,
            onSpeechError = { message ->
                _errorBanner.value = message
            }
        )
    }

    val voiceState: StateFlow<VoiceUiState> by lazy { voiceController.state }

    private var activeStreamJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val auth = Firebase.auth
            _firebaseUser.value = auth.currentUser
            preferencesRepository.getCachedThemeMode()
            preferencesRepository.getCachedOnboardingCompleted()
            AppDatabase.getInstance(getApplication())

            withContext(Dispatchers.Main.immediate) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    _firebaseUser.value = firebaseAuth.currentUser
                }
                authStateListener = listener
                auth.addAuthStateListener(listener)
                _firebaseUser.value = auth.currentUser
                _startupResolved.value = true
            }
            refreshLocationStatus()
        }
    }

    fun markFirstLaunchAuthCompleted() {
        viewModelScope.launch {
            preferencesRepository.setFirstLaunchAuthCompleted(true)
        }
    }

    fun markOnboardingCompleted() {
        viewModelScope.launch {
            preferencesRepository.setOnboardingCompleted(true)
        }
    }

    fun onSignedOut() {
        stopGenerating()
        voiceController.stopSpeaking()
        _editingMessage.value = null
        _currentSessionId.value = null
        _activeProjectId.value = null
        _inputText.value = ""
        _pendingAttachments.value = emptyList()
        _errorBanner.value = null
        viewModelScope.launch {
            preferencesRepository.setFirstLaunchAuthCompleted(false)
        }
    }

    fun setAutoReadReplies(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoReadReplies(enabled)
        }
        if (!enabled) {
            voiceController.stopSpeaking()
        }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        voiceController.toggleSpeakMessage(messageId, text)
    }

    fun stopSpeaking() {
        voiceController.stopSpeaking()
    }

    override fun onCleared() {
        authStateListener?.let { listener ->
            runCatching { Firebase.auth.removeAuthStateListener(listener) }
        }
        authStateListener = null
        voiceController.release()
        super.onCleared()
    }

    fun refreshLocationStatus() {
        val granted = LiveContextProvider.hasLocationPermission(getApplication())
        _hasLocationPermission.value = granted
        if (!granted) {
            _liveLocationLabel.value = null
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = LiveContextProvider.capture(getApplication())
            _liveLocationLabel.value = when {
                !snapshot.locationLabel.isNullOrBlank() -> snapshot.locationLabel
                snapshot.latitude != null && snapshot.longitude != null ->
                    "%.2f, %.2f".format(Locale.US, snapshot.latitude, snapshot.longitude)
                else -> "Enabled"
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateInputText(text: String) {
        _inputText.value = text
    }

    fun clearErrorBanner() {
        _errorBanner.value = null
    }

    fun startNewChat(inActiveProject: Boolean = false) {
        stopGenerating()
        if (!inActiveProject) {
            _activeProjectId.value = null
        }
        _editingMessage.value = null
        _currentSessionId.value = null
        _pendingAttachments.value = emptyList()
        _inputText.value = ""
        _errorBanner.value = null
    }

    fun openProject(projectId: String) {
        stopGenerating()
        _editingMessage.value = null
        _activeProjectId.value = projectId
        _currentSessionId.value = null
        _pendingAttachments.value = emptyList()
        _inputText.value = ""
        _errorBanner.value = null
    }

    fun exitProject() {
        stopGenerating()
        _editingMessage.value = null
        _activeProjectId.value = null
        _currentSessionId.value = null
        _pendingAttachments.value = emptyList()
        _inputText.value = ""
        _errorBanner.value = null
    }

    fun createProject(name: String, instructions: String, colorIndex: Int) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            stopGenerating()
            val project = repository.createProject(cleanName, instructions, colorIndex)
            _activeProjectId.value = project.id
            _currentSessionId.value = null
            _pendingAttachments.value = emptyList()
            _inputText.value = ""
            _errorBanner.value = null
        }
    }

    fun updateProject(projectId: String, name: String, instructions: String, colorIndex: Int) {
        viewModelScope.launch {
            repository.updateProject(projectId, name, instructions, colorIndex)
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            if (_activeProjectId.value == projectId) {
                stopGenerating()
                _activeProjectId.value = null
                _currentSessionId.value = null
            }
            repository.deleteProject(projectId)
        }
    }

    fun moveSessionToProject(sessionId: String, projectId: String?) {
        viewModelScope.launch {
            repository.moveSessionToProject(sessionId, projectId)
            if (_currentSessionId.value == sessionId) {
                _activeProjectId.value = projectId
            }
        }
    }

    fun selectSession(sessionId: String) {
        if (_currentSessionId.value == sessionId) return
        stopGenerating()
        _editingMessage.value = null
        val matched = sessions.value.firstOrNull { it.id == sessionId }
        if (matched != null) {
            _activeProjectId.value = matched.projectId
        } else {
            viewModelScope.launch {
                val loaded = repository.getSessionById(sessionId)
                if (_currentSessionId.value == sessionId) {
                    _activeProjectId.value = loaded?.projectId
                }
            }
        }
        _currentSessionId.value = sessionId
        _pendingAttachments.value = emptyList()
        _errorBanner.value = null
    }

    fun renameSession(sessionId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameSession(sessionId, newTitle)
        }
    }

    fun togglePinSession(session: ChatSessionEntity) {
        viewModelScope.launch {
            repository.toggleSessionPinned(session.id, !session.isPinned)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            if (_currentSessionId.value == sessionId) {
                stopGenerating()
                _editingMessage.value = null
                _currentSessionId.value = null
            }
            repository.deleteSession(sessionId)
        }
    }

    fun prepareShareTranscript(
        session: ChatSessionEntity,
        onReady: (title: String, transcript: String?) -> Unit
    ) {
        viewModelScope.launch {
            val messages = repository.getMessagesOnce(session.id)
                .filterNot { it.isError }
            if (messages.isEmpty()) {
                onReady(session.title, null)
                return@launch
            }
            val body = messages.mapNotNull { message ->
                val speaker = if (message.role == "user") "You" else "Ask Me"
                val content = message.text.trim().ifEmpty {
                    val attachments = AttachmentSerializer.fromJson(message.attachmentsJson)
                    when {
                        attachments.any { it.isAudio } -> "[Audio attachment]"
                        attachments.any { it.isVideo } -> "[Video attachment]"
                        attachments.isNotEmpty() -> "[Image attachment]"
                        else -> ""
                    }
                }
                if (content.isNotEmpty()) "$speaker: $content" else null
            }.joinToString("\n\n")

            val transcript = if (body.isNotEmpty()) {
                "${session.title}\n\n$body"
            } else {
                null
            }
            onReady(session.title, transcript)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            stopGenerating()
            _editingMessage.value = null
            _currentSessionId.value = null
            _pendingAttachments.value = emptyList()
            repository.clearAllHistory()
        }
    }

    fun attachMediaFromUri(uri: Uri, isVideoHint: Boolean? = null) {
        if (_pendingAttachments.value.size >= 4) {
            _errorBanner.value = "You can attach up to 4 items per message."
            return
        }
        viewModelScope.launch {
            _isAttachingMedia.value = true
            try {
                val attachment = MediaAttachmentHelper.importMediaFromUri(
                    context = getApplication(),
                    uri = uri,
                    isVideoHint = isVideoHint
                )
                _pendingAttachments.value = _pendingAttachments.value + attachment
            } catch (e: Exception) {
                Log.e(TAG, "Media import failed", e)
                _errorBanner.value = e.localizedMessage ?: "Could not attach selected media."
            } finally {
                _isAttachingMedia.value = false
            }
        }
    }

    fun removePendingAttachment(attachmentId: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.id == attachmentId }
    }

    fun toggleFeedback(messageId: String, desiredFeedback: Int) {
        viewModelScope.launch {
            val current = currentMessages.value.firstOrNull { it.id == messageId } ?: return@launch
            val next = if (current.feedback == desiredFeedback) 0 else desiredFeedback
            repository.updateMessageFeedback(messageId, next)
        }
    }

    fun startEditingMessage(message: ChatMessageEntity) {
        if (_streamingStatus.value !is StreamingStatus.Idle) return
        if (message.role != "user") return
        _editingMessage.value = message
        _inputText.value = message.text
        _pendingAttachments.value = AttachmentSerializer.fromJson(message.attachmentsJson)
        _errorBanner.value = null
    }

    fun cancelEditingMessage() {
        _editingMessage.value = null
        _inputText.value = ""
        _pendingAttachments.value = emptyList()
    }

    fun sendQuickPrompt(prompt: String) {
        _editingMessage.value = null
        _inputText.value = prompt
        sendMessage()
    }

    fun sendMessage() {
        if (_streamingStatus.value !is StreamingStatus.Idle) return
        voiceController.stopSpeaking()
        val editingTarget = _editingMessage.value
        val prompt = _inputText.value.trim()
        val attachments = _pendingAttachments.value
        if (prompt.isEmpty() && attachments.isEmpty()) return

        _editingMessage.value = null
        _inputText.value = ""
        _pendingAttachments.value = emptyList()
        _errorBanner.value = null

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (editingTarget != null) {
                val targetSessionId = editingTarget.sessionId
                val allMessages = repository.getMessagesOnce(targetSessionId)
                val editIndex = allMessages.indexOfFirst { it.id == editingTarget.id }
                val priorMessages = if (editIndex >= 0) {
                    allMessages.subList(0, editIndex)
                } else {
                    allMessages
                }
                val projectIdForSession = repository.getSessionById(targetSessionId)?.projectId ?: _activeProjectId.value
                if (projectIdForSession != null) {
                    repository.updateProjectTimestamp(projectIdForSession, now)
                }
                repository.deleteMessagesFrom(targetSessionId, editingTarget.createdAt)
                repository.saveMessage(
                    sessionId = targetSessionId,
                    role = "user",
                    text = prompt,
                    attachments = attachments,
                    createdAt = now
                )
                launchStreamingResponse(
                    sessionId = targetSessionId,
                    priorMessages = priorMessages,
                    userPrompt = prompt,
                    attachments = attachments
                )
                return@launch
            }

            val projectIdForSession = _activeProjectId.value
            val sessionId = _currentSessionId.value ?: run {
                val newId = UUID.randomUUID().toString()
                val title = generateSessionTitle(prompt, attachments)
                _currentSessionId.value = newId
                repository.createOrUpdateSession(
                    ChatSessionEntity(
                        id = newId,
                        title = title,
                        projectId = projectIdForSession,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                newId
            }
            if (projectIdForSession != null) {
                repository.updateProjectTimestamp(projectIdForSession, now)
            }

            val priorMessages = repository.getMessagesOnce(sessionId)
            repository.saveMessage(
                sessionId = sessionId,
                role = "user",
                text = prompt,
                attachments = attachments,
                createdAt = now
            )

            launchStreamingResponse(
                sessionId = sessionId,
                priorMessages = priorMessages,
                userPrompt = prompt,
                attachments = attachments
            )
        }
    }

    fun regenerateResponse(modelMessage: ChatMessageEntity) {
        if (_streamingStatus.value !is StreamingStatus.Idle) return
        val sessionId = modelMessage.sessionId

        viewModelScope.launch {
            val allMessages = repository.getMessagesOnce(sessionId)
            val modelIndex = allMessages.indexOfFirst { it.id == modelMessage.id }
            if (modelIndex <= 0) return@launch

            val precedingUser = allMessages.subList(0, modelIndex)
                .lastOrNull { it.role == "user" } ?: return@launch

            val priorBeforeUser = allMessages.takeWhile { it.id != precedingUser.id }
            val userAttachments = AttachmentSerializer.fromJson(precedingUser.attachmentsJson)

            repository.deleteMessagesFrom(sessionId, modelMessage.createdAt)

            launchStreamingResponse(
                sessionId = sessionId,
                priorMessages = priorBeforeUser,
                userPrompt = precedingUser.text,
                attachments = userAttachments
            )
        }
    }

    fun stopGenerating() {
        val job = activeStreamJob ?: return
        activeStreamJob = null
        val partialState = _streamingStatus.value
        job.cancel()
        _streamingStatus.value = StreamingStatus.Idle

        if (partialState is StreamingStatus.Streaming && partialState.text.isNotBlank()) {
            viewModelScope.launch {
                repository.saveMessage(
                    sessionId = partialState.sessionId,
                    role = "model",
                    text = partialState.text,
                    isError = false
                )
            }
        }
    }

    private fun launchStreamingResponse(
        sessionId: String,
        priorMessages: List<ChatMessageEntity>,
        userPrompt: String,
        attachments: List<ChatAttachment>
    ) {
        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            _streamingStatus.value = StreamingStatus.Thinking
            val liveContext = LiveContextProvider.captureFast(getApplication())
            _hasLocationPermission.value = liveContext.hasLocationPermission
            if (liveContext.hasLocationPermission) {
                _liveLocationLabel.value = when {
                    !liveContext.locationLabel.isNullOrBlank() -> liveContext.locationLabel
                    liveContext.latitude != null && liveContext.longitude != null ->
                        "%.2f, %.2f".format(Locale.US, liveContext.latitude, liveContext.longitude)
                    else -> _liveLocationLabel.value ?: "Enabled"
                }
            }

            val rawBuffer = StringBuilder()
            var collectedSources = emptyList<ChatSourceLink>()
            var displayedLength = 0
            var streamCompleted = false

            // Crisp word-by-word reveal coroutine running alongside network streaming.
            val revealJob = launch {
                while (!streamCompleted || displayedLength < rawBuffer.length) {
                    val currentTotal = rawBuffer.length
                    if (displayedLength < currentTotal) {
                        val nextBoundary = findNextWordBoundary(rawBuffer, displayedLength, currentTotal)
                        displayedLength = nextBoundary
                        _streamingStatus.value = StreamingStatus.Streaming(
                            sessionId = sessionId,
                            text = rawBuffer.substring(0, displayedLength),
                            sources = collectedSources
                        )
                        delay(8L)
                    } else {
                        delay(10L)
                    }
                }
            }

            try {
                val sessionProjectId = repository.getSessionById(sessionId)?.projectId ?: _activeProjectId.value
                val project = sessionProjectId?.let { repository.getProjectById(it) }
                geminiService.streamReply(
                    priorMessages = priorMessages,
                    userPrompt = userPrompt,
                    attachments = attachments,
                    liveContext = liveContext,
                    projectName = project?.name,
                    projectInstructions = project?.instructions
                ).collect { chunk ->
                    when (chunk) {
                        is StreamChunk.TextDelta -> rawBuffer.append(chunk.text)
                        is StreamChunk.GroundingSources -> collectedSources = chunk.sources
                    }
                }
                streamCompleted = true
                revealJob.join()

                val finalText = rawBuffer.toString().trim()
                _streamingStatus.value = StreamingStatus.Idle
                activeStreamJob = null

                if (finalText.isNotEmpty()) {
                    val savedMessage = repository.saveMessage(
                        sessionId = sessionId,
                        role = "model",
                        text = finalText,
                        sources = collectedSources,
                        isError = false
                    )
                    if (autoReadReplies.value) {
                        voiceController.speakMessage(savedMessage.id, savedMessage.text)
                    }
                } else {
                    repository.saveMessage(
                        sessionId = sessionId,
                        role = "model",
                        text = "I didn't receive a response. Please try again.",
                        isError = true
                    )
                }
            } catch (e: TimeoutCancellationException) {
                revealJob.cancel()
                _streamingStatus.value = StreamingStatus.Idle
                activeStreamJob = null
                Log.e(TAG, "Gemini streaming timed out", e)
                val msg = if (rawBuffer.isNotBlank()) {
                    rawBuffer.toString().trim()
                } else {
                    "Request timed out. Please check your connection and try again."
                }
                repository.saveMessage(
                    sessionId = sessionId,
                    role = "model",
                    text = msg,
                    isError = rawBuffer.isBlank()
                )
            } catch (e: CancellationException) {
                revealJob.cancel()
                throw e
            } catch (e: Exception) {
                revealJob.cancel()
                _streamingStatus.value = StreamingStatus.Idle
                activeStreamJob = null
                Log.e(TAG, "Gemini streaming failed", e)
                repository.saveMessage(
                    sessionId = sessionId,
                    role = "model",
                    text = e.localizedMessage ?: "Unable to generate a response right now.",
                    isError = true
                )
            }
        }
    }

    private fun findNextWordBoundary(buffer: StringBuilder, start: Int, total: Int): Int {
        if (total - start <= 12) return total
        var idx = start
        while (idx < total && buffer[idx].isWhitespace()) {
            idx++
        }
        val limit = (idx + 24).coerceAtMost(total)
        while (idx < limit && !buffer[idx].isWhitespace()) {
            idx++
        }
        return idx.coerceAtLeast(start + 1).coerceAtMost(total)
    }

    private fun generateSessionTitle(prompt: String, attachments: List<ChatAttachment>): String {
        val cleaned = prompt
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isNotEmpty()) {
            val words = cleaned.split(" ")
            val candidate = if (words.size <= 6) cleaned else words.take(6).joinToString(" ")
            return if (candidate.length > 44) candidate.take(41).trimEnd() + "..." else candidate
        }
        return when {
            attachments.any { it.isAudio } -> "Voice message"
            attachments.any { it.isVideo } -> "Video analysis"
            attachments.isNotEmpty() -> "Image analysis"
            else -> "New chat"
        }
    }

    companion object {
        fun groupSessionsChronologically(sessions: List<ChatSessionEntity>): List<GroupedSessions> {
            if (sessions.isEmpty()) return emptyList()
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfToday = cal.timeInMillis
            val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L
            val startOf7Days = startOfToday - 7L * 24L * 60L * 60L * 1000L

            val buckets = linkedMapOf(
                HistoryGroup.PINNED to mutableListOf<ChatSessionEntity>(),
                HistoryGroup.TODAY to mutableListOf(),
                HistoryGroup.YESTERDAY to mutableListOf(),
                HistoryGroup.PREVIOUS_7_DAYS to mutableListOf(),
                HistoryGroup.OLDER to mutableListOf()
            )

            for (session in sessions) {
                val bucket = when {
                    session.isPinned -> HistoryGroup.PINNED
                    session.updatedAt >= startOfToday -> HistoryGroup.TODAY
                    session.updatedAt >= startOfYesterday -> HistoryGroup.YESTERDAY
                    session.updatedAt >= startOf7Days -> HistoryGroup.PREVIOUS_7_DAYS
                    else -> HistoryGroup.OLDER
                }
                buckets[bucket]?.add(session)
            }

            return buckets.entries
                .filter { it.value.isNotEmpty() }
                .map { GroupedSessions(it.key, it.value) }
        }
    }
}

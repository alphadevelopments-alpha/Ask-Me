package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.auth.GoogleAuthHelper
import com.example.data.MediaAttachmentHelper
import com.example.data.local.ChatAttachment
import com.example.data.local.ChatProjectEntity
import com.example.data.local.ChatSessionEntity
import com.example.ui.components.AiMessageBubble
import com.example.ui.components.ChatInputBar
import com.example.ui.components.DrawerContent
import com.example.ui.components.EmptyChatVisuals
import com.example.ui.components.MoveToProjectDialog
import com.example.ui.components.ProjectEditorDialog
import com.example.ui.components.ProjectWorkspaceView
import com.example.ui.components.SettingsDialog
import com.example.ui.components.StreamingAiBubble
import com.example.ui.components.ThinkingIndicatorBubble
import com.example.ui.components.UserMessageBubble
import com.example.ui.components.projectAccentColor
import com.example.ui.theme.LocalAskMeColors
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.StreamingStatus
import kotlinx.coroutines.launch
import java.io.File

private val LOCATION_QUERY_KEYWORDS = listOf(
    "my location", "where am i", "current location", "near me", "nearby",
    "weather", "my city", "local time", "around me"
)

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val askMeColors = LocalAskMeColors.current
    val scope = rememberCoroutineScope()

    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val autoReadReplies by viewModel.autoReadReplies.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val activeProjectSessions by viewModel.activeProjectSessions.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val pendingAttachments by viewModel.pendingAttachments.collectAsStateWithLifecycle()
    val isAttachingMedia by viewModel.isAttachingMedia.collectAsStateWithLifecycle()
    val editingMessage by viewModel.editingMessage.collectAsStateWithLifecycle()
    val streamingStatus by viewModel.streamingStatus.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val hasLocationPermission by viewModel.hasLocationPermission.collectAsStateWithLifecycle()
    val liveLocationLabel by viewModel.liveLocationLabel.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val currentAccount by viewModel.currentAccount.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val credentialManager by remember(context) { lazy { CredentialManager.create(context) } }

    var showSettings by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var projectToEdit by remember { mutableStateOf<ChatProjectEntity?>(null) }
    var sessionToMoveToProject by remember { mutableStateOf<ChatSessionEntity?>(null) }
    var isAuthBusy by remember { mutableStateOf(false) }
    var authErrorMessage by remember { mutableStateOf<String?>(null) }
    var previewAttachment by remember { mutableStateOf<ChatAttachment?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLocationStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshLocationStatus()
        scope.launch {
            if (granted) {
                snackbarHostState.showSnackbar("Live location enabled for Ask Me.")
            } else {
                snackbarHostState.showSnackbar("Location permission declined. Live clock & timezone remain active.")
            }
        }
    }

    val requestLocationPermission: () -> Unit = {
        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    // Zero-permission Photo Picker for images
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachMediaFromUri(uri, isVideoHint = false)
        }
    }

    // Zero-permission Photo Picker for videos
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachMediaFromUri(uri, isVideoHint = true)
        }
    }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && capturedUri != null) {
            viewModel.attachMediaFromUri(capturedUri, isVideoHint = false)
        } else {
            capturedFile?.delete()
        }
    }

    val launchCamera = remember {
        {
            val (uri, file) = MediaAttachmentHelper.createCameraOutputUri(context)
            pendingCameraUri = uri
            pendingCameraFile = file
            cameraCaptureLauncher.launch(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(
                    "Camera permission is required to take a photo. You can still attach photos from Gallery."
                )
            }
        }
    }

    val onOpenCamera: () -> Unit = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            launchCamera()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(errorBanner) {
        val msg = errorBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearErrorBanner()
        }
    }

    val streamingTextLength = (streamingStatus as? StreamingStatus.Streaming)?.text?.length ?: 0
    LaunchedEffect(messages.size, streamingStatus is StreamingStatus.Thinking, streamingTextLength) {
        val totalItems = messages.size + if (streamingStatus !is StreamingStatus.Idle) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    BackHandler(
        enabled = drawerState.isOpen ||
            showSettings ||
            showNewProjectDialog ||
            projectToEdit != null ||
            sessionToMoveToProject != null ||
            previewAttachment != null ||
            editingMessage != null
    ) {
        when {
            previewAttachment != null -> previewAttachment = null
            showNewProjectDialog -> showNewProjectDialog = false
            projectToEdit != null -> projectToEdit = null
            sessionToMoveToProject != null -> sessionToMoveToProject = null
            showSettings -> showSettings = false
            drawerState.isOpen -> scope.launch { drawerState.close() }
            editingMessage != null -> viewModel.cancelEditingMessage()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showSettings &&
            !showNewProjectDialog &&
            projectToEdit == null &&
            sessionToMoveToProject == null &&
            previewAttachment == null,
        drawerContent = {
            DrawerContent(
                currentAccount = currentAccount,
                projects = projects,
                activeProjectId = activeProject?.id,
                sessions = sessions,
                currentSessionId = currentSessionId,
                searchQuery = searchQuery,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onNewChatClick = {
                    viewModel.startNewChat(inActiveProject = false)
                    scope.launch { drawerState.close() }
                },
                onNewProjectClick = {
                    scope.launch { drawerState.close() }
                    showNewProjectDialog = true
                },
                onProjectClick = { projectId ->
                    viewModel.openProject(projectId)
                    scope.launch { drawerState.close() }
                },
                onNewChatInProject = { projectId ->
                    viewModel.openProject(projectId)
                    scope.launch { drawerState.close() }
                },
                onEditProject = { project ->
                    scope.launch { drawerState.close() }
                    projectToEdit = project
                },
                onDeleteProject = viewModel::deleteProject,
                onSessionClick = { sessionId ->
                    viewModel.selectSession(sessionId)
                    scope.launch { drawerState.close() }
                },
                onTogglePinSession = viewModel::togglePinSession,
                onRenameSession = viewModel::renameSession,
                onMoveSessionToProject = { session ->
                    sessionToMoveToProject = session
                },
                onShareSession = { session ->
                    scope.launch { drawerState.close() }
                    viewModel.prepareShareTranscript(session) { title, transcript ->
                        if (transcript == null) {
                            scope.launch {
                                snackbarHostState.showSnackbar("This chat has no messages to share yet.")
                            }
                        } else {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, transcript)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share chat"))
                            }.onFailure {
                                scope.launch {
                                    snackbarHostState.showSnackbar("No app available to share this chat.")
                                }
                            }
                        }
                    }
                },
                onDeleteSession = viewModel::deleteSession,
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    showSettings = true
                }
            )
        },
        modifier = modifier
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f))
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { drawerState.open() }
                            },
                            modifier = Modifier.testTag("menu_drawer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Menu,
                                contentDescription = "Open navigation menu",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        val currentProj = activeProject
                        if (currentProj != null) {
                            val projColor = projectAccentColor(currentProj.colorIndex, askMeColors.isDark)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    onClick = { projectToEdit = currentProj },
                                    shape = RoundedCornerShape(20.dp),
                                    color = projColor.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, projColor.copy(alpha = 0.35f)),
                                    modifier = Modifier.testTag("active_project_pill")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = projColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = currentProj.name,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(24.dp)
                                                .clickable { viewModel.exitProject() }
                                                .testTag("exit_project_button"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Exit project",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!hasLocationPermission) {
                                        requestLocationPermission()
                                    } else {
                                        viewModel.refreshLocationStatus()
                                        scope.launch {
                                            val label = liveLocationLabel ?: "Approximate location active"
                                            snackbarHostState.showSnackbar("Live location active: $label")
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("top_location_button")
                            ) {
                                Icon(
                                    imageVector = if (hasLocationPermission) {
                                        Icons.Rounded.LocationOn
                                    } else {
                                        Icons.Rounded.LocationOff
                                    },
                                    contentDescription = if (hasLocationPermission) {
                                        "Live location enabled"
                                    } else {
                                        "Enable live location"
                                    },
                                    tint = if (hasLocationPermission) {
                                        askMeColors.accent
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.startNewChat(inActiveProject = activeProject != null)
                                },
                                modifier = Modifier.testTag("top_new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddComment,
                                    contentDescription = "Start new chat",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = askMeColors.subtleBorder.copy(alpha = 0.6f))
                }
            },
            bottomBar = {
                ChatInputBar(
                    inputText = inputText,
                    onInputChange = viewModel::updateInputText,
                    pendingAttachments = pendingAttachments,
                    isAttachingMedia = isAttachingMedia,
                    isStreaming = streamingStatus !is StreamingStatus.Idle,
                    editingMessage = editingMessage,
                    onCancelEdit = viewModel::cancelEditingMessage,
                    onSendClick = {
                        val lower = inputText.lowercase()
                        val asksLocation = LOCATION_QUERY_KEYWORDS.any { it in lower }
                        viewModel.sendMessage()
                        if (asksLocation && !hasLocationPermission) {
                            scope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Enable location access for location-aware answers.",
                                    actionLabel = "Enable"
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    requestLocationPermission()
                                }
                            }
                        }
                    },
                    onStopClick = viewModel::stopGenerating,
                    onRemoveAttachment = viewModel::removePendingAttachment,
                    onPickPhotos = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onOpenCamera = onOpenCamera,
                    onPickVideos = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            }
        ) { innerPadding ->
            val currentProj = activeProject
            val showEmptyVisuals = currentProj == null &&
                currentSessionId == null &&
                messages.isEmpty() &&
                streamingStatus is StreamingStatus.Idle
            val showProjectWorkspace = currentProj != null &&
                currentSessionId == null &&
                messages.isEmpty() &&
                streamingStatus is StreamingStatus.Idle

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedVisibility(
                    visible = showEmptyVisuals,
                    enter = fadeIn(tween(340)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    EmptyChatVisuals(modifier = Modifier.fillMaxSize())
                }

                if (showProjectWorkspace && currentProj != null) {
                    ProjectWorkspaceView(
                        project = currentProj,
                        projectSessions = activeProjectSessions,
                        onEditProject = { projectToEdit = currentProj },
                        onSelectSession = viewModel::selectSession,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (!showProjectWorkspace) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                    items(
                        items = messages,
                        key = { it.id }
                    ) { message ->
                        Box(
                            modifier = Modifier.animateItem(
                                fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                placementSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                        ) {
                            if (message.role == "user") {
                                UserMessageBubble(
                                    message = message,
                                    isEditDisabled = streamingStatus !is StreamingStatus.Idle,
                                    onCopyMessage = {
                                        scope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar("Copied to clipboard")
                                        }
                                    },
                                    onEditMessage = { viewModel.startEditingMessage(message) },
                                    onAttachmentClick = { previewAttachment = it }
                                )
                            } else {
                                AiMessageBubble(
                                    message = message,
                                    isStreamingDisabled = streamingStatus !is StreamingStatus.Idle,
                                    isSpeaking = voiceState.speakingMessageId == message.id,
                                    onToggleSpeak = {
                                        viewModel.toggleSpeakMessage(message.id, message.text)
                                    },
                                    onRegenerate = { viewModel.regenerateResponse(message) },
                                    onFeedback = { fb -> viewModel.toggleFeedback(message.id, fb) }
                                )
                            }
                        }
                    }

                    when (val status = streamingStatus) {
                        is StreamingStatus.Thinking -> {
                            item(key = "thinking_indicator") {
                                AnimatedVisibility(
                                    visible = true,
                                    enter = fadeIn() + slideInVertically { it / 4 },
                                    exit = fadeOut()
                                ) {
                                    ThinkingIndicatorBubble()
                                }
                            }
                        }
                        is StreamingStatus.Streaming -> {
                            if (status.sessionId == currentSessionId) {
                                item(key = "streaming_bubble") {
                                    StreamingAiBubble(
                                        text = status.text,
                                        sources = status.sources
                                    )
                                }
                            }
                        }
                        is StreamingStatus.Idle -> Unit
                    }

                        item(key = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            currentAccount = currentAccount,
            isAuthBusy = isAuthBusy,
            authError = authErrorMessage,
            currentThemeMode = themeMode,
            hasLocationPermission = hasLocationPermission,
            liveLocationLabel = liveLocationLabel,
            autoReadReplies = autoReadReplies,
            onSignInClick = {
                isAuthBusy = true
                authErrorMessage = null
                GoogleAuthHelper.signInWithGoogle(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        isAuthBusy = false
                        authErrorMessage = null
                        viewModel.markFirstLaunchAuthCompleted()
                    },
                    onAuthError = { msg ->
                        isAuthBusy = false
                        authErrorMessage = msg
                    },
                    onAuthCancelled = {
                        isAuthBusy = false
                    }
                )
            },
            onSignOutClick = {
                isAuthBusy = true
                authErrorMessage = null
                GoogleAuthHelper.signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onSignOutComplete = {
                        isAuthBusy = false
                        showSettings = false
                        viewModel.onSignedOut()
                    }
                )
            },
            onSelectThemeMode = viewModel::setThemeMode,
            onRequestLocationPermission = requestLocationPermission,
            onToggleAutoReadReplies = viewModel::setAutoReadReplies,
            onClearAllHistory = viewModel::clearAllHistory,
            onDismiss = {
                authErrorMessage = null
                showSettings = false
            }
        )
    }

    if (showNewProjectDialog) {
        ProjectEditorDialog(
            existingProject = null,
            onSave = { name, instructions, colorIndex ->
                viewModel.createProject(name, instructions, colorIndex)
                showNewProjectDialog = false
            },
            onDismiss = { showNewProjectDialog = false }
        )
    }

    val editingProject = projectToEdit
    if (editingProject != null) {
        ProjectEditorDialog(
            existingProject = editingProject,
            onSave = { name, instructions, colorIndex ->
                viewModel.updateProject(editingProject.id, name, instructions, colorIndex)
                projectToEdit = null
            },
            onDismiss = { projectToEdit = null }
        )
    }

    val movingSession = sessionToMoveToProject
    if (movingSession != null) {
        MoveToProjectDialog(
            session = movingSession,
            projects = projects,
            onSelectProject = { targetProjectId ->
                viewModel.moveSessionToProject(movingSession.id, targetProjectId)
                sessionToMoveToProject = null
            },
            onCreateProjectClick = {
                sessionToMoveToProject = null
                showNewProjectDialog = true
            },
            onDismiss = { sessionToMoveToProject = null }
        )
    }

    val activePreview = previewAttachment
    if (activePreview != null) {
        AttachmentPreviewDialog(
            attachment = activePreview,
            onDismiss = { previewAttachment = null }
        )
    }
}

@Composable
private fun AttachmentPreviewDialog(
    attachment: ChatAttachment,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .padding(20.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close preview",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            if (attachment.isAudio) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF1E293B),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Voice attachment",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Voice message attached",
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
                        )
                        if (attachment.durationMs != null) {
                            Text(
                                text = "Duration: ${MediaAttachmentHelper.formatDuration(attachment.durationMs)}",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.75f))
                            )
                        }
                    }
                }
            } else if (!attachment.isVideo) {
                AsyncImage(
                    model = File(attachment.localPath),
                    contentDescription = "Full photo preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF1E293B),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Video attachment",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Video attached for AI analysis",
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
                        )
                        if (attachment.durationMs != null) {
                            Text(
                                text = "Duration: ${MediaAttachmentHelper.formatDuration(attachment.durationMs)}",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.75f))
                            )
                        }
                    }
                }
            }
        }
    }
}

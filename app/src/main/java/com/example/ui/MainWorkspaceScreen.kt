package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.AbhiFlowLogoMark
import com.example.ui.components.AbhiFlowWordmark
import com.example.ui.components.AssistantMessageCard
import com.example.ui.components.ClearHistoryConfirmationDialog
import com.example.ui.components.HistorySheetContent
import com.example.ui.components.ModeAndLanguageBar
import com.example.ui.components.PanelContentView
import com.example.ui.components.PromptComposer
import com.example.ui.components.QuickStartDeckView
import com.example.ui.components.StreamingResponseCard
import com.example.ui.components.UserMessageBubble
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftCyan
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainWorkspaceScreen(
    viewModel: WorkspaceViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val isDark = state.darkThemeOverride ?: systemDark

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Auto-scroll smoothly when new messages arrive, keyboard opens, or live text streams
    LaunchedEffect(messages.size, state.isGenerating, imeVisible) {
        if (messages.isNotEmpty() || state.isGenerating) {
            val target = messages.size + (if (state.isGenerating) 1 else 0) - 1
            if (target >= 0) {
                listState.animateScrollToItem(target)
            }
        }
    }

    LaunchedEffect(state.streamingText.length / 80) {
        if (state.isGenerating && state.streamingText.isNotEmpty()) {
            val target = messages.size
            if (target >= 0) {
                listState.scrollToItem(target)
            }
        }
    }

    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachFiles(uris)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.attachFiles(uris)
    }

    // Zero Scaffold contentWindowInsets so topBar and bottom composer each manage
    // exact system bar / cutout / keyboard insets without double-padding or swallowing IME.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            )
        },
        topBar = {
            WorkspaceTopBar(
                isDark = isDark,
                historyCount = sessions.size,
                onNewChat = { viewModel.startNewWorkspace() },
                onOpenHistory = { viewModel.setShowHistorySheet(true) },
                onToggleTheme = { viewModel.toggleTheme(isDark) }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.background,
                            if (isDark) Color(0xFF0A1224) else Color(0xFFF1F5FA)
                        )
                    )
                )
        ) {
            val isExpanded = maxWidth >= 840.dp
            val useGrid = maxWidth >= 600.dp
            val showDockedPanel = isExpanded && state.panelContent != null

            Row(modifier = Modifier.fillMaxSize()) {
                // Primary Workspace Column — bottom inset smoothly tracks max(navBar, keyboard IME)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 780.dp)
                    ) {
                        if (messages.isEmpty() && !state.isGenerating) {
                            EmptyWorkspaceHero(
                                useGrid = useGrid,
                                compact = imeVisible,
                                onQuickCardClick = { card ->
                                    if (card.isFileAction) {
                                        viewModel.setShowFilePickerSheet(true)
                                    } else {
                                        viewModel.applyQuickPrompt(
                                            card.promptFor(state.language),
                                            card.targetMode
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(messages, key = { _, msg -> msg.id }) { idx, msg ->
                                    if (msg.role == "user") {
                                        UserMessageBubble(message = msg)
                                    } else {
                                        val isLastError = msg.isError &&
                                            idx == messages.lastIndex &&
                                            state.lastPromptForRetry != null
                                        AssistantMessageCard(
                                            message = msg,
                                            canRetry = isLastError,
                                            onRetry = { viewModel.retryLastMessage() },
                                            onOpenArtifact = { viewModel.openArtifact(it) },
                                            onReplyPrompt = { question ->
                                                viewModel.onPromptChanged(question)
                                            },
                                            onNotify = { text ->
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(text)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (state.isGenerating) {
                                    item(key = "streaming_response_card") {
                                        StreamingResponseCard(liveText = state.streamingText)
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Docked Controls + Prompt Composer (always rides cleanly above keyboard!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 780.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ModeAndLanguageBar(
                            mode = state.mode,
                            language = state.language,
                            onModeSelected = { viewModel.setMode(it) },
                            onLanguageSelected = { viewModel.setLanguage(it) }
                        )
                        PromptComposer(
                            promptText = state.promptText,
                            language = state.language,
                            attachedFiles = state.attachedFiles,
                            piiFindings = state.piiFindings,
                            isGenerating = state.isGenerating,
                            isParsingFiles = state.isParsingFiles,
                            onPromptChange = { viewModel.onPromptChanged(it) },
                            onAttachClick = { viewModel.setShowFilePickerSheet(true) },
                            onFileClick = { viewModel.openFilePreview(it) },
                            onRemoveFile = { viewModel.removeAttachedFile(it) },
                            onRedactPii = { viewModel.redactPiiInPrompt() },
                            onDismissPii = { viewModel.dismissPiiWarning() },
                            onSend = { viewModel.sendMessage() },
                            onCancel = { viewModel.cancelGeneration() },
                            onInputFocused = {
                                if (messages.isNotEmpty()) {
                                    coroutineScope.launch {
                                        listState.animateScrollToItem(messages.lastIndex)
                                    }
                                }
                            }
                        )
                    }
                }

                // Side-by-Side Docked Artifact Drawer on Tablets / Expanded Screens
                if (showDockedPanel) {
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .width(380.dp)
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        state.panelContent?.let { content ->
                            PanelContentView(
                                panelContent = content,
                                onClose = { viewModel.closePanel() },
                                onAnalyzeFile = { viewModel.analyzeFileNow(it) },
                                onRemoveFile = { viewModel.removeAttachedFile(it) },
                                onNotify = { text ->
                                    coroutineScope.launch { snackbarHostState.showSnackbar(text) }
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Sheet for Artifacts & File Preview on Phones
            if (!isExpanded && state.panelContent != null) {
                ModalBottomSheet(
                    onDismissRequest = { viewModel.closePanel() },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    state.panelContent?.let { content ->
                        PanelContentView(
                            panelContent = content,
                            onClose = { viewModel.closePanel() },
                            onAnalyzeFile = { viewModel.analyzeFileNow(it) },
                            onRemoveFile = { viewModel.removeAttachedFile(it) },
                            onNotify = { text ->
                                coroutineScope.launch { snackbarHostState.showSnackbar(text) }
                            }
                        )
                    }
                }
            }
        }
    }

    if (state.showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setShowHistorySheet(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            HistorySheetContent(
                sessions = sessions,
                activeSessionId = state.activeSessionId,
                onNewWorkspace = { viewModel.startNewWorkspace() },
                onSelectSession = { viewModel.selectSession(it) },
                onDeleteSession = { viewModel.deleteSession(it) },
                onRequestClearAll = { viewModel.setShowClearHistoryDialog(true) }
            )
        }
    }

    if (state.showFilePickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setShowFilePickerSheet(false) },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            FilePickerSheetContent(
                onPickDocuments = {
                    viewModel.setShowFilePickerSheet(false)
                    docPickerLauncher.launch(
                        arrayOf(
                            "application/pdf",
                            "text/csv",
                            "text/tab-separated-values",
                            "text/plain",
                            "text/markdown",
                            "application/json",
                            "application/vnd.ms-excel",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        )
                    )
                },
                onPickImages = {
                    viewModel.setShowFilePickerSheet(false)
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        }
    }

    if (state.showClearHistoryDialog) {
        ClearHistoryConfirmationDialog(
            onConfirm = { viewModel.clearAllHistory() },
            onDismiss = { viewModel.setShowClearHistoryDialog(false) }
        )
    }
}

@Composable
private fun WorkspaceTopBar(
    isDark: Boolean,
    historyCount: Int,
    onNewChat: () -> Unit,
    onOpenHistory: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AbhiFlowWordmark(logoSize = 28.dp, fontSizeSp = 19)
                Spacer(modifier = Modifier.weight(1f))

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier.testTag("top_new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddComment,
                        contentDescription = stringResource(R.string.action_new_chat),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("top_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = "Local history ($historyCount)",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("top_theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = stringResource(R.string.action_toggle_theme),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun EmptyWorkspaceHero(
    useGrid: Boolean,
    compact: Boolean,
    onQuickCardClick: (com.example.model.QuickActionCard) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = if (compact) 8.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (compact) Arrangement.Top else Arrangement.Center
    ) {
        if (!compact) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                RoyalBlue.copy(alpha = 0.16f),
                                SoftCyan.copy(alpha = 0.08f),
                                Color.Transparent
                            )
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                AbhiFlowLogoMark(size = 42.dp)
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Text(
            text = "How can AbhiFlow help today?",
            style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.brand_tagline),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!compact) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(50.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "No sign-in • PII guard • Local history",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 14.dp else 22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick-start deck",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        QuickStartDeckView(
            useGrid = useGrid,
            onCardClick = onQuickCardClick
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun FilePickerSheetContent(
    onPickDocuments: () -> Unit,
    onPickImages: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.picker_title),
            style = MaterialTheme.typography.headlineSmall
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_documents_option")
                .clickable { onPickDocuments() }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.picker_documents_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.picker_documents_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_images_option")
                .clickable { onPickImages() }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(SoftCyan.copy(alpha = 0.18f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.picker_images_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.picker_images_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.picker_privacy_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
    }
}

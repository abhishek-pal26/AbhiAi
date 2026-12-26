package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AbhiFlowAiEngine
import com.example.data.files.AttachedFile
import com.example.data.files.FileParser
import com.example.data.local.AppDatabase
import com.example.data.local.ChatSessionEntity
import com.example.data.local.SessionRepository
import com.example.model.AppLanguage
import com.example.model.ArtifactItem
import com.example.model.ChatMessageItem
import com.example.model.WorkMode
import com.example.security.PiiFinding
import com.example.security.PiiGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "WorkspaceViewModel"
private const val MAX_PROMPT_CHARS = 8_000
private const val PREFS_NAME = "abhiflow_prefs"
private const val KEY_DARK_THEME = "dark_theme_override"

sealed interface PanelContent {
    data class Artifact(val item: ArtifactItem) : PanelContent
    data class FilePreview(val file: AttachedFile) : PanelContent
}

data class WorkspaceUiState(
    val mode: WorkMode = WorkMode.OFFICE_OPS,
    val language: AppLanguage = AppLanguage.HINGLISH,
    val promptText: String = "",
    val attachedFiles: List<AttachedFile> = emptyList(),
    val sessionFileContext: List<String> = emptyList(),
    val activeSessionId: Long? = null,
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val isParsingFiles: Boolean = false,
    val piiFindings: List<PiiFinding> = emptyList(),
    val piiDismissedForText: String = "",
    val darkThemeOverride: Boolean? = null,
    val panelContent: PanelContent? = null,
    val showHistorySheet: Boolean = false,
    val showFilePickerSheet: Boolean = false,
    val showClearHistoryDialog: Boolean = false,
    val lastError: String? = null,
    val lastPromptForRetry: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val repository = SessionRepository(
        AppDatabase.getInstance(application).sessionDao()
    )
    private val aiEngine = AbhiFlowAiEngine()

    private val initialDarkOverride: Boolean? = if (prefs.contains(KEY_DARK_THEME)) {
        prefs.getBoolean(KEY_DARK_THEME, false)
    } else {
        null
    }

    private val _uiState = MutableStateFlow(WorkspaceUiState(darkThemeOverride = initialDarkOverride))
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    val sessions: StateFlow<List<ChatSessionEntity>> = repository.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val activeSessionIdFlow = MutableStateFlow<Long?>(null)

    val messages: StateFlow<List<ChatMessageItem>> = activeSessionIdFlow
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var generationJob: Job? = null
    private var lastFailedAttachments: List<AttachedFile> = emptyList()
    private var lastFailedErrorMessageId: Long? = null

    fun setMode(mode: WorkMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun setLanguage(language: AppLanguage) {
        _uiState.update { it.copy(language = language) }
    }

    fun toggleTheme(currentlyDark: Boolean) {
        val next = !currentlyDark
        prefs.edit { putBoolean(KEY_DARK_THEME, next) }
        _uiState.update { it.copy(darkThemeOverride = next) }
    }

    fun onPromptChanged(newText: String) {
        val capped = if (newText.length > MAX_PROMPT_CHARS) newText.take(MAX_PROMPT_CHARS) else newText
        val findings = PiiGuard.scan(capped)
        _uiState.update { state ->
            val dismissed = if (state.piiDismissedForText == capped) state.piiDismissedForText else ""
            state.copy(
                promptText = capped,
                piiFindings = if (dismissed.isNotEmpty()) emptyList() else findings,
                piiDismissedForText = dismissed,
                lastError = null
            )
        }
    }

    fun applyQuickPrompt(prompt: String, targetMode: WorkMode) {
        _uiState.update {
            it.copy(
                mode = targetMode,
                promptText = prompt,
                piiFindings = PiiGuard.scan(prompt),
                piiDismissedForText = ""
            )
        }
    }

    fun redactPiiInPrompt() {
        val current = _uiState.value.promptText
        val redacted = PiiGuard.redact(current)
        _uiState.update {
            it.copy(
                promptText = redacted,
                piiFindings = emptyList(),
                piiDismissedForText = redacted
            )
        }
        _events.tryEmit("Sensitive patterns redacted before sending.")
    }

    fun dismissPiiWarning() {
        _uiState.update {
            it.copy(
                piiFindings = emptyList(),
                piiDismissedForText = it.promptText
            )
        }
    }

    fun setShowHistorySheet(visible: Boolean) {
        _uiState.update { it.copy(showHistorySheet = visible) }
    }

    fun setShowFilePickerSheet(visible: Boolean) {
        _uiState.update { it.copy(showFilePickerSheet = visible) }
    }

    fun setShowClearHistoryDialog(visible: Boolean) {
        _uiState.update { it.copy(showClearHistoryDialog = visible) }
    }

    fun openArtifact(item: ArtifactItem) {
        _uiState.update { it.copy(panelContent = PanelContent.Artifact(item)) }
    }

    fun openFilePreview(file: AttachedFile) {
        _uiState.update { it.copy(panelContent = PanelContent.FilePreview(file)) }
    }

    fun closePanel() {
        _uiState.update { it.copy(panelContent = null) }
    }

    fun attachFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val existingCount = _uiState.value.attachedFiles.size
        val remaining = FileParser.MAX_FILES - existingCount
        if (remaining <= 0) {
            _events.tryEmit("Maximum ${FileParser.MAX_FILES} files per prompt.")
            return
        }

        val toProcess = uris.take(remaining)
        viewModelScope.launch {
            _uiState.update { it.copy(isParsingFiles = true, showFilePickerSheet = false) }
            val parsedList = mutableListOf<AttachedFile>()
            for (uri in toProcess) {
                val res = FileParser.parseUri(getApplication(), uri)
                res.onSuccess { parsedList.add(it) }
                    .onFailure { err ->
                        _events.tryEmit(err.message ?: "Could not read file.")
                    }
            }
            _uiState.update { state ->
                val merged = state.attachedFiles + parsedList
                val contextSummaries = (state.sessionFileContext + parsedList.map { it.structureSummary() })
                    .distinct()
                    .takeLast(12)
                state.copy(
                    isParsingFiles = false,
                    attachedFiles = merged,
                    sessionFileContext = contextSummaries
                )
            }
            if (parsedList.isNotEmpty()) {
                val count = parsedList.size
                _events.tryEmit(
                    "$count file${if (count > 1) "s" else ""} ready locally. Tap to preview."
                )
            }
        }
    }

    fun removeAttachedFile(fileId: String) {
        _uiState.update { state ->
            val panel = state.panelContent
            val updatedPanel = if (panel is PanelContent.FilePreview && panel.file.id == fileId) {
                null
            } else {
                panel
            }
            state.copy(
                attachedFiles = state.attachedFiles.filterNot { it.id == fileId },
                panelContent = updatedPanel
            )
        }
    }

    fun analyzeFileNow(file: AttachedFile) {
        val prompt = when (_uiState.value.language) {
            AppLanguage.HINGLISH -> "Is file (${file.displayName}) ko analyze karo: key insights, totals/anomalies, aur helpful Excel formulas ya next steps batao."
            AppLanguage.HINDI -> "इस फ़ाइल (${file.displayName}) का विश्लेषण करें: मुख्य जानकारी, टोटल या त्रुटियां, और उपयोगी फ़ॉर्मूला या अगले कदम बताएं।"
            AppLanguage.ENGLISH -> "Analyze ${file.displayName}: summarize key data, highlight totals or anomalies, and suggest helpful formulas or next steps."
        }
        _uiState.update {
            it.copy(
                promptText = prompt,
                panelContent = null
            )
        }
        sendMessage()
    }

    fun startNewWorkspace() {
        cancelGeneration()
        lastFailedAttachments = emptyList()
        lastFailedErrorMessageId = null
        activeSessionIdFlow.value = null
        _uiState.update {
            it.copy(
                activeSessionId = null,
                promptText = "",
                attachedFiles = emptyList(),
                sessionFileContext = emptyList(),
                piiFindings = emptyList(),
                piiDismissedForText = "",
                panelContent = null,
                showHistorySheet = false,
                lastError = null,
                lastPromptForRetry = null,
                streamingText = ""
            )
        }
    }

    fun selectSession(session: ChatSessionEntity) {
        cancelGeneration()
        lastFailedAttachments = emptyList()
        lastFailedErrorMessageId = null
        activeSessionIdFlow.value = session.id
        val mode = runCatching { WorkMode.valueOf(session.mode) }.getOrDefault(WorkMode.OFFICE_OPS)
        val lang = runCatching { AppLanguage.valueOf(session.language) }.getOrDefault(AppLanguage.HINGLISH)
        _uiState.update {
            it.copy(
                activeSessionId = session.id,
                mode = mode,
                language = lang,
                showHistorySheet = false,
                panelContent = null,
                attachedFiles = emptyList(),
                sessionFileContext = emptyList(),
                lastError = null,
                lastPromptForRetry = null,
                streamingText = ""
            )
        }
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            if (_uiState.value.activeSessionId == sessionId) {
                startNewWorkspace()
            }
            _events.tryEmit("Session deleted from device.")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAll()
            startNewWorkspace()
            _uiState.update { it.copy(showClearHistoryDialog = false) }
            _events.tryEmit("All local history cleared.")
        }
    }

    fun cancelGeneration() {
        generationJob?.cancel()
        generationJob = null
        _uiState.update { it.copy(isGenerating = false, streamingText = "") }
    }

    fun retryLastMessage() {
        val last = _uiState.value.lastPromptForRetry ?: return
        val errorMsgId = lastFailedErrorMessageId
        val retryFiles = lastFailedAttachments
        sendMessage(
            overridePrompt = last,
            overrideFiles = retryFiles,
            isRetry = true,
            replacingErrorMessageId = errorMsgId
        )
    }

    fun sendMessage(
        overridePrompt: String? = null,
        overrideFiles: List<AttachedFile>? = null,
        isRetry: Boolean = false,
        replacingErrorMessageId: Long? = null
    ) {
        val currentState = _uiState.value
        val prompt = (overridePrompt ?: currentState.promptText).trim()
        val files = overrideFiles ?: currentState.attachedFiles
        if (currentState.isGenerating || (prompt.isEmpty() && files.isEmpty())) return

        val effectivePrompt = prompt.ifEmpty {
            "Analyze the attached file(s) and give structured office-ready takeaways."
        }
        val mode = currentState.mode
        val language = currentState.language
        val fileNames = files.map { it.displayName }
        val sessionFileCtx = currentState.sessionFileContext

        _uiState.update {
            it.copy(
                promptText = if (isRetry) it.promptText else "",
                attachedFiles = if (isRetry) it.attachedFiles else emptyList(),
                piiFindings = emptyList(),
                piiDismissedForText = "",
                isGenerating = true,
                streamingText = "",
                lastError = null,
                lastPromptForRetry = effectivePrompt
            )
        }

        generationJob = viewModelScope.launch {
            val sessionId = currentState.activeSessionId ?: repository.createSession(
                title = effectivePrompt.take(52),
                mode = mode,
                language = language
            ).also { newId ->
                activeSessionIdFlow.value = newId
                _uiState.update { it.copy(activeSessionId = newId) }
            }

            if (replacingErrorMessageId != null) {
                repository.deleteMessage(replacingErrorMessageId)
                lastFailedErrorMessageId = null
            }

            val historyBefore = repository.getMessagesSnapshot(sessionId)

            if (!isRetry) {
                repository.addMessage(
                    sessionId = sessionId,
                    role = "user",
                    rawContent = effectivePrompt,
                    attachmentNames = fileNames,
                    mode = mode,
                    language = language
                )
            }

            try {
                val result = aiEngine.generateStreaming(
                    userPrompt = effectivePrompt,
                    history = if (isRetry && historyBefore.lastOrNull()?.role == "user") {
                        historyBefore.dropLast(1)
                    } else {
                        historyBefore
                    },
                    attachments = files,
                    sessionFileContext = sessionFileCtx,
                    mode = mode,
                    language = language,
                    onStreamText = { liveText ->
                        _uiState.update { it.copy(streamingText = liveText) }
                    }
                )

                repository.addMessage(
                    sessionId = sessionId,
                    role = "model",
                    rawContent = result.structured.summary.ifBlank { result.structured.title },
                    structuredJson = result.serializedJson,
                    mode = mode,
                    language = language
                )

                if (historyBefore.isEmpty() || (isRetry && historyBefore.size <= 1)) {
                    repository.updateTitle(sessionId, result.structured.title)
                }

                lastFailedAttachments = emptyList()
                lastFailedErrorMessageId = null
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = "",
                        lastPromptForRetry = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                val msg = "Request timed out. Check your internet connection and tap Retry."
                val errId = repository.addMessage(
                    sessionId = sessionId,
                    role = "model",
                    rawContent = msg,
                    isError = true,
                    mode = mode,
                    language = language
                )
                lastFailedAttachments = files
                lastFailedErrorMessageId = errId
                _uiState.update { it.copy(isGenerating = false, streamingText = "", lastError = msg) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isGenerating = false, streamingText = "") }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI request failed", e)
                val safeMsg = e.localizedMessage?.take(220)
                    ?: "Something went wrong reaching Gemini. Please tap Retry."
                val errId = repository.addMessage(
                    sessionId = sessionId,
                    role = "model",
                    rawContent = safeMsg,
                    isError = true,
                    mode = mode,
                    language = language
                )
                lastFailedAttachments = files
                lastFailedErrorMessageId = errId
                _uiState.update { it.copy(isGenerating = false, streamingText = "", lastError = safeMsg) }
            }
        }
    }
}

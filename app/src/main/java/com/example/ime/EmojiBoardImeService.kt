package com.example.ime

import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.R
import com.example.core.ApiKeyStorage
import com.example.core.EmojiBoardContainer
import com.example.core.EmojiTranslationResult
import com.example.core.GeminiEmojiClient
import com.example.core.ZeroWidthSteganography
import com.example.ui.theme.EmojiBoardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EmojiBoardImeService :
    InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override val viewModelStore: ViewModelStore
        get() = store

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val uiState = MutableStateFlow(KeyboardUiState())

    private lateinit var keyStorage: ApiKeyStorage
    private lateinit var geminiClient: GeminiEmojiClient

    private var debounceJob: Job? = null
    private var translateJob: Job? = null
    private var lastShiftTapTime = 0L

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        keyStorage = EmojiBoardContainer.getKeyStorage(this)
        geminiClient = EmojiBoardContainer.getGeminiClient(this)
    }

    override fun onCreateInputView(): View {
        val composeView =
            ComposeView(this).apply {
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
                )
                setViewTreeLifecycleOwner(this@EmojiBoardImeService)
                setViewTreeViewModelStoreOwner(this@EmojiBoardImeService)
                setViewTreeSavedStateRegistryOwner(this@EmojiBoardImeService)
                setContent {
                    val state by uiState.collectAsState()
                    EmojiBoardTheme {
                        EmojiBoardKeyboardView(
                            state = state,
                            onCharClick = ::handleCharacterInput,
                            onBackspace = ::handleBackspace,
                            onSpace = ::handleSpace,
                            onEnter = ::handleEnter,
                            onShiftToggle = ::handleShiftToggle,
                            onSymbolsToggle = ::handleSymbolsToggle,
                            onSwitchKeyboard = ::handleSwitchKeyboard,
                            onEmojiTranslateClick = ::triggerImmediateTranslation,
                            onSuggestionClick = ::applyEmojiSuggestion,
                            onOpenSettingsClick = ::openEmojiBoardSettings,
                        )
                    }
                }
            }

        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
        return composeView
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (lifecycleRegistry.currentState != Lifecycle.State.RESUMED) {
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        }

        cancelTranslationJobs()
        val sensitive = isSensitiveInputType(info)
        val enterType = resolveEnterAction(info)
        val sentence = if (sensitive) "" else readActiveSentenceFromConnection()

        uiState.update {
            it.copy(
                activeSentence = sentence,
                suggestions = emptyList(),
                isTranslating = false,
                statusMessage = null,
                isMissingKey = false,
                isSensitiveField = sensitive,
                enterAction = enterType,
                shiftMode = if (sentence.isEmpty()) ShiftMode.ONCE else ShiftMode.OFF,
            )
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        cancelTranslationJobs()
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            lifecycleRegistry.currentState = Lifecycle.State.CREATED
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int,
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd,
        )
        if (!uiState.value.isSensitiveField) {
            val sentence = readActiveSentenceFromConnection()
            if (sentence != uiState.value.activeSentence) {
                uiState.update { it.copy(activeSentence = sentence) }
            }
        }
    }

    override fun onDestroy() {
        cancelTranslationJobs()
        serviceScope.cancel()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }

    private fun handleCharacterInput(charText: String) {
        val ic = currentInputConnection ?: return
        ic.commitText(charText, 1)

        if (uiState.value.shiftMode == ShiftMode.ONCE && !uiState.value.isSymbolsMode) {
            uiState.update { it.copy(shiftMode = ShiftMode.OFF) }
        }
        onTextMutated(scheduleAutoTranslate = true)
    }

    private fun handleSpace() {
        val ic = currentInputConnection ?: return
        ic.commitText(" ", 1)
        onTextMutated(scheduleAutoTranslate = true)
    }

    private fun handleBackspace() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val before = ic.getTextBeforeCursor(1, 0)
            if (before.isNullOrEmpty()) {
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL))
                ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL))
            } else {
                ic.deleteSurroundingTextInCodePoints(1, 0)
            }
        }
        onTextMutated(scheduleAutoTranslate = true)
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val editorInfo = currentInputEditorInfo
        val action = editorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine =
            editorInfo != null &&
                (editorInfo.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

        if (!isMultiLine &&
            action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        cancelTranslationJobs()
        uiState.update {
            it.copy(
                activeSentence = "",
                suggestions = emptyList(),
                isTranslating = false,
                statusMessage = null,
                isMissingKey = false,
                shiftMode = ShiftMode.ONCE,
            )
        }
    }

    private fun handleShiftToggle() {
        val now = System.currentTimeMillis()
        val nextMode =
            when (uiState.value.shiftMode) {
                ShiftMode.OFF -> ShiftMode.ONCE
                ShiftMode.ONCE ->
                    if (now - lastShiftTapTime < 350L) ShiftMode.LOCKED else ShiftMode.OFF
                ShiftMode.LOCKED -> ShiftMode.OFF
            }
        lastShiftTapTime = now
        uiState.update { it.copy(shiftMode = nextMode) }
    }

    private fun handleSymbolsToggle() {
        uiState.update { it.copy(isSymbolsMode = !it.isSymbolsMode) }
    }

    private fun handleSwitchKeyboard() {
        val switched =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                switchToNextInputMethod(false)
            } else {
                @Suppress("DEPRECATION")
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                val token = window?.window?.attributes?.token
                if (imm != null && token != null) {
                    imm.switchToNextInputMethod(token, false)
                } else {
                    false
                }
            }
        if (!switched) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showInputMethodPicker()
        }
    }

    private fun onTextMutated(scheduleAutoTranslate: Boolean) {
        if (uiState.value.isSensitiveField) return

        val sentence = readActiveSentenceFromConnection()
        cancelTranslationJobs()
        uiState.update {
            it.copy(
                activeSentence = sentence,
                suggestions = emptyList(),
                isTranslating = false,
                statusMessage = null,
                isMissingKey = false,
            )
        }

        if (scheduleAutoTranslate &&
            keyStorage.isAutoTranslateEnabled() &&
            hasTranslatableWords(sentence)
        ) {
            debounceJob =
                serviceScope.launch {
                    delay(AUTO_TRANSLATE_PAUSE_MS)
                    requestEmojiTranslation(sentence)
                }
        }
    }

    private fun triggerImmediateTranslation() {
        if (uiState.value.isSensitiveField) return
        val sentence = readActiveSentenceFromConnection()
        if (!hasTranslatableWords(sentence)) {
            uiState.update {
                it.copy(
                    statusMessage = getString(R.string.ime_idle_hint),
                    isMissingKey = false,
                )
            }
            return
        }
        cancelTranslationJobs()
        requestEmojiTranslation(sentence)
    }

    private fun requestEmojiTranslation(sentence: String) {
        translateJob?.cancel()
        translateJob =
            serviceScope.launch {
                uiState.update {
                    it.copy(
                        isTranslating = true,
                        statusMessage = null,
                        isMissingKey = false,
                    )
                }
                when (val result = geminiClient.translateToEmoji(sentence)) {
                    is EmojiTranslationResult.Success -> {
                        uiState.update {
                            it.copy(
                                suggestions = result.options,
                                isTranslating = false,
                                statusMessage = null,
                                isMissingKey = false,
                            )
                        }
                    }
                    is EmojiTranslationResult.MissingApiKey -> {
                        uiState.update {
                            it.copy(
                                suggestions = emptyList(),
                                isTranslating = false,
                                statusMessage = getString(R.string.ime_no_key_error),
                                isMissingKey = true,
                            )
                        }
                    }
                    is EmojiTranslationResult.Offline -> {
                        uiState.update {
                            it.copy(
                                suggestions = emptyList(),
                                isTranslating = false,
                                statusMessage = getString(R.string.ime_offline_error),
                                isMissingKey = false,
                            )
                        }
                    }
                    is EmojiTranslationResult.Error -> {
                        uiState.update {
                            it.copy(
                                suggestions = emptyList(),
                                isTranslating = false,
                                statusMessage = result.reason,
                                isMissingKey = false,
                            )
                        }
                    }
                }
            }
    }

    private fun applyEmojiSuggestion(emojiOption: String) {
        val ic = currentInputConnection ?: return
        val beforeCursor = ic.getTextBeforeCursor(250, 0)?.toString().orEmpty()
        val lineStart = beforeCursor.lastIndexOf('\n').let { if (it == -1) 0 else it + 1 }
        val rawLine = beforeCursor.substring(lineStart)
        val originalSentence = ZeroWidthSteganography.stripHiddenCharacters(rawLine).trim()

        if (rawLine.isNotEmpty()) {
            ic.deleteSurroundingText(rawLine.length, 0)
        }

        val payload =
            if (originalSentence.isNotEmpty()) {
                ZeroWidthSteganography.encode(emojiOption, originalSentence)
            } else {
                emojiOption
            }
        ic.commitText(payload, 1)

        cancelTranslationJobs()
        uiState.update {
            it.copy(
                activeSentence = "",
                suggestions = emptyList(),
                isTranslating = false,
                statusMessage = null,
                isMissingKey = false,
            )
        }
    }

    private fun openEmojiBoardSettings() {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        startActivity(intent)
    }

    private fun readActiveSentenceFromConnection(): String {
        val raw = currentInputConnection?.getTextBeforeCursor(250, 0)?.toString().orEmpty()
        val lineStart = raw.lastIndexOf('\n').let { if (it == -1) 0 else it + 1 }
        val currentLine = raw.substring(lineStart)
        return ZeroWidthSteganography.stripHiddenCharacters(currentLine).trim()
    }

    private fun hasTranslatableWords(sentence: String): Boolean {
        val letterCount = sentence.count { Character.isLetter(it) }
        return letterCount >= 2
    }

    private fun isSensitiveInputType(info: EditorInfo?): Boolean {
        if (info == null) return false
        val inputClass = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        if (inputClass == InputType.TYPE_CLASS_TEXT) {
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        if (inputClass == InputType.TYPE_CLASS_NUMBER) {
            return variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        return false
    }

    private fun resolveEnterAction(info: EditorInfo?): EnterActionType {
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val isMultiLine =
            info != null && (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (isMultiLine) return EnterActionType.NEWLINE
        return when (action) {
            EditorInfo.IME_ACTION_SEND -> EnterActionType.SEND
            EditorInfo.IME_ACTION_SEARCH -> EnterActionType.SEARCH
            EditorInfo.IME_ACTION_DONE -> EnterActionType.DONE
            EditorInfo.IME_ACTION_NEXT -> EnterActionType.NEXT
            else -> EnterActionType.NEWLINE
        }
    }

    private fun cancelTranslationJobs() {
        debounceJob?.cancel()
        debounceJob = null
        translateJob?.cancel()
        translateJob = null
    }

    companion object {
        private const val AUTO_TRANSLATE_PAUSE_MS = 1000L
    }
}

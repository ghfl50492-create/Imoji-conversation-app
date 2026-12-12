package com.example.ui

import android.app.Application
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ApiKeyStorage
import com.example.core.EmojiBoardContainer
import com.example.core.GeminiEmojiClient
import com.example.core.KeyValidationResult
import com.example.core.ZeroWidthSteganography
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    SETUP,
    DECODE,
    SETTINGS,
}

data class MainUiState(
    val currentTab: AppTab = AppTab.SETUP,
    val isImeEnabled: Boolean = false,
    val isImeSelected: Boolean = false,
    val hasSavedKey: Boolean = false,
    val apiKeyDraft: String = "",
    val isKeyVisible: Boolean = false,
    val isTestingKey: Boolean = false,
    val keyFeedbackMessage: String? = null,
    val isKeyFeedbackError: Boolean = false,
    val autoTranslateEnabled: Boolean = true,
    val sandboxText: String = "",
    val decodeInput: String = "",
    val decodeResult: ZeroWidthSteganography.DecodeResult? = null,
) {
    val allSetupDone: Boolean
        get() = isImeEnabled && isImeSelected && hasSavedKey
}

class MainViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val keyStorage: ApiKeyStorage = EmojiBoardContainer.getKeyStorage(application)
    private val geminiClient: GeminiEmojiClient = EmojiBoardContainer.getGeminiClient(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        val savedKey = keyStorage.getApiKey().orEmpty()
        _uiState.update {
            it.copy(
                hasSavedKey = savedKey.isNotBlank(),
                apiKeyDraft = savedKey,
                autoTranslateEnabled = keyStorage.isAutoTranslateEnabled(),
            )
        }
        refreshImeStatus()
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (tab == AppTab.SETUP || tab == AppTab.SETTINGS) {
            refreshImeStatus()
        }
    }

    fun refreshImeStatus() {
        val context = getApplication<Application>()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val pkg = context.packageName
        val enabled =
            imm?.enabledInputMethodList?.any { it.packageName == pkg } == true

        val defaultMethod =
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD,
            ).orEmpty()
        val selected = defaultMethod.startsWith("$pkg/") || defaultMethod.contains(pkg)

        _uiState.update {
            it.copy(
                isImeEnabled = enabled,
                isImeSelected = selected,
                hasSavedKey = keyStorage.hasApiKey(),
                autoTranslateEnabled = keyStorage.isAutoTranslateEnabled(),
            )
        }
    }

    fun updateApiKeyDraft(value: String) {
        _uiState.update {
            it.copy(
                apiKeyDraft = value,
                keyFeedbackMessage = null,
                isKeyFeedbackError = false,
            )
        }
    }

    fun toggleKeyVisibility() {
        _uiState.update { it.copy(isKeyVisible = !it.isKeyVisible) }
    }

    fun saveApiKey() {
        val trimmed = _uiState.value.apiKeyDraft.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    keyFeedbackMessage = "Please paste a Gemini API key first.",
                    isKeyFeedbackError = true,
                )
            }
            return
        }
        keyStorage.saveApiKey(trimmed)
        _uiState.update {
            it.copy(
                apiKeyDraft = trimmed,
                hasSavedKey = true,
                keyFeedbackMessage = "Key saved safely on this phone.",
                isKeyFeedbackError = false,
            )
        }
    }

    fun testAndSaveApiKey() {
        val candidate = _uiState.value.apiKeyDraft.trim()
        if (candidate.isEmpty()) {
            _uiState.update {
                it.copy(
                    keyFeedbackMessage = "Please paste a Gemini API key first.",
                    isKeyFeedbackError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingKey = true,
                    keyFeedbackMessage = "Checking key with Gemini…",
                    isKeyFeedbackError = false,
                )
            }
            when (val result = geminiClient.testApiKey(candidate)) {
                is KeyValidationResult.Valid -> {
                    keyStorage.saveApiKey(candidate)
                    _uiState.update {
                        it.copy(
                            apiKeyDraft = candidate,
                            hasSavedKey = true,
                            isTestingKey = false,
                            keyFeedbackMessage = "Key works and is saved securely!",
                            isKeyFeedbackError = false,
                        )
                    }
                }
                is KeyValidationResult.Invalid -> {
                    _uiState.update {
                        it.copy(
                            isTestingKey = false,
                            keyFeedbackMessage = result.message,
                            isKeyFeedbackError = true,
                        )
                    }
                }
            }
        }
    }

    fun clearApiKey() {
        keyStorage.clearApiKey()
        _uiState.update {
            it.copy(
                apiKeyDraft = "",
                hasSavedKey = false,
                keyFeedbackMessage = "Saved API key removed.",
                isKeyFeedbackError = false,
            )
        }
    }

    fun setAutoTranslateEnabled(enabled: Boolean) {
        keyStorage.setAutoTranslateEnabled(enabled)
        _uiState.update { it.copy(autoTranslateEnabled = enabled) }
    }

    fun updateSandboxText(text: String) {
        _uiState.update { it.copy(sandboxText = text) }
    }

    fun updateDecodeInput(text: String) {
        val decoded =
            if (text.isBlank()) {
                null
            } else {
                ZeroWidthSteganography.decode(text)
            }
        _uiState.update {
            it.copy(
                decodeInput = text,
                decodeResult = decoded,
            )
        }
    }

    fun clearDecode() {
        _uiState.update {
            it.copy(
                decodeInput = "",
                decodeResult = null,
            )
        }
    }
}

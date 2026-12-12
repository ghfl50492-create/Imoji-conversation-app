package com.example.ime

enum class ShiftMode {
    OFF,
    ONCE,
    LOCKED,
}

enum class EnterActionType {
    NEWLINE,
    SEND,
    SEARCH,
    DONE,
    NEXT,
}

data class KeyboardUiState(
    val activeSentence: String = "",
    val suggestions: List<String> = emptyList(),
    val isTranslating: Boolean = false,
    val statusMessage: String? = null,
    val isMissingKey: Boolean = false,
    val shiftMode: ShiftMode = ShiftMode.ONCE,
    val isSymbolsMode: Boolean = false,
    val isSensitiveField: Boolean = false,
    val enterAction: EnterActionType = EnterActionType.NEWLINE,
)

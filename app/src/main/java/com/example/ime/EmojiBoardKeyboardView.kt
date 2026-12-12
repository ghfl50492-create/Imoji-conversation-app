package com.example.ime

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.DarkAmberContainer
import com.example.ui.theme.DarkAmberPrimary
import com.example.ui.theme.DarkCreamInk
import com.example.ui.theme.DarkMutedInk
import com.example.ui.theme.EspressoInk
import com.example.ui.theme.ImeDarkBackdrop
import com.example.ui.theme.ImeDarkKeyAction
import com.example.ui.theme.ImeDarkKeySurface
import com.example.ui.theme.ImeLightBackdrop
import com.example.ui.theme.ImeLightKeyAction
import com.example.ui.theme.ImeLightKeySurface
import com.example.ui.theme.MutedCocoa
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.PlusJakartaSans
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val QWERTY_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QWERTY_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QWERTY_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

private val SYMBOLS_ROW_1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val SYMBOLS_ROW_2 = listOf("@", "#", "₹", "_", "&", "-", "+", "(", ")")
private val SYMBOLS_ROW_3 = listOf("*", "\"", "'", ":", ";", "!", "?")

@Composable
fun EmojiBoardKeyboardView(
    state: KeyboardUiState,
    onCharClick: (String) -> Unit,
    onBackspace: () -> Unit,
    onSpace: () -> Unit,
    onEnter: () -> Unit,
    onShiftToggle: () -> Unit,
    onSymbolsToggle: () -> Unit,
    onSwitchKeyboard: () -> Unit,
    onEmojiTranslateClick: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val backdropColor = if (isDark) ImeDarkBackdrop else ImeLightBackdrop
    val keySurfaceColor = if (isDark) ImeDarkKeySurface else ImeLightKeySurface
    val actionKeyColor = if (isDark) ImeDarkKeyAction else ImeLightKeyAction
    val keyTextColor = if (isDark) DarkCreamInk else EspressoInk
    val mutedTextColor = if (isDark) DarkMutedInk else MutedCocoa
    val accentBg = if (isDark) DarkAmberPrimary else AmberPrimary
    val accentFg = if (isDark) EspressoInk else Color.White
    val suggestionBg = if (isDark) DarkAmberContainer else AmberContainer
    val suggestionTextColor = if (isDark) DarkCreamInk else OnAmberContainer

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .background(backdropColor)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SuggestionBar(
            state = state,
            suggestionBg = suggestionBg,
            suggestionTextColor = suggestionTextColor,
            mutedTextColor = mutedTextColor,
            accentBg = accentBg,
            onSuggestionClick = onSuggestionClick,
            onOpenSettingsClick = onOpenSettingsClick,
        )

        val row1 = if (state.isSymbolsMode) SYMBOLS_ROW_1 else QWERTY_ROW_1
        val row2 = if (state.isSymbolsMode) SYMBOLS_ROW_2 else QWERTY_ROW_2
        val row3 = if (state.isSymbolsMode) SYMBOLS_ROW_3 else QWERTY_ROW_3

        // Row 1
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            row1.forEach { key ->
                val label = formatKeyLabel(key, state.shiftMode, state.isSymbolsMode)
                CharacterKey(
                    label = label,
                    bgColor = keySurfaceColor,
                    textColor = keyTextColor,
                    onClick = { onCharClick(label) },
                )
            }
        }

        // Row 2
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Spacer(modifier = Modifier.weight(0.45f))
            row2.forEach { key ->
                val label = formatKeyLabel(key, state.shiftMode, state.isSymbolsMode)
                CharacterKey(
                    label = label,
                    bgColor = keySurfaceColor,
                    textColor = keyTextColor,
                    onClick = { onCharClick(label) },
                )
            }
            Spacer(modifier = Modifier.weight(0.45f))
        }

        // Row 3: Shift + Letters + Backspace
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val shiftActive = !state.isSymbolsMode && state.shiftMode != ShiftMode.OFF
            SpecialIconKey(
                weight = 1.4f,
                bgColor = if (shiftActive) accentBg.copy(alpha = 0.22f) else actionKeyColor,
                testTag = "ime_shift_key",
                onClick = {
                    if (state.isSymbolsMode) {
                        onCharClick(",")
                    } else {
                        onShiftToggle()
                    }
                },
            ) {
                if (state.isSymbolsMode) {
                    Text(
                        text = ",",
                        fontFamily = PlusJakartaSans,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = keyTextColor,
                    )
                } else {
                    Icon(
                        imageVector =
                            when (state.shiftMode) {
                                ShiftMode.LOCKED -> Icons.Filled.KeyboardCapslock
                                ShiftMode.ONCE -> Icons.Filled.KeyboardCapslock
                                ShiftMode.OFF -> Icons.Outlined.ArrowUpward
                            },
                        contentDescription = stringResource(R.string.ime_cd_shift),
                        tint = if (shiftActive) accentBg else keyTextColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            row3.forEach { key ->
                val label = formatKeyLabel(key, state.shiftMode, state.isSymbolsMode)
                CharacterKey(
                    label = label,
                    bgColor = keySurfaceColor,
                    textColor = keyTextColor,
                    onClick = { onCharClick(label) },
                )
            }

            BackspaceKey(
                weight = 1.4f,
                bgColor = actionKeyColor,
                iconTint = keyTextColor,
                onBackspace = onBackspace,
            )
        }

        // Row 4: ?123 | Switch Keyboard | Space | Emoji ✨ | Enter
        Row(
            modifier = Modifier.fillMaxWidth().height(50.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SpecialTextKey(
                text = if (state.isSymbolsMode) "ABC" else "?123",
                weight = 1.25f,
                bgColor = actionKeyColor,
                textColor = keyTextColor,
                testTag = "ime_symbols_key",
                onClick = onSymbolsToggle,
            )

            SpecialIconKey(
                weight = 1.0f,
                bgColor = actionKeyColor,
                testTag = "ime_switch_keyboard_key",
                onClick = onSwitchKeyboard,
            ) {
                Icon(
                    imageVector = Icons.Filled.Language,
                    contentDescription = stringResource(R.string.ime_cd_switch_keyboard),
                    tint = keyTextColor,
                    modifier = Modifier.size(22.dp),
                )
            }

            // Spacebar
            SpecialTextKey(
                text = "EmojiBoard",
                weight = 3.8f,
                bgColor = keySurfaceColor,
                textColor = mutedTextColor,
                fontSizeSp = 14,
                testTag = "ime_space_key",
                onClick = onSpace,
            )

            // Emoji trigger button ✨
            SpecialIconKey(
                weight = 1.25f,
                bgColor = accentBg,
                testTag = "ime_emoji_button",
                onClick = onEmojiTranslateClick,
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = stringResource(R.string.ime_cd_emoji_trigger),
                    tint = accentFg,
                    modifier = Modifier.size(23.dp),
                )
            }

            // Enter / Send key
            SpecialIconKey(
                weight = 1.35f,
                bgColor = actionKeyColor,
                testTag = "ime_enter_key",
                onClick = onEnter,
            ) {
                val enterIcon =
                    when (state.enterAction) {
                        EnterActionType.SEND -> Icons.AutoMirrored.Filled.Send
                        EnterActionType.SEARCH -> Icons.Filled.Search
                        EnterActionType.DONE -> Icons.Filled.Check
                        else -> Icons.AutoMirrored.Filled.KeyboardReturn
                    }
                Icon(
                    imageVector = enterIcon,
                    contentDescription = stringResource(R.string.ime_cd_enter),
                    tint = keyTextColor,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun SuggestionBar(
    state: KeyboardUiState,
    suggestionBg: Color,
    suggestionTextColor: Color,
    mutedTextColor: Color,
    accentBg: Color,
    onSuggestionClick: (String) -> Unit,
    onOpenSettingsClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState =
                Triple(
                    state.isTranslating,
                    state.suggestions,
                    state.statusMessage ?: state.activeSentence,
                ),
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "suggestion_bar_transition",
        ) { (isTranslating, suggestions, _) ->
            when {
                isTranslating -> {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(suggestionBg.copy(alpha = 0.65f))
                                .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = accentBg,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.ime_loading),
                            fontFamily = PlusJakartaSans,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = suggestionTextColor,
                        )
                    }
                }

                suggestions.isNotEmpty() -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        suggestions.take(3).forEachIndexed { index, emojiOption ->
                            Surface(
                                modifier =
                                    Modifier.weight(1f)
                                        .fillMaxHeight()
                                        .testTag("ime_suggestion_$index")
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(onClick = { onSuggestionClick(emojiOption) }),
                                shape = RoundedCornerShape(14.dp),
                                color = suggestionBg,
                                tonalElevation = 1.dp,
                            ) {
                                Box(
                                    modifier = Modifier.border(
                                        width = 1.dp,
                                        color = accentBg.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(14.dp),
                                    ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = emojiOption,
                                        fontSize = 21.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                state.statusMessage != null -> {
                    val modifier =
                        if (state.isMissingKey) {
                            Modifier.fillMaxWidth()
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .background(suggestionBg.copy(alpha = 0.7f))
                                .clickable(onClick = onOpenSettingsClick)
                                .padding(horizontal = 12.dp)
                        } else {
                            Modifier.fillMaxWidth()
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp)
                        }
                    Box(modifier = modifier, contentAlignment = Alignment.Center) {
                        Text(
                            text = state.statusMessage,
                            fontFamily = PlusJakartaSans,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (state.isMissingKey) suggestionTextColor else mutedTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("ime_status_message"),
                        )
                    }
                }

                else -> {
                    val hintText =
                        if (state.activeSentence.isNotBlank() && !state.isSensitiveField) {
                            "“${state.activeSentence.takeLast(36)}”"
                        } else {
                            stringResource(R.string.ime_idle_hint)
                        }
                    Box(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = hintText,
                            fontFamily = PlusJakartaSans,
                            fontSize = 14.sp,
                            color = mutedTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.CharacterKey(
    label: String,
    bgColor: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier =
            Modifier.weight(1f)
                .fillMaxHeight()
                .shadow(elevation = if (pressed) 0.dp else 1.dp, shape = shape)
                .clip(shape)
                .background(if (pressed) bgColor.copy(alpha = 0.75f) else bgColor)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onClick()
                    },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontFamily = PlusJakartaSans,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
    }
}

@Composable
private fun RowScope.SpecialTextKey(
    text: String,
    weight: Float,
    bgColor: Color,
    textColor: Color,
    fontSizeSp: Int = 14,
    testTag: String,
    onClick: () -> Unit,
) {
    val view = LocalView.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier =
            Modifier.weight(weight)
                .fillMaxHeight()
                .testTag(testTag)
                .shadow(elevation = 1.dp, shape = shape)
                .clip(shape)
                .background(bgColor)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = PlusJakartaSans,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun RowScope.SpecialIconKey(
    weight: Float,
    bgColor: Color,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val view = LocalView.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier =
            Modifier.weight(weight)
                .fillMaxHeight()
                .testTag(testTag)
                .shadow(elevation = 1.dp, shape = shape)
                .clip(shape)
                .background(bgColor)
                .clickable {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onClick()
                },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

@Composable
private fun RowScope.BackspaceKey(
    weight: Float,
    bgColor: Color,
    iconTint: Color,
    onBackspace: () -> Unit,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(8.dp)

    Box(
        modifier =
            Modifier.weight(weight)
                .fillMaxHeight()
                .testTag("ime_backspace_key")
                .shadow(elevation = 1.dp, shape = shape)
                .clip(shape)
                .background(bgColor)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            onBackspace()
                            val repeatJob =
                                scope.launch {
                                    delay(420L)
                                    while (true) {
                                        onBackspace()
                                        delay(55L)
                                    }
                                }
                            tryAwaitRelease()
                            repeatJob.cancel()
                        },
                    )
                },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Backspace,
            contentDescription = stringResource(R.string.ime_cd_backspace),
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
    }
}

private fun formatKeyLabel(key: String, shiftMode: ShiftMode, isSymbolsMode: Boolean): String {
    if (isSymbolsMode) return key
    return if (shiftMode == ShiftMode.OFF) key else key.uppercase()
}

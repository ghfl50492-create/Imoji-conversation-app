package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.ZeroWidthSteganography
import com.example.ime.EmojiBoardKeyboardView
import com.example.ime.KeyboardUiState
import com.example.ui.AppTab
import com.example.ui.MainUiState
import com.example.ui.theme.EmojiBoardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app name matches EmojiBoard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("EmojiBoard", context.getString(R.string.app_name))
    }

    @Test
    fun `setup and decode flow displays decoded message`() {
        val encodedSample = ZeroWidthSteganography.encode("🌅☀️🚶🏠", "kal subah mere ghar aa jana")

        composeRule.setContent {
            var currentState by remember {
                mutableStateOf(MainUiState(currentTab = AppTab.SETUP))
            }
            EmojiBoardTheme {
                EmojiBoardAppShell(
                    state = currentState,
                    onSelectTab = { currentState = currentState.copy(currentTab = it) },
                    onApiKeyChanged = {},
                    onToggleKeyVisibility = {},
                    onSaveApiKey = {},
                    onTestApiKey = {},
                    onSandboxTextChanged = {},
                    onDecodeInputChanged = { text ->
                        currentState =
                            currentState.copy(
                                decodeInput = text,
                                decodeResult = ZeroWidthSteganography.decode(text),
                            )
                    },
                    onClearDecode = {},
                    onAutoTranslateChanged = {},
                    onClearApiKey = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("step1_enable_button").assertIsDisplayed()
        composeRule.onNodeWithTag("step2_choose_button").assertIsDisplayed()
        composeRule.onNodeWithTag("api_key_input").assertIsDisplayed()

        // Switch to Decode tab and paste encoded message
        composeRule.onNodeWithTag("nav_decode_tab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("decode_input_field").performTextInput(encodedSample)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("decoded_output_text").assertIsDisplayed()
        composeRule.onNodeWithText("kal subah mere ghar aa jana").assertIsDisplayed()
    }

    @Test
    fun `keyboard renders suggestions and invokes selection callback`() {
        var selectedSuggestion: String? = null
        var emojiTriggered = false

        composeRule.setContent {
            EmojiBoardTheme {
                EmojiBoardKeyboardView(
                    state =
                        KeyboardUiState(
                            activeSentence = "kal subah mere ghar aa jana",
                            suggestions = listOf("🌅☀️🚶🏠", "⏰🌞👣🏡", "📅☀️🏠🙏"),
                        ),
                    onCharClick = {},
                    onBackspace = {},
                    onSpace = {},
                    onEnter = {},
                    onShiftToggle = {},
                    onSymbolsToggle = {},
                    onSwitchKeyboard = {},
                    onEmojiTranslateClick = { emojiTriggered = true },
                    onSuggestionClick = { selectedSuggestion = it },
                    onOpenSettingsClick = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ime_suggestion_0").assertIsDisplayed().performClick()
        assertEquals("🌅☀️🚶🏠", selectedSuggestion)

        composeRule.onNodeWithTag("ime_emoji_button").performClick()
        assertTrue(emojiTriggered)
    }
}

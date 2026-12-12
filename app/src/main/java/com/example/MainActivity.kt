package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppTab
import com.example.ui.DecodeScreen
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.SettingsScreen
import com.example.ui.SetupScreen
import com.example.ui.theme.EmojiBoardTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.refreshImeStatus()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            EmojiBoardTheme {
                EmojiBoardAppShell(
                    state = state,
                    onSelectTab = viewModel::selectTab,
                    onApiKeyChanged = viewModel::updateApiKeyDraft,
                    onToggleKeyVisibility = viewModel::toggleKeyVisibility,
                    onSaveApiKey = viewModel::saveApiKey,
                    onTestApiKey = viewModel::testAndSaveApiKey,
                    onSandboxTextChanged = viewModel::updateSandboxText,
                    onDecodeInputChanged = viewModel::updateDecodeInput,
                    onClearDecode = viewModel::clearDecode,
                    onAutoTranslateChanged = viewModel::setAutoTranslateEnabled,
                    onClearApiKey = viewModel::clearApiKey,
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            viewModel.refreshImeStatus()
        }
    }
}

@Composable
fun EmojiBoardAppShell(
    state: MainUiState,
    onSelectTab: (AppTab) -> Unit,
    onApiKeyChanged: (String) -> Unit,
    onToggleKeyVisibility: () -> Unit,
    onSaveApiKey: () -> Unit,
    onTestApiKey: () -> Unit,
    onSandboxTextChanged: (String) -> Unit,
    onDecodeInputChanged: (String) -> Unit,
    onClearDecode: () -> Unit,
    onAutoTranslateChanged: (Boolean) -> Unit,
    onClearApiKey: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val textToolbar = LocalTextToolbar.current

    fun switchTabSafely(target: AppTab) {
        if (textToolbar.status == TextToolbarStatus.Shown) {
            textToolbar.hide()
        }
        focusManager.clearFocus(force = true)
        onSelectTab(target)
    }

    BackHandler(enabled = state.currentTab != AppTab.SETUP) {
        switchTabSafely(AppTab.SETUP)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.currentTab == AppTab.SETUP,
                    onClick = { switchTabSafely(AppTab.SETUP) },
                    icon = {
                        Icon(
                            imageVector =
                                if (state.currentTab == AppTab.SETUP) {
                                    Icons.Filled.AutoAwesome
                                } else {
                                    Icons.Outlined.AutoAwesome
                                },
                            contentDescription = stringResource(R.string.tab_setup),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_setup)) },
                    modifier = Modifier.testTag("nav_setup_tab"),
                )

                NavigationBarItem(
                    selected = state.currentTab == AppTab.DECODE,
                    onClick = { switchTabSafely(AppTab.DECODE) },
                    icon = {
                        Icon(
                            imageVector =
                                if (state.currentTab == AppTab.DECODE) {
                                    Icons.Filled.MarkChatRead
                                } else {
                                    Icons.Outlined.MarkChatRead
                                },
                            contentDescription = stringResource(R.string.tab_decode),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_decode)) },
                    modifier = Modifier.testTag("nav_decode_tab"),
                )

                NavigationBarItem(
                    selected = state.currentTab == AppTab.SETTINGS,
                    onClick = { switchTabSafely(AppTab.SETTINGS) },
                    icon = {
                        Icon(
                            imageVector =
                                if (state.currentTab == AppTab.SETTINGS) {
                                    Icons.Filled.Settings
                                } else {
                                    Icons.Outlined.Settings
                                },
                            contentDescription = stringResource(R.string.tab_settings),
                        )
                    },
                    label = { Text(stringResource(R.string.tab_settings)) },
                    modifier = Modifier.testTag("nav_settings_tab"),
                )
            }
        },
    ) { innerPadding ->
        when (state.currentTab) {
            AppTab.SETUP ->
                SetupScreen(
                    state = state,
                    onApiKeyChanged = onApiKeyChanged,
                    onToggleKeyVisibility = onToggleKeyVisibility,
                    onSaveApiKey = onSaveApiKey,
                    onTestApiKey = onTestApiKey,
                    onSandboxTextChanged = onSandboxTextChanged,
                    modifier = Modifier.padding(innerPadding),
                )

            AppTab.DECODE ->
                DecodeScreen(
                    state = state,
                    onDecodeInputChanged = onDecodeInputChanged,
                    onClearDecode = onClearDecode,
                    modifier = Modifier.padding(innerPadding),
                )

            AppTab.SETTINGS ->
                SettingsScreen(
                    state = state,
                    onAutoTranslateChanged = onAutoTranslateChanged,
                    onClearApiKey = onClearApiKey,
                    onGoToSetup = { switchTabSafely(AppTab.SETUP) },
                    modifier = Modifier.padding(innerPadding),
                )
        }
    }
}

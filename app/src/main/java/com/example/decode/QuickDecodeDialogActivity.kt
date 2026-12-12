package com.example.decode

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.core.ZeroWidthSteganography
import com.example.ui.theme.EmojiBoardTheme

/**
 * Lightweight popup launched when the user selects an emoji message in WhatsApp (ACTION_PROCESS_TEXT)
 * or shares a message to EmojiBoard (ACTION_SEND).
 */
class QuickDecodeDialogActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rawText = extractIncomingText(intent)
        val result = ZeroWidthSteganography.decode(rawText)

        setContent {
            var copied by remember { mutableStateOf(false) }
            val textToolbar = LocalTextToolbar.current

            fun closeSafely() {
                if (textToolbar.status == TextToolbarStatus.Shown) {
                    textToolbar.hide()
                }
                finish()
            }

            EmojiBoardTheme {
                Dialog(onDismissRequest = { closeSafely() }) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            if (result.visibleContent.isNotBlank()) {
                                Text(
                                    text = result.visibleContent,
                                    fontSize = 28.sp,
                                    lineHeight = 36.sp,
                                )
                            }

                            if (result.hasHiddenMessage) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.decoded_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                        SelectionContainer {
                                            Text(
                                                text = result.originalText.orEmpty(),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.testTag("popup_decoded_text"),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = stringResource(R.string.decode_not_found),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (result.hasHiddenMessage) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm =
                                                getSystemService(Context.CLIPBOARD_SERVICE)
                                                    as? ClipboardManager
                                            cm?.setPrimaryClip(
                                                ClipData.newPlainText(
                                                    "EmojiBoard Decoded",
                                                    result.originalText.orEmpty(),
                                                ),
                                            )
                                            copied = true
                                        },
                                        modifier =
                                            Modifier.weight(1f)
                                                .height(48.dp)
                                                .testTag("popup_copy_button"),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(
                                            imageVector =
                                                if (copied) {
                                                    Icons.Filled.Check
                                                } else {
                                                    Icons.Filled.ContentCopy
                                                },
                                            contentDescription = null,
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text =
                                                if (copied) {
                                                    stringResource(R.string.copied_feedback)
                                                } else {
                                                    stringResource(R.string.btn_copy_decoded)
                                                },
                                        )
                                    }
                                }

                                Button(
                                    onClick = { closeSafely() },
                                    modifier =
                                        Modifier.weight(1f)
                                            .height(48.dp)
                                            .testTag("popup_close_button"),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Done")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractIncomingText(intent: Intent?): String {
        if (intent == null) return ""
        return when (intent.action) {
            Intent.ACTION_PROCESS_TEXT ->
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            Intent.ACTION_SEND ->
                intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            else -> ""
        }
    }
}

package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RedRockGold
import com.example.ui.theme.RedRockGreyBg
import com.example.ui.theme.RedRockGreyBorder
import com.example.ui.theme.RedRockGreyCard
import com.example.ui.theme.RedRockGreySurface
import com.example.ui.theme.RedRockTextMuted
import com.example.ui.theme.RedRockTextPrimary
import com.example.ui.theme.RedRockVermilion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    uiState: AiUiState,
    bookContext: BookContext,
    onQuickAction: (AiQuickAction) -> Unit,
    onSendPrompt: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var promptText by rememberSaveable { mutableStateOf("") }
    var selectedActionId by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RedRockGreySurface,
        contentColor = RedRockTextPrimary,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("ai_assistant_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = RedRockVermilion.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RedRockVermilion.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = RedRockGold,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Red Rock AI Assistant",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = RedRockTextPrimary
                        )
                    )
                    Text(
                        text = "Powered by Gemini • Publishing & A+ Copy Helper",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = RedRockTextMuted
                        )
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close AI Assistant",
                        tint = RedRockTextMuted
                    )
                }
            }

            // Active book context banner
            Surface(
                color = RedRockGreyBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RedRockGreyBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = if (bookContext.hasBookInfo) RedRockGold else RedRockTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (bookContext.hasBookInfo) {
                                buildString {
                                    append(bookContext.title.ifBlank { "Untitled Book" })
                                    if (bookContext.author.isNotBlank()) {
                                        append(" — ")
                                        append(bookContext.author)
                                    }
                                }
                            } else {
                                "No book details loaded yet"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = RedRockTextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (bookContext.hasBookInfo) {
                                listOfNotNull(
                                    bookContext.trimSize.takeIf { it.isNotBlank() }?.let { "Trim: $it" },
                                    bookContext.pageCount.takeIf { it.isNotBlank() }?.let { "$it pp" },
                                    "Tab: ${bookContext.activeTab}"
                                ).joinToString(" • ")
                            } else {
                                "Enter a title or upload a manuscript in the studio to tailor answers automatically."
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = RedRockTextMuted,
                                fontSize = 11.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick Action Chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Studio Actions",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = RedRockTextMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiQuickAction.entries.forEach { action ->
                        FilterChip(
                            selected = selectedActionId == action.id,
                            onClick = {
                                selectedActionId = action.id
                                onQuickAction(action)
                            },
                            label = {
                                Text(
                                    text = action.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = RedRockGreyCard,
                                labelColor = RedRockTextPrimary,
                                selectedContainerColor = RedRockVermilion.copy(alpha = 0.28f),
                                selectedLabelColor = Color.White
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedActionId == action.id,
                                borderColor = RedRockGreyBorder,
                                selectedBorderColor = RedRockVermilion
                            ),
                            modifier = Modifier.testTag("ai_quick_${action.id}")
                        )
                    }
                }
            }

            // Custom Prompt Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = {
                        Text(
                            text = "Ask for blurbs, A+ headlines, keywords, cover advice...",
                            color = RedRockTextMuted,
                            fontSize = 13.sp
                        )
                    },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RedRockGold,
                        unfocusedBorderColor = RedRockGreyBorder,
                        focusedContainerColor = RedRockGreyBg,
                        unfocusedContainerColor = RedRockGreyBg,
                        focusedTextColor = RedRockTextPrimary,
                        unfocusedTextColor = RedRockTextPrimary,
                        cursorColor = RedRockGold
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_prompt_input")
                )
                Button(
                    onClick = {
                        selectedActionId = null
                        onSendPrompt(promptText)
                    },
                    enabled = promptText.isNotBlank() && uiState !is AiUiState.Loading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RedRockVermilion,
                        contentColor = Color.White,
                        disabledContainerColor = RedRockGreyCard,
                        disabledContentColor = RedRockTextMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(56.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send prompt to Gemini",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Output Area
            when (uiState) {
                AiUiState.Idle -> {
                    Surface(
                        color = RedRockGreyBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RedRockGreyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Pick a quick action above or type any publishing question to generate copy, A+ module ideas, or print-layout feedback.",
                            color = RedRockTextMuted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                AiUiState.Loading -> {
                    Surface(
                        color = RedRockGreyBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RedRockGreyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = RedRockGold,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Generating with Gemini...",
                                color = RedRockTextPrimary,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }

                is AiUiState.Streaming, is AiUiState.Success -> {
                    val output = when (uiState) {
                        is AiUiState.Streaming -> uiState.text
                        is AiUiState.Success -> uiState.text
                        else -> ""
                    }
                    Surface(
                        color = RedRockGreyBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            if (uiState is AiUiState.Streaming) RedRockGold.copy(alpha = 0.6f) else RedRockGreyBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_response_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (uiState is AiUiState.Streaming) "Writing..." else "Gemini Suggestion",
                                    color = RedRockGold,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f)
                                )
                                if (uiState is AiUiState.Streaming) {
                                    CircularProgressIndicator(
                                        color = RedRockGold,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            SelectionContainer {
                                Text(
                                    text = output,
                                    color = RedRockTextPrimary,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { copyToClipboard(context, output) },
                                    border = BorderStroke(1.dp, RedRockGreyBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_copy_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = null,
                                        tint = RedRockTextPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy", color = RedRockTextPrimary, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedActionId = null
                                        onClear()
                                    },
                                    border = BorderStroke(1.dp, RedRockGreyBorder),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("ai_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Clear AI response",
                                        tint = RedRockTextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Clear", color = RedRockTextMuted, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                is AiUiState.Error -> {
                    Surface(
                        color = Color(0xFF3A1E20),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RedRockVermilion.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_error_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = uiState.message,
                                color = Color(0xFFFECACA),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Red Rock AI Output", text))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

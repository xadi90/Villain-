package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import com.example.model.formatTimeMs
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenContainer
import com.example.ui.theme.NotoSerifBengaliFamily
import com.example.ui.theme.PureBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun LyricsTabScreen(
    lines: List<LyricLine>,
    activeLineIndex: Int,
    syncCursorIndex: Int,
    currentTimeMs: Long,
    isPlaying: Boolean,
    style: LyricStyleConfig,
    selectedLineIdForEdit: Int?,
    onTogglePlay: () -> Unit,
    onJumpToLine: (LyricLine) -> Unit,
    onStampLine: (Int) -> Unit,
    onStampNext: () -> Unit,
    onResetSyncCursor: () -> Unit,
    onNudgeStart: (Int, Long) -> Unit,
    onNudgeEnd: (Int, Long) -> Unit,
    onAutoDistribute: () -> Unit,
    onOpenEditor: (Int?) -> Unit,
    onSaveLineText: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val highlightPhrase = style.highlightPhrase.trim()
    val nextSyncLine = lines.getOrNull(syncCursorIndex)

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Real-time Music Sync Studio Banner
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LIVE SYNC • ${formatTimeMs(currentTimeMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonGreen
                        )
                        Text(
                            text = nextSyncLine?.let {
                                "Next #${syncCursorIndex + 1}: ${it.text}"
                            } ?: "All lines synced",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = NotoSerifBengaliFamily
                            ),
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioSurfaceHigh)
                            .testTag("lyrics_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause music" else "Play music",
                            tint = NeonGreen
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStampNext,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonGreen,
                            contentColor = PureBlack
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stamp_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "STAMP #${syncCursorIndex + 1}",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onResetSyncCursor,
                        border = BorderStroke(1.dp, StudioBorderStrong),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_sync_cursor_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset sync to line 1",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onAutoDistribute,
                        border = BorderStroke(1.dp, StudioBorderStrong),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("auto_distribute_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Balance,
                            contentDescription = "Auto distribute timings evenly",
                            tint = NeonGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Scrollable Lyric Timing Cards
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("lyrics_list")
        ) {
            itemsIndexed(
                items = lines,
                key = { _, line -> line.id }
            ) { index, line ->
                val isActive = index == activeLineIndex
                val isPowerLine = highlightPhrase.isNotEmpty() && line.text.contains(highlightPhrase)
                val isSyncTarget = index == syncCursorIndex

                LyricLineCard(
                    index = index,
                    line = line,
                    isActive = isActive,
                    isPowerLine = isPowerLine,
                    isSyncTarget = isSyncTarget,
                    onJump = { onJumpToLine(line) },
                    onStamp = { onStampLine(index) },
                    onNudgeStart = { delta -> onNudgeStart(line.id, delta) },
                    onNudgeEnd = { delta -> onNudgeEnd(line.id, delta) },
                    onEdit = { onOpenEditor(line.id) }
                )
            }
        }
    }

    // Edit Bengali Lyric Text Dialog
    val editingLine = lines.firstOrNull { it.id == selectedLineIdForEdit }
    if (editingLine != null) {
        var draft by remember(editingLine.id) { mutableStateOf(editingLine.text) }
        AlertDialog(
            onDismissRequest = { onOpenEditor(null) },
            containerColor = StudioSurface,
            title = {
                Text(
                    text = "Edit Lyric Line",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = HindSiliguriFamily,
                        fontSize = 18.sp,
                        color = TextPrimary
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonGreen,
                        unfocusedBorderColor = StudioBorderStrong,
                        cursorColor = NeonGreen
                    ),
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_lyric_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = { onSaveLineText(editingLine.id, draft) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonGreen,
                        contentColor = PureBlack
                    ),
                    modifier = Modifier.testTag("save_lyric_edit_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { onOpenEditor(null) }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LyricLineCard(
    index: Int,
    line: LyricLine,
    isActive: Boolean,
    isPowerLine: Boolean,
    isSyncTarget: Boolean,
    onJump: () -> Unit,
    onStamp: () -> Unit,
    onNudgeStart: (Long) -> Unit,
    onNudgeEnd: (Long) -> Unit,
    onEdit: () -> Unit
) {
    val borderColor = when {
        isActive -> NeonGreen
        isPowerLine -> NeonGreen.copy(alpha = 0.45f)
        isSyncTarget -> StudioBorderStrong
        else -> StudioBorder
    }
    val containerColor = when {
        isActive -> NeonGreenContainer.copy(alpha = 0.55f)
        else -> StudioSurface
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isActive) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lyric_card_$index")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onJump),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isActive) NeonGreen else StudioSurfaceHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isActive) PureBlack else TextSecondary
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = NotoSerifBengaliFamily,
                            fontSize = 17.sp,
                            lineHeight = 25.sp
                        ),
                        color = if (isPowerLine) NeonGreen else TextPrimary
                    )
                    if (isPowerLine) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = NeonGreen,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Power Glow Highlight",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonGreen
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_line_button_$index")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit line ${index + 1}",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Manual Start / End Timing Controls (all IconButtons preserve 48dp minimum touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "IN",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                    IconButton(onClick = { onNudgeStart(-200L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease start time",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = formatTimeMs(line.startMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) NeonGreen else TextPrimary
                    )
                    IconButton(onClick = { onNudgeStart(200L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase start time",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "OUT",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                    IconButton(onClick = { onNudgeEnd(-200L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease end time",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = formatTimeMs(line.endMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    IconButton(onClick = { onNudgeEnd(200L) }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase end time",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                TextButton(
                    onClick = onStamp,
                    modifier = Modifier.testTag("stamp_line_button_$index")
                ) {
                    Text(
                        text = "STAMP",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonGreen
                    )
                }
            }
        }
    }
}

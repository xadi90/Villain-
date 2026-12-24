package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FormatAlignCenter
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AudioTrackInfo
import com.example.model.StudioTab
import com.example.ui.components.FullscreenPreviewOverlay
import com.example.ui.components.LyricCanvas9x16
import com.example.ui.components.TransportBar
import com.example.ui.screens.ExportTabScreen
import com.example.ui.screens.LyricsTabScreen
import com.example.ui.screens.StyleTabScreen
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenContainer
import com.example.ui.theme.NotoSerifBengaliFamily
import com.example.ui.theme.PureBlack
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StudioApp(viewModel: StudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.onAudioPicked(uri)
        }
    }

    val openAudioPicker = {
        audioPickerLauncher.launch(arrayOf("audio/*"))
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    if (state.isFullscreenPreview) {
        FullscreenPreviewOverlay(
            currentTimeMs = state.currentTimeMs,
            totalDurationMs = state.totalDurationMs,
            isPlaying = state.isPlaying,
            lines = state.lines,
            style = state.style,
            onTogglePlay = viewModel::togglePlayPause,
            onRestart = viewModel::restart,
            onExit = { viewModel.setFullscreenPreview(false) }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            containerColor = StudioBackground,
            contentWindowInsets = WindowInsets.statusBars,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(
                        containerColor = StudioSurface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = state.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = NeonGreenContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = StudioSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        StudioTab.entries.forEach { tab ->
                            val selected = state.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = NeonGreenContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    StudioTopBar(
                        audioTrack = state.audioTrack,
                        onUploadMusic = openAudioPicker,
                        onRemoveMusic = viewModel::removeAudioTrack
                    )

                    if (isWideScreen) {
                        // Tablet / Expanded canonical split: 9:16 stage on left, inspector panel on right
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.45f)
                                    .fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LyricCanvas9x16(
                                    currentTimeMs = state.currentTimeMs,
                                    lines = state.lines,
                                    style = state.style,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { viewModel.setFullscreenPreview(true) }
                                )
                                TransportBar(
                                    currentTimeMs = state.currentTimeMs,
                                    totalDurationMs = state.totalDurationMs,
                                    isPlaying = state.isPlaying,
                                    onTogglePlay = viewModel::togglePlayPause,
                                    onRestart = viewModel::restart,
                                    onSeek = viewModel::seekTo,
                                    onOpenFullscreen = { viewModel.setFullscreenPreview(true) },
                                    onJumpPowerPhrase = viewModel::jumpToPowerPhrase,
                                    highlightPhrase = state.style.highlightPhrase
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(0.55f)
                                    .fillMaxHeight()
                            ) {
                                when (state.selectedTab) {
                                    StudioTab.PREVIEW, StudioTab.LYRICS -> LyricsTabScreen(
                                        lines = state.lines,
                                        activeLineIndex = state.activeLineIndex,
                                        syncCursorIndex = state.syncCursorIndex,
                                        currentTimeMs = state.currentTimeMs,
                                        isPlaying = state.isPlaying,
                                        style = state.style,
                                        selectedLineIdForEdit = state.selectedLineIdForEdit,
                                        onTogglePlay = viewModel::togglePlayPause,
                                        onJumpToLine = viewModel::jumpToLine,
                                        onStampLine = viewModel::stampLineStartAtCurrent,
                                        onStampNext = viewModel::stampNextLineInSync,
                                        onResetSyncCursor = viewModel::resetSyncCursor,
                                        onNudgeStart = viewModel::nudgeLineStart,
                                        onNudgeEnd = viewModel::nudgeLineEnd,
                                        onAutoDistribute = viewModel::autoDistributeTimings,
                                        onOpenEditor = viewModel::openLineEditor,
                                        onSaveLineText = viewModel::updateLineText
                                    )
                                    StudioTab.STYLE -> StyleTabScreen(
                                        style = state.style,
                                        lines = state.lines,
                                        currentTimeMs = state.currentTimeMs,
                                        showInlineMiniPreview = false,
                                        onFontOptionChange = viewModel::setFontOption,
                                        onFontSizeChange = viewModel::setFontSizeSp,
                                        onTextColorChange = viewModel::setTextColor,
                                        onGlowColorChange = viewModel::setGlowColor,
                                        onGlowIntensityChange = viewModel::setGlowIntensity,
                                        onAnimationSpeedChange = viewModel::setAnimationSpeed,
                                        onZoomIntensityChange = viewModel::setZoomIntensity,
                                        onHighlightEnabledChange = viewModel::setHighlightEnabled,
                                        onHighlightPhraseChange = viewModel::setHighlightPhrase,
                                        onHighlightBoostChange = viewModel::setHighlightBoost,
                                        onJumpPowerPhrase = viewModel::jumpToPowerPhrase
                                    )
                                    StudioTab.EXPORT -> ExportTabScreen(
                                        exportState = state.exportState,
                                        audioTrack = state.audioTrack,
                                        totalDurationMs = state.totalDurationMs,
                                        lineCount = state.lines.size,
                                        onUploadMusic = openAudioPicker,
                                        onTrimEnabledChange = viewModel::setTrimEnabled,
                                        onTrimRangeChange = viewModel::setTrimRange,
                                        onStartExport = viewModel::startExport,
                                        onCancelExport = viewModel::cancelExport
                                    )
                                }
                            }
                        }
                    } else {
                        // Portrait Handheld Studio Flow
                        when (state.selectedTab) {
                            StudioTab.PREVIEW -> PreviewTabContent(
                                state = state,
                                onTogglePlay = viewModel::togglePlayPause,
                                onRestart = viewModel::restart,
                                onSeek = viewModel::seekTo,
                                onOpenFullscreen = { viewModel.setFullscreenPreview(true) },
                                onJumpPowerPhrase = viewModel::jumpToPowerPhrase,
                                onOpenLyricsTab = { viewModel.selectTab(StudioTab.LYRICS) }
                            )
                            StudioTab.LYRICS -> LyricsTabScreen(
                                lines = state.lines,
                                activeLineIndex = state.activeLineIndex,
                                syncCursorIndex = state.syncCursorIndex,
                                currentTimeMs = state.currentTimeMs,
                                isPlaying = state.isPlaying,
                                style = state.style,
                                selectedLineIdForEdit = state.selectedLineIdForEdit,
                                onTogglePlay = viewModel::togglePlayPause,
                                onJumpToLine = viewModel::jumpToLine,
                                onStampLine = viewModel::stampLineStartAtCurrent,
                                onStampNext = viewModel::stampNextLineInSync,
                                onResetSyncCursor = viewModel::resetSyncCursor,
                                onNudgeStart = viewModel::nudgeLineStart,
                                onNudgeEnd = viewModel::nudgeLineEnd,
                                onAutoDistribute = viewModel::autoDistributeTimings,
                                onOpenEditor = viewModel::openLineEditor,
                                onSaveLineText = viewModel::updateLineText
                            )
                            StudioTab.STYLE -> StyleTabScreen(
                                style = state.style,
                                lines = state.lines,
                                currentTimeMs = state.currentTimeMs,
                                showInlineMiniPreview = true,
                                onFontOptionChange = viewModel::setFontOption,
                                onFontSizeChange = viewModel::setFontSizeSp,
                                onTextColorChange = viewModel::setTextColor,
                                onGlowColorChange = viewModel::setGlowColor,
                                onGlowIntensityChange = viewModel::setGlowIntensity,
                                onAnimationSpeedChange = viewModel::setAnimationSpeed,
                                onZoomIntensityChange = viewModel::setZoomIntensity,
                                onHighlightEnabledChange = viewModel::setHighlightEnabled,
                                onHighlightPhraseChange = viewModel::setHighlightPhrase,
                                onHighlightBoostChange = viewModel::setHighlightBoost,
                                onJumpPowerPhrase = viewModel::jumpToPowerPhrase
                            )
                            StudioTab.EXPORT -> ExportTabScreen(
                                exportState = state.exportState,
                                audioTrack = state.audioTrack,
                                totalDurationMs = state.totalDurationMs,
                                lineCount = state.lines.size,
                                onUploadMusic = openAudioPicker,
                                onTrimEnabledChange = viewModel::setTrimEnabled,
                                onTrimRangeChange = viewModel::setTrimRange,
                                onStartExport = viewModel::startExport,
                                onCancelExport = viewModel::cancelExport
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTabContent(
    state: StudioUiState,
    onTogglePlay: () -> Unit,
    onRestart: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenFullscreen: () -> Unit,
    onJumpPowerPhrase: () -> Unit,
    onOpenLyricsTab: () -> Unit
) {
    val activeLine = state.lines.getOrNull(state.activeLineIndex)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Focal 9:16 pure black canvas stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            LyricCanvas9x16(
                currentTimeMs = state.currentTimeMs,
                lines = state.lines,
                style = state.style,
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onOpenFullscreen)
            )
        }

        // Subtle live active line status strip (tap to jump straight to timing editor)
        Surface(
            onClick = onOpenLyricsTab,
            color = StudioSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_line_pill")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (state.activeLineIndex >= 0) {
                        "#${state.activeLineIndex + 1}/${state.lines.size}"
                    } else {
                        "GAP"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonGreen
                )
                Text(
                    text = activeLine?.text ?: "Tap Play to preview synchronized lyrics",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = NotoSerifBengaliFamily
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "SYNC",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextSecondary
                )
            }
        }

        TransportBar(
            currentTimeMs = state.currentTimeMs,
            totalDurationMs = state.totalDurationMs,
            isPlaying = state.isPlaying,
            onTogglePlay = onTogglePlay,
            onRestart = onRestart,
            onSeek = onSeek,
            onOpenFullscreen = onOpenFullscreen,
            onJumpPowerPhrase = onJumpPowerPhrase,
            highlightPhrase = state.style.highlightPhrase
        )
    }
}

@Composable
private fun StudioTopBar(
    audioTrack: AudioTrackInfo?,
    onUploadMusic: () -> Unit,
    onRemoveMusic: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(NeonGreen)
            )
            Column {
                Text(
                    text = "Bangla Lyric Studio",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "9:16 • 1080×1920 • #000000",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        if (audioTrack == null) {
            Surface(
                onClick = onUploadMusic,
                color = NeonGreenContainer,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("upload_music_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = NeonGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Music",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonGreen
                    )
                }
            }
        } else {
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .testTag("audio_loaded_chip")
            ) {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onUploadMusic)
                        .padding(start = 10.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = NeonGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = audioTrack.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(84.dp)
                    )
                    IconButton(
                        onClick = onRemoveMusic,
                        modifier = Modifier.testTag("remove_music_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove audio track",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: StudioTab, selected: Boolean) = when (tab) {
    StudioTab.PREVIEW -> if (selected) Icons.Rounded.Movie else Icons.Outlined.Movie
    StudioTab.LYRICS -> if (selected) Icons.Rounded.FormatAlignCenter else Icons.Outlined.FormatAlignCenter
    StudioTab.STYLE -> if (selected) Icons.Rounded.Palette else Icons.Outlined.Palette
    StudioTab.EXPORT -> if (selected) Icons.Rounded.FileDownload else Icons.Outlined.FileDownload
}

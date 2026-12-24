package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import com.example.model.formatTimeMs
import com.example.render.LyricFrameRenderer
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.PureBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface

/**
 * Software-backed Canvas View that invokes LyricFrameRenderer directly so
 * Gaussian BlurMaskFilter neon glow & HarfBuzz Bengali shaping match the
 * 1080x1920 MP4 export pixel-for-pixel.
 */
private class LyricStageView(context: Context) : View(context) {
    private val renderer = LyricFrameRenderer(context)

    var currentTimeMs: Long = 0L
    var lines: List<LyricLine> = emptyList()
    var style: LyricStyleConfig = LyricStyleConfig()

    init {
        // Software layer guarantees identical BlurMaskFilter rendering on all GPUs & emulators
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        setBackgroundColor(android.graphics.Color.BLACK)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        renderer.drawFrame(
            canvas = canvas,
            width = width,
            height = height,
            currentMs = currentTimeMs,
            lines = lines,
            style = style
        )
    }
}

@Composable
fun LyricCanvas9x16(
    currentTimeMs: Long,
    lines: List<LyricLine>,
    style: LyricStyleConfig,
    modifier: Modifier = Modifier,
    showFrameBorder: Boolean = true
) {
    val shape = RoundedCornerShape(if (showFrameBorder) 14.dp else 0.dp)
    Box(
        modifier = modifier
            .aspectRatio(9f / 16f)
            .clip(shape)
            .background(PureBlack)
            .then(
                if (showFrameBorder) {
                    Modifier.border(1.dp, StudioBorder, shape)
                } else {
                    Modifier
                }
            )
            .testTag("lyric_canvas_9x16")
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx -> LyricStageView(ctx) },
            update = { view ->
                view.currentTimeMs = currentTimeMs
                view.lines = lines
                view.style = style
                view.invalidate()
            }
        )
    }
}

/**
 * Pure minimal fullscreen 9:16 preview showing ONLY Bengali lyrics on pure black (#000000).
 * Tap anywhere to reveal/hide playback controls.
 */
@Composable
fun FullscreenPreviewOverlay(
    currentTimeMs: Long,
    totalDurationMs: Long,
    isPlaying: Boolean,
    lines: List<LyricLine>,
    style: LyricStyleConfig,
    onTogglePlay: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit
) {
    BackHandler { onExit() }
    var controlsVisible by remember { mutableStateOf(true) }
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                controlsVisible = !controlsVisible
            }
            .testTag("fullscreen_preview_root"),
        contentAlignment = Alignment.Center
    ) {
        // Pure full-bleed 9:16 lyric frame (zero overlays when controls are hidden)
        LyricCanvas9x16(
            currentTimeMs = currentTimeMs,
            lines = lines,
            style = style,
            showFrameBorder = false,
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = StudioSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = "${formatTimeMs(currentTimeMs)} / ${formatTimeMs(totalDurationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonGreen,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                IconButton(
                    onClick = onExit,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(StudioSurface.copy(alpha = 0.85f))
                        .testTag("exit_fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit fullscreen preview",
                        tint = Color.White
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = StudioSurface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onRestart,
                        modifier = Modifier.testTag("fullscreen_restart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay,
                            contentDescription = "Restart",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NeonGreen)
                            .testTag("fullscreen_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = PureBlack,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

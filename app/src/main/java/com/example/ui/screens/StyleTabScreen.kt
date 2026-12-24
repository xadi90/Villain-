package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LyricFontOption
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import com.example.model.StylePresets
import com.example.ui.components.LyricCanvas9x16
import com.example.ui.theme.HindSiliguriFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenContainer
import com.example.ui.theme.NotoSerifBengaliFamily
import com.example.ui.theme.PureBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun StyleTabScreen(
    style: LyricStyleConfig,
    lines: List<LyricLine>,
    currentTimeMs: Long,
    showInlineMiniPreview: Boolean,
    onFontOptionChange: (LyricFontOption) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onTextColorChange: (Int) -> Unit,
    onGlowColorChange: (Int) -> Unit,
    onGlowIntensityChange: (Float) -> Unit,
    onAnimationSpeedChange: (Float) -> Unit,
    onZoomIntensityChange: (Float) -> Unit,
    onHighlightEnabledChange: (Boolean) -> Unit,
    onHighlightPhraseChange: (String) -> Unit,
    onHighlightBoostChange: (Float) -> Unit,
    onJumpPowerPhrase: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Optional compact pinned 9:16 live preview on portrait phones so sliders update visibly in real time
        if (showInlineMiniPreview) {
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LyricCanvas9x16(
                        currentTimeMs = currentTimeMs,
                        lines = lines,
                        style = style,
                        modifier = Modifier.height(142.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "PURE BLACK STAGE",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonGreen
                        )
                        Text(
                            text = "#000000 background • Only Bengali lyrics rendered in 1080×1920 output.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Surface(
                            onClick = onJumpPowerPhrase,
                            color = NeonGreenContainer,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("style_preview_villain_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = NeonGreen,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Preview Highlight",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonGreen
                                )
                            }
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("style_controls_list"),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Typography Card
            item {
                StyleSectionCard(title = "Bengali Typography") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LyricFontOption.entries.forEach { option ->
                            val selected = style.fontOption == option
                            Surface(
                                onClick = { onFontOptionChange(option) },
                                color = if (selected) NeonGreenContainer else StudioSurfaceHigh,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) NeonGreen else StudioBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("font_option_${option.name.lowercase()}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "আমি ভিলেন",
                                        fontFamily = if (option == LyricFontOption.NOTO_SERIF_BENGALI) {
                                            NotoSerifBengaliFamily
                                        } else {
                                            HindSiliguriFamily
                                        },
                                        fontSize = 18.sp,
                                        color = if (selected) NeonGreen else TextPrimary
                                    )
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) TextPrimary else TextSecondary
                                    )
                                    Text(
                                        text = option.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LabeledSlider(
                        label = "Font Size",
                        valueLabel = "${style.fontSizeSp.roundToInt()} sp",
                        value = style.fontSizeSp,
                        valueRange = 28f..78f,
                        onValueChange = onFontSizeChange,
                        testTag = "font_size_slider"
                    )
                }
            }

            // Color & Neon Glow Card
            item {
                StyleSectionCard(title = "Text Color & Neon Glow") {
                    Text(
                        text = "TEXT COLOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    ColorSwatchRow(
                        colors = StylePresets.textColors,
                        selectedArgb = style.textColorArgb,
                        onSelect = onTextColorChange,
                        tagPrefix = "text_color"
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "NEON GLOW COLOR",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    ColorSwatchRow(
                        colors = StylePresets.glowColors,
                        selectedArgb = style.glowColorArgb,
                        onSelect = onGlowColorChange,
                        tagPrefix = "glow_color"
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    LabeledSlider(
                        label = "Glow Intensity",
                        valueLabel = "${(style.glowIntensity * 100).roundToInt()}%",
                        value = style.glowIntensity,
                        valueRange = 0f..1f,
                        onValueChange = onGlowIntensityChange,
                        testTag = "glow_intensity_slider"
                    )
                }
            }

            // Motion & Transitions Card
            item {
                StyleSectionCard(title = "Cinematic Motion") {
                    LabeledSlider(
                        label = "Animation Speed",
                        valueLabel = String.format(java.util.Locale.US, "%.1f×", style.animationSpeed),
                        value = style.animationSpeed,
                        valueRange = 0.4f..2.2f,
                        onValueChange = onAnimationSpeedChange,
                        testTag = "animation_speed_slider"
                    )
                    LabeledSlider(
                        label = "Zoom Breathing",
                        valueLabel = "${(style.zoomIntensity * 100).roundToInt()}%",
                        value = style.zoomIntensity,
                        valueRange = 0f..1.5f,
                        onValueChange = onZoomIntensityChange,
                        testTag = "zoom_intensity_slider"
                    )
                }
            }

            // Power Phrase Highlight Card ("আমি ভিলেন")
            item {
                StyleSectionCard(title = "Power Phrase Highlight") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Glowing Aura Pulse",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Surges glow and scale whenever this phrase appears",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = style.highlightEnabled,
                            onCheckedChange = onHighlightEnabledChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureBlack,
                                checkedTrackColor = NeonGreen,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = StudioSurfaceHighest
                            ),
                            modifier = Modifier.testTag("highlight_toggle_switch")
                        )
                    }

                    OutlinedTextField(
                        value = style.highlightPhrase,
                        onValueChange = onHighlightPhraseChange,
                        label = { Text("Highlighted Phrase") },
                        singleLine = true,
                        enabled = style.highlightEnabled,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = HindSiliguriFamily,
                            fontSize = 16.sp,
                            color = TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonGreen,
                            unfocusedBorderColor = StudioBorderStrong,
                            focusedLabelColor = NeonGreen,
                            unfocusedLabelColor = TextSecondary,
                            cursorColor = NeonGreen
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("highlight_phrase_input")
                    )

                    if (style.highlightEnabled) {
                        LabeledSlider(
                            label = "Power Glow Boost",
                            valueLabel = "${(style.highlightBoost * 100).roundToInt()}%",
                            value = style.highlightBoost,
                            valueRange = 0.3f..1.5f,
                            onValueChange = onHighlightBoostChange,
                            testTag = "highlight_boost_slider"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = NeonGreen
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = NeonGreen,
                activeTrackColor = NeonGreen,
                inactiveTrackColor = StudioSurfaceHighest
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
private fun ColorSwatchRow(
    colors: List<Pair<String, Int>>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    tagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        colors.forEachIndexed { index, (name, argb) ->
            val selected = argb == selectedArgb
            val swatchColor = Color(argb)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) NeonGreen else StudioBorderStrong,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
                    .testTag("${tagPrefix}_$index")
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(swatchColor),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        val isBright = (0.299 * swatchColor.red + 0.587 * swatchColor.green + 0.114 * swatchColor.blue) > 0.55
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected $name",
                            tint = if (isBright) PureBlack else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.width(2.dp))
}

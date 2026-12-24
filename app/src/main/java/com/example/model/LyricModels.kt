package com.example.model

import androidx.compose.runtime.Immutable

@Immutable
data class LyricLine(
    val id: Int,
    val text: String,
    val startMs: Long,
    val endMs: Long
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(100L)
}

enum class LyricFontOption(val label: String, val subtitle: String) {
    NOTO_SERIF_BENGALI("Noto Serif Bengali", "Poetic & Dramatic"),
    HIND_SILIGURI("Hind Siliguri", "Clean & Modern")
}

@Immutable
data class LyricStyleConfig(
    val fontOption: LyricFontOption = LyricFontOption.NOTO_SERIF_BENGALI,
    val fontSizeSp: Float = 52f,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val glowColorArgb: Int = 0xFF00FF66.toInt(),
    val glowIntensity: Float = 0.72f,
    val animationSpeed: Float = 1.0f,
    val zoomIntensity: Float = 0.70f,
    val highlightPhrase: String = "আমি ভিলেন",
    val highlightEnabled: Boolean = true,
    val highlightBoost: Float = 1.0f
)

@Immutable
data class AudioTrackInfo(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val mimeType: String
)

enum class ExportStage {
    IDLE,
    PREPARING,
    RENDERING_FRAMES,
    MUXING_AUDIO,
    SAVING_GALLERY,
    COMPLETED,
    FAILED,
    CANCELLED
}

@Immutable
data class ExportState(
    val stage: ExportStage = ExportStage.IDLE,
    val progress: Float = 0f,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val statusMessage: String = "",
    val outputUriString: String? = null,
    val outputDisplayName: String? = null,
    val errorMessage: String? = null,
    val trimEnabled: Boolean = false,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L
) {
    val isRunning: Boolean
        get() = stage == ExportStage.PREPARING ||
            stage == ExportStage.RENDERING_FRAMES ||
            stage == ExportStage.MUXING_AUDIO ||
            stage == ExportStage.SAVING_GALLERY
}

enum class StudioTab(val label: String) {
    PREVIEW("Preview"),
    LYRICS("Lyrics"),
    STYLE("Style"),
    EXPORT("Export")
}

object DefaultLyrics {
    val exactLines: List<String> = listOf(
        "মহো-মায়ায় কী আসে যায়?",
        "দেখেছি অনেক আপন নেয়নি খোঁজ",
        "তোমরা যাকে \"কষ্ট\" বলো",
        "আমি বলি, \"সব হারানো নিঃস্ব কারো",
        "গায়ের শেষ টুকরো চাদর\"",
        "এ পৃথিবীটাই অনেক রঙিন",
        "যদি থাকে রঙিন একটা",
        "স্বপ্ন মাখা অক্ষত দু'টি চোখ",
        "স্বপ্ন কবে হারিয়ে গেছে",
        "রক্তে আমার মিশে গেছে",
        "কালো কালো আঘাতের কণা",
        "দুঃখ দিয়েই আকাশ আমার",
        "করেছি আমি শত রঙে রঙিন",
        "আমি পান করি",
        "এ ভাঙা স্বরে গান করি",
        "আমাকে কষ্ট দিলে কোনো পাপ হয় না",
        "আমি ভিলেন",
        "এই আমি পান করি",
        "এ ভাঙা স্বরে গান করি",
        "আমাকে কষ্ট দিলে কোনো পাপ হয় না",
        "আমি ভিলেন",
        "এই আমি পান করি",
        "এ ভাঙা স্বরে গান করি",
        "আমার স্বপ্নের নেই কোনো ছায়া",
        "কারণ আমি ভিলেন",
        "আমি পান করি",
        "এ ভাঙা স্বরে গান করি",
        "আমাকে কষ্ট দিলে কোনো পাপ হয় না",
        "আমি ভিলেন"
    )

    const val DEFAULT_HIGHLIGHT_PHRASE = "আমি ভিলেন"
    const val DEFAULT_TOTAL_DURATION_MS = 96_000L

    fun createTimedLines(totalDurationMs: Long = DEFAULT_TOTAL_DURATION_MS): List<LyricLine> {
        val safeTotal = totalDurationMs.coerceAtLeast(exactLines.size * 1200L)
        // Slightly weight longer poetic lines & dramatic chorus punch lines
        val weights = exactLines.map { line ->
            when {
                line == DEFAULT_HIGHLIGHT_PHRASE -> 1.15
                line.length >= 28 -> 1.35
                line.length >= 20 -> 1.15
                else -> 0.90
            }
        }
        val totalWeight = weights.sum()
        var cursor = 0.0
        return exactLines.mapIndexed { idx, text ->
            val share = (weights[idx] / totalWeight) * safeTotal
            val start = cursor.toLong()
            val end = if (idx == exactLines.lastIndex) safeTotal else (cursor + share).toLong()
            cursor += share
            LyricLine(
                id = idx,
                text = text,
                startMs = start,
                endMs = end.coerceAtLeast(start + 600L)
            )
        }
    }

    fun redistribute(lines: List<LyricLine>, totalDurationMs: Long): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        val safeTotal = totalDurationMs.coerceAtLeast(lines.size * 900L)
        val step = safeTotal.toDouble() / lines.size
        return lines.mapIndexed { idx, line ->
            val start = (idx * step).toLong()
            val end = if (idx == lines.lastIndex) safeTotal else ((idx + 1) * step).toLong()
            line.copy(startMs = start, endMs = end.coerceAtLeast(start + 500L))
        }
    }
}

object StylePresets {
    val textColors: List<Pair<String, Int>> = listOf(
        "Pure White" to 0xFFFFFFFF.toInt(),
        "Soft Mint" to 0xFFDCFFE8.toInt(),
        "Warm Ivory" to 0xFFFFF8E8.toInt(),
        "Ice Cyan" to 0xFFE2F7FF.toInt(),
        "Neon Green" to 0xFF00FF66.toInt(),
        "Pale Rose" to 0xFFFFE4EA.toInt()
    )

    val glowColors: List<Pair<String, Int>> = listOf(
        "Neon Green" to 0xFF00FF66.toInt(),
        "Emerald" to 0xFF00E59B.toInt(),
        "Electric Cyan" to 0xFF00D4FF.toInt(),
        "Pure White" to 0xFFFFFFFF.toInt(),
        "Amber Gold" to 0xFFFFB800.toInt(),
        "Crimson" to 0xFFFF2E4D.toInt()
    )
}

fun formatTimeMs(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (clamped % 1000L) / 100L
    return String.format(java.util.Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
}

fun formatTimeShort(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    val totalSeconds = clamped / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
}

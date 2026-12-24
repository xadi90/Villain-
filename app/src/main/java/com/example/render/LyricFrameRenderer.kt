package com.example.render

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.LyricFontOption
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared pixel-accurate rendering engine used identically by BOTH
 * the live Jetpack Compose 9:16 preview AND the 1080x1920 H.264 MP4 exporter.
 *
 * Strictly minimal visual contract:
 * - Pure black (#000000) background
 * - Only centered Bengali lyrics text
 * - Full HarfBuzz Indic shaping via StaticLayout + bundled Bengali Typefaces
 * - Multi-pass neon glow + cinematic fade-in/out + subtle zoom-in/out
 * - Powerful pulsing highlight on the power phrase ("আমি ভিলেন")
 */
class LyricFrameRenderer(private val context: Context) {

    private var notoSerifTypeface: Typeface? = null
    private var hindSiliguriTypeface: Typeface? = null

    private val glowOuterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val glowMidPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val glowTightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val corePaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    fun typefaceFor(option: LyricFontOption): Typeface {
        return when (option) {
            LyricFontOption.NOTO_SERIF_BENGALI -> {
                notoSerifTypeface ?: ResourcesCompat.getFont(context, R.font.noto_serif_bengali)
                    ?.also { notoSerifTypeface = it }
                    ?: Typeface.SERIF
            }
            LyricFontOption.HIND_SILIGURI -> {
                hindSiliguriTypeface ?: ResourcesCompat.getFont(context, R.font.hind_siliguri)
                    ?.also { hindSiliguriTypeface = it }
                    ?: Typeface.SANS_SERIF
            }
        }
    }

    /**
     * Draw a single cinematic frame onto [canvas] of size [width] x [height].
     * Uses normalized 1080px reference coordinates so preview and 1080x1920 export match identically.
     */
    fun drawFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        currentMs: Long,
        lines: List<LyricLine>,
        style: LyricStyleConfig
    ) {
        // Strictly pure black background (#000000) — nothing else.
        canvas.drawColor(Color.BLACK)

        if (width <= 0 || height <= 0 || lines.isEmpty()) return

        val activeLine = findActiveLine(currentMs, lines) ?: return
        val durationMs = activeLine.durationMs.toFloat().coerceAtLeast(300f)
        val elapsedMs = (currentMs - activeLine.startMs).coerceIn(0L, activeLine.durationMs).toFloat()
        val progress = (elapsedMs / durationMs).coerceIn(0f, 1f)

        val speed = style.animationSpeed.coerceIn(0.4f, 2.2f)
        // Compute smooth fade-in and fade-out durations relative to animationSpeed
        val fadeInMs = (650f / speed).coerceAtMost(durationMs * 0.42f).coerceAtLeast(90f)
        val fadeOutMs = (650f / speed).coerceAtMost(durationMs * 0.42f).coerceAtLeast(90f)

        val fadeInAlpha = smoothStep((elapsedMs / fadeInMs).coerceIn(0f, 1f))
        val fadeOutAlpha = smoothStep(((durationMs - elapsedMs) / fadeOutMs).coerceIn(0f, 1f))
        val masterAlpha = (fadeInAlpha * fadeOutAlpha).coerceIn(0f, 1f)

        if (masterAlpha <= 0.005f) return

        val phrase = style.highlightPhrase.trim()
        val highlightRanges = if (style.highlightEnabled && phrase.isNotEmpty()) {
            findOccurrences(activeLine.text, phrase)
        } else {
            emptyList()
        }
        val hasHighlight = highlightRanges.isNotEmpty()
        val isStandaloneHighlight = hasHighlight && activeLine.text.trim() == phrase

        // Subtle cinematic zoom-in & zoom-out animation
        val zoomAmt = style.zoomIntensity.coerceIn(0f, 1.5f)
        val baseZoomRange = if (isStandaloneHighlight) 0.13f * zoomAmt else 0.085f * zoomAmt
        val zoomCurve = if (progress < 0.72f) {
            val t = easeOutCubic(progress / 0.72f)
            (1f - baseZoomRange * 0.65f) + t * (baseZoomRange * 1.15f)
        } else {
            val t = easeInOutSine((progress - 0.72f) / 0.28f)
            (1f + baseZoomRange * 0.50f) - t * (baseZoomRange * 0.35f)
        }

        // Dynamic pulse wave for the highlighted power phrase ("আমি ভিলেন")
        val timeSec = currentMs / 1000.0
        val pulseFreq = 1.65 * speed.coerceAtLeast(0.7f)
        val pulseWave = ((sin(timeSec * 2.0 * PI * pulseFreq) + 1.0) * 0.5).toFloat() // 0..1
        val highlightPulseScale = if (isStandaloneHighlight && hasHighlight) {
            1f + (0.042f * pulseWave * style.highlightBoost.coerceIn(0.3f, 1.5f))
        } else {
            1f
        }
        val finalScale = zoomCurve * highlightPulseScale

        val refScale = width / 1080f
        // Map user fontSizeSp (28..78) directly into 1080px cinematic portrait scale
        val textSizePx = style.fontSizeSp * 1.48f * refScale * (if (isStandaloneHighlight) 1.12f else 1.0f)
        val horizontalMargin = (width * 0.10f).roundToInt()
        val maxTextWidth = (width - horizontalMargin * 2).coerceAtLeast(16)

        val typeface = typefaceFor(style.fontOption)
        val lineSpacingMult = 1.38f

        val baseGlowStrength = style.glowIntensity.coerceIn(0f, 1f)
        val highlightBoost = style.highlightBoost.coerceIn(0.3f, 1.5f)
        val glowColor = style.glowColorArgb
        val textColor = style.textColorArgb

        // Helper to configure a paint identically for StaticLayout alignment matching
        fun configurePaint(paint: TextPaint, color: Int, blurRadiusPx: Float, fakeBold: Boolean) {
            paint.reset()
            paint.isAntiAlias = true
            paint.isSubpixelText = true
            paint.isLinearText = true
            paint.typeface = typeface
            paint.textSize = textSizePx
            paint.color = color
            paint.isFakeBoldText = fakeBold
            paint.letterSpacing = if (style.fontOption == LyricFontOption.NOTO_SERIF_BENGALI) 0.01f else 0.015f
            paint.maskFilter = if (blurRadiusPx >= 0.6f) {
                BlurMaskFilter(blurRadiusPx, BlurMaskFilter.Blur.NORMAL)
            } else {
                null
            }
        }

        // Pre-build normal & highlight-only spannables keeping FULL text so HarfBuzz shaping is identical
        val coreSpannable = SpannableString(activeLine.text)
        val highlightOnlySpannable = SpannableString(activeLine.text)
        val brightHighlightCoreColor = blendColors(Color.WHITE, glowColor, 0.32f)

        if (hasHighlight) {
            coreSpannable.setSpan(
                ForegroundColorSpan(withAlpha(textColor, masterAlpha)),
                0,
                activeLine.text.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            highlightOnlySpannable.setSpan(
                ForegroundColorSpan(Color.TRANSPARENT),
                0,
                activeLine.text.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            val pulseCoreMix = blendColors(brightHighlightCoreColor, glowColor, pulseWave * 0.45f)
            highlightRanges.forEach { (start, end) ->
                coreSpannable.setSpan(
                    ForegroundColorSpan(withAlpha(pulseCoreMix, masterAlpha)),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                highlightOnlySpannable.setSpan(
                    ForegroundColorSpan(Color.WHITE), // overwritten per pass via paint color override below
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        val cx = width / 2f
        val cy = height / 2f

        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(finalScale, finalScale)

        // PASS 1 & 2: Subtle ambient neon glow for the full lyric line
        if (baseGlowStrength > 0.02f) {
            val outerBlur = (34f * refScale * (0.4f + baseGlowStrength * 0.8f)).coerceAtLeast(1f)
            val outerAlpha = (masterAlpha * baseGlowStrength * 0.42f).coerceIn(0f, 1f)
            configurePaint(glowOuterPaint, withAlpha(glowColor, outerAlpha), outerBlur, fakeBold = isStandaloneHighlight)
            val outerLayout = buildLayout(activeLine.text, glowOuterPaint, maxTextWidth, lineSpacingMult)
            drawCenteredLayout(canvas, outerLayout)

            val tightBlur = (13f * refScale * (0.4f + baseGlowStrength * 0.7f)).coerceAtLeast(1f)
            val tightAlpha = (masterAlpha * baseGlowStrength * 0.65f).coerceIn(0f, 1f)
            configurePaint(glowTightPaint, withAlpha(glowColor, tightAlpha), tightBlur, fakeBold = isStandaloneHighlight)
            val tightLayout = buildLayout(activeLine.text, glowTightPaint, maxTextWidth, lineSpacingMult)
            drawCenteredLayout(canvas, tightLayout)
        }

        // PASS 3: Powerful pulsing multi-layer aura strictly on the highlighted phrase ("আমি ভিলেন")
        if (hasHighlight) {
            val power = (0.65f + 0.55f * pulseWave) * highlightBoost
            val auraOuterBlur = (58f * refScale * power).coerceAtLeast(1.5f)
            val auraMidBlur = (26f * refScale * power).coerceAtLeast(1f)
            val auraTightBlur = (10f * refScale * power).coerceAtLeast(0.8f)

            val hlOuter = buildHighlightMaskText(
                text = activeLine.text,
                ranges = highlightRanges,
                highlightColor = withAlpha(glowColor, (masterAlpha * (0.62f + 0.25f * pulseWave) * highlightBoost.coerceAtMost(1.2f)).coerceIn(0f, 1f))
            )
            configurePaint(glowOuterPaint, Color.TRANSPARENT, auraOuterBlur, fakeBold = true)
            drawCenteredLayout(canvas, buildLayout(hlOuter, glowOuterPaint, maxTextWidth, lineSpacingMult))

            val hlMid = buildHighlightMaskText(
                text = activeLine.text,
                ranges = highlightRanges,
                highlightColor = withAlpha(glowColor, (masterAlpha * (0.80f + 0.20f * pulseWave)).coerceIn(0f, 1f))
            )
            configurePaint(glowMidPaint, Color.TRANSPARENT, auraMidBlur, fakeBold = true)
            drawCenteredLayout(canvas, buildLayout(hlMid, glowMidPaint, maxTextWidth, lineSpacingMult))

            val hlTight = buildHighlightMaskText(
                text = activeLine.text,
                ranges = highlightRanges,
                highlightColor = withAlpha(blendColors(glowColor, Color.WHITE, 0.35f), (masterAlpha * 0.95f).coerceIn(0f, 1f))
            )
            configurePaint(glowTightPaint, Color.TRANSPARENT, auraTightBlur, fakeBold = true)
            drawCenteredLayout(canvas, buildLayout(hlTight, glowTightPaint, maxTextWidth, lineSpacingMult))
        }

        // PASS 4: Razor-sharp legible core text pass
        configurePaint(corePaint, withAlpha(textColor, masterAlpha), 0f, fakeBold = isStandaloneHighlight)
        val coreSource: CharSequence = if (hasHighlight) coreSpannable else activeLine.text
        val coreLayout = buildLayout(coreSource, corePaint, maxTextWidth, lineSpacingMult)
        drawCenteredLayout(canvas, coreLayout)

        canvas.restore()
    }

    private fun buildHighlightMaskText(
        text: String,
        ranges: List<Pair<Int, Int>>,
        highlightColor: Int
    ): SpannableString {
        return SpannableString(text).apply {
            setSpan(
                ForegroundColorSpan(Color.TRANSPARENT),
                0,
                text.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            ranges.forEach { (start, end) ->
                setSpan(
                    ForegroundColorSpan(highlightColor),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    private fun buildLayout(
        source: CharSequence,
        paint: TextPaint,
        maxWidth: Int,
        lineSpacingMult: Float
    ): StaticLayout {
        return StaticLayout.Builder
            .obtain(source, 0, source.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(true)
            .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
            .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
            .build()
    }

    private fun drawCenteredLayout(canvas: Canvas, layout: StaticLayout) {
        canvas.save()
        canvas.translate(-layout.width / 2f, -layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun findActiveLine(currentMs: Long, lines: List<LyricLine>): LyricLine? {
        for (line in lines) {
            if (currentMs in line.startMs..line.endMs) {
                return line
            }
        }
        return null
    }

    private fun findOccurrences(text: String, query: String): List<Pair<Int, Int>> {
        if (query.isEmpty()) return emptyList()
        val result = mutableListOf<Pair<Int, Int>>()
        var startIndex = 0
        while (startIndex < text.length) {
            val found = text.indexOf(query, startIndex)
            if (found < 0) break
            result.add(found to (found + query.length))
            startIndex = found + query.length
        }
        return result
    }

    private fun smoothStep(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun easeOutCubic(x: Float): Float {
        val t = 1f - x.coerceIn(0f, 1f)
        return 1f - t * t * t
    }

    private fun easeInOutSine(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return (-(kotlin.math.cos(PI * t) - 1.0) / 2.0).toFloat()
    }

    private fun withAlpha(color: Int, alphaFraction: Float): Int {
        val a = (Color.alpha(color) * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        return Color.argb(
            255,
            (Color.red(c1) * inv + Color.red(c2) * r).roundToInt().coerceIn(0, 255),
            (Color.green(c1) * inv + Color.green(c2) * r).roundToInt().coerceIn(0, 255),
            (Color.blue(c1) * inv + Color.blue(c2) * r).roundToInt().coerceIn(0, 255)
        )
    }
}

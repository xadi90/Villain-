package com.example.data

import android.content.Context
import com.example.model.AudioTrackInfo
import com.example.model.DefaultLyrics
import com.example.model.LyricFontOption
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class SavedProjectState(
    val lines: List<LyricLine>,
    val style: LyricStyleConfig,
    val audioTrack: AudioTrackInfo?
)

class ProjectStorage(private val context: Context) {
    private val projectFile: File
        get() = File(context.filesDir, "lyric_project_v1.json")

    fun save(
        lines: List<LyricLine>,
        style: LyricStyleConfig,
        audioTrack: AudioTrackInfo?
    ) {
        runCatching {
            val root = JSONObject().apply {
                put("lines", JSONArray().apply {
                    lines.forEach { line ->
                        put(JSONObject().apply {
                            put("id", line.id)
                            put("text", line.text)
                            put("startMs", line.startMs)
                            put("endMs", line.endMs)
                        })
                    }
                })
                put("style", JSONObject().apply {
                    put("fontOption", style.fontOption.name)
                    put("fontSizeSp", style.fontSizeSp.toDouble())
                    put("textColorArgb", style.textColorArgb)
                    put("glowColorArgb", style.glowColorArgb)
                    put("glowIntensity", style.glowIntensity.toDouble())
                    put("animationSpeed", style.animationSpeed.toDouble())
                    put("zoomIntensity", style.zoomIntensity.toDouble())
                    put("highlightPhrase", style.highlightPhrase)
                    put("highlightEnabled", style.highlightEnabled)
                    put("highlightBoost", style.highlightBoost.toDouble())
                })
                if (audioTrack != null) {
                    put("audio", JSONObject().apply {
                        put("uriString", audioTrack.uriString)
                        put("displayName", audioTrack.displayName)
                        put("durationMs", audioTrack.durationMs)
                        put("mimeType", audioTrack.mimeType)
                    })
                }
            }
            projectFile.writeText(root.toString())
        }
    }

    fun load(): SavedProjectState {
        return runCatching {
            if (!projectFile.exists()) {
                return SavedProjectState(
                    lines = DefaultLyrics.createTimedLines(),
                    style = LyricStyleConfig(),
                    audioTrack = null
                )
            }
            val root = JSONObject(projectFile.readText())
            val linesArray = root.optJSONArray("lines")
            val lines = if (linesArray != null && linesArray.length() > 0) {
                buildList {
                    for (i in 0 until linesArray.length()) {
                        val obj = linesArray.getJSONObject(i)
                        add(
                            LyricLine(
                                id = obj.optInt("id", i),
                                text = obj.optString("text", ""),
                                startMs = obj.optLong("startMs", 0L),
                                endMs = obj.optLong("endMs", 2500L)
                            )
                        )
                    }
                }.filter { it.text.isNotBlank() }
            } else {
                DefaultLyrics.createTimedLines()
            }

            val styleObj = root.optJSONObject("style")
            val style = if (styleObj != null) {
                val fontName = styleObj.optString("fontOption", LyricFontOption.NOTO_SERIF_BENGALI.name)
                val fontOption = LyricFontOption.entries.firstOrNull { it.name == fontName }
                    ?: LyricFontOption.NOTO_SERIF_BENGALI
                LyricStyleConfig(
                    fontOption = fontOption,
                    fontSizeSp = styleObj.optDouble("fontSizeSp", 52.0).toFloat(),
                    textColorArgb = styleObj.optInt("textColorArgb", 0xFFFFFFFF.toInt()),
                    glowColorArgb = styleObj.optInt("glowColorArgb", 0xFF00FF66.toInt()),
                    glowIntensity = styleObj.optDouble("glowIntensity", 0.72).toFloat(),
                    animationSpeed = styleObj.optDouble("animationSpeed", 1.0).toFloat(),
                    zoomIntensity = styleObj.optDouble("zoomIntensity", 0.70).toFloat(),
                    highlightPhrase = styleObj.optString("highlightPhrase", DefaultLyrics.DEFAULT_HIGHLIGHT_PHRASE),
                    highlightEnabled = styleObj.optBoolean("highlightEnabled", true),
                    highlightBoost = styleObj.optDouble("highlightBoost", 1.0).toFloat()
                )
            } else {
                LyricStyleConfig()
            }

            val audioObj = root.optJSONObject("audio")
            val audioTrack = if (audioObj != null) {
                val uri = audioObj.optString("uriString", "")
                if (uri.isNotBlank()) {
                    AudioTrackInfo(
                        uriString = uri,
                        displayName = audioObj.optString("displayName", "Audio Track"),
                        durationMs = audioObj.optLong("durationMs", DefaultLyrics.DEFAULT_TOTAL_DURATION_MS),
                        mimeType = audioObj.optString("mimeType", "audio/mpeg")
                    )
                } else {
                    null
                }
            } else {
                null
            }

            SavedProjectState(
                lines = lines.ifEmpty { DefaultLyrics.createTimedLines() },
                style = style,
                audioTrack = audioTrack
            )
        }.getOrElse {
            SavedProjectState(
                lines = DefaultLyrics.createTimedLines(),
                style = LyricStyleConfig(),
                audioTrack = null
            )
        }
    }
}

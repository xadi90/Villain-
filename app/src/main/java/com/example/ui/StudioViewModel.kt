package com.example.ui

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlaybackManager
import com.example.data.ProjectStorage
import com.example.export.LyricVideoExporter
import com.example.model.AudioTrackInfo
import com.example.model.DefaultLyrics
import com.example.model.ExportStage
import com.example.model.ExportState
import com.example.model.LyricFontOption
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import com.example.model.StudioTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class StudioUiState(
    val selectedTab: StudioTab = StudioTab.PREVIEW,
    val lines: List<LyricLine> = DefaultLyrics.createTimedLines(),
    val style: LyricStyleConfig = LyricStyleConfig(),
    val audioTrack: AudioTrackInfo? = null,
    val currentTimeMs: Long = 0L,
    val totalDurationMs: Long = DefaultLyrics.DEFAULT_TOTAL_DURATION_MS,
    val isPlaying: Boolean = false,
    val isFullscreenPreview: Boolean = false,
    val activeLineIndex: Int = -1,
    val selectedLineIdForEdit: Int? = null,
    val syncCursorIndex: Int = 0,
    val exportState: ExportState = ExportState(
        trimStartMs = 0L,
        trimEndMs = DefaultLyrics.DEFAULT_TOTAL_DURATION_MS
    ),
    val toastMessage: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = ProjectStorage(application)
    private val audioManager = AudioPlaybackManager(application)
    private val exporter = LyricVideoExporter(application)

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var playbackJob: Job? = null
    private var exportJob: Job? = null
    private var saveJob: Job? = null

    init {
        val loaded = storage.load()
        val maxLineEnd = loaded.lines.maxOfOrNull { it.endMs } ?: DefaultLyrics.DEFAULT_TOTAL_DURATION_MS
        val total = loaded.audioTrack?.durationMs?.coerceAtLeast(1_000L) ?: maxLineEnd
        val preparedAudio = if (loaded.audioTrack != null) {
            if (audioManager.prepare(loaded.audioTrack, 0L)) loaded.audioTrack else null
        } else {
            null
        }
        val initialTime = loaded.lines.firstOrNull()?.startMs?.plus(650L)?.coerceAtMost(total) ?: 0L
        _uiState.update {
            it.copy(
                lines = loaded.lines,
                style = loaded.style,
                audioTrack = preparedAudio,
                totalDurationMs = total,
                currentTimeMs = initialTime,
                activeLineIndex = findActiveLineIndex(initialTime, loaded.lines),
                exportState = ExportState(
                    trimStartMs = 0L,
                    trimEndMs = total
                )
            )
        }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setFullscreenPreview(enabled: Boolean) {
        _uiState.update { it.copy(isFullscreenPreview = enabled) }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun onAudioPicked(uri: Uri) {
        viewModelScope.launch {
            val info = audioManager.inspectTrack(uri)
            if (info == null) {
                _uiState.update { it.copy(toastMessage = "Could not read selected audio file.") }
                return@launch
            }
            val prepared = audioManager.prepare(info, 0L)
            if (!prepared) {
                _uiState.update { it.copy(toastMessage = "Unsupported audio format.") }
                return@launch
            }
            pause()
            val currentLines = _uiState.value.lines
            val rescaledLines = rescaleLinesToDuration(currentLines, info.durationMs)
            _uiState.update { state ->
                state.copy(
                    audioTrack = info,
                    lines = rescaledLines,
                    totalDurationMs = info.durationMs,
                    currentTimeMs = 0L,
                    activeLineIndex = findActiveLineIndex(0L, rescaledLines),
                    syncCursorIndex = 0,
                    exportState = state.exportState.copy(
                        trimStartMs = 0L,
                        trimEndMs = info.durationMs,
                        stage = ExportStage.IDLE,
                        outputUriString = null,
                        errorMessage = null
                    ),
                    toastMessage = "Music synced: ${info.displayName}"
                )
            }
            scheduleSave()
        }
    }

    fun removeAudioTrack() {
        pause()
        audioManager.release()
        val fallbackDuration = _uiState.value.lines.maxOfOrNull { it.endMs }
            ?.coerceAtLeast(10_000L) ?: DefaultLyrics.DEFAULT_TOTAL_DURATION_MS
        _uiState.update { state ->
            state.copy(
                audioTrack = null,
                totalDurationMs = fallbackDuration,
                currentTimeMs = 0L,
                activeLineIndex = findActiveLineIndex(0L, state.lines),
                exportState = state.exportState.copy(
                    trimStartMs = 0L,
                    trimEndMs = fallbackDuration
                ),
                toastMessage = "Music removed (preview clock active)"
            )
        }
        scheduleSave()
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val state = _uiState.value
        val startMs = if (state.currentTimeMs >= state.totalDurationMs - 150L) {
            0L
        } else {
            state.currentTimeMs
        }

        val hasAudio = state.audioTrack != null
        if (hasAudio) {
            audioManager.prepare(state.audioTrack, startMs)
            audioManager.seekTo(startMs)
            audioManager.play {
                viewModelScope.launch {
                    pause()
                    _uiState.update {
                        it.copy(
                            currentTimeMs = it.totalDurationMs,
                            activeLineIndex = findActiveLineIndex(it.totalDurationMs, it.lines)
                        )
                    }
                }
            }
        }

        _uiState.update {
            it.copy(
                isPlaying = true,
                currentTimeMs = startMs,
                activeLineIndex = findActiveLineIndex(startMs, it.lines)
            )
        }

        playbackJob?.cancel()
        val clockOrigin = SystemClock.elapsedRealtime()
        playbackJob = viewModelScope.launch {
            while (isActive && _uiState.value.isPlaying) {
                val curState = _uiState.value
                val nextMs = if (curState.audioTrack != null && audioManager.isPlaying()) {
                    audioManager.currentPositionMs() ?: curState.currentTimeMs
                } else {
                    startMs + (SystemClock.elapsedRealtime() - clockOrigin)
                }

                if (nextMs >= curState.totalDurationMs) {
                    pause()
                    _uiState.update {
                        it.copy(
                            currentTimeMs = it.totalDurationMs,
                            activeLineIndex = findActiveLineIndex(it.totalDurationMs, it.lines)
                        )
                    }
                    break
                }

                _uiState.update {
                    it.copy(
                        currentTimeMs = nextMs,
                        activeLineIndex = findActiveLineIndex(nextMs, it.lines)
                    )
                }
                delay(16L) // ~60 fps ultra-smooth cinematic preview clock
            }
        }
    }

    fun pause() {
        playbackJob?.cancel()
        playbackJob = null
        audioManager.pause()
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun restart() {
        val wasPlaying = _uiState.value.isPlaying
        pause()
        seekTo(0L)
        if (wasPlaying) {
            play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _uiState.value.totalDurationMs)
        audioManager.seekTo(clamped)
        _uiState.update {
            it.copy(
                currentTimeMs = clamped,
                activeLineIndex = findActiveLineIndex(clamped, it.lines)
            )
        }
    }

    fun jumpToLine(line: LyricLine) {
        val target = (line.startMs + 280L).coerceAtMost(line.endMs)
        seekTo(target)
    }

    fun jumpToPowerPhrase() {
        val phrase = _uiState.value.style.highlightPhrase.trim().ifEmpty {
            DefaultLyrics.DEFAULT_HIGHLIGHT_PHRASE
        }
        val match = _uiState.value.lines.firstOrNull { it.text.contains(phrase) }
            ?: return
        val target = (match.startMs + match.durationMs / 2L)
        seekTo(target)
    }

    // ---- Lyrics Editing & Manual Timing ----

    fun updateLineTiming(lineId: Int, newStartMs: Long, newEndMs: Long) {
        val maxTotal = _uiState.value.totalDurationMs
        _uiState.update { state ->
            val updated = state.lines.map { line ->
                if (line.id == lineId) {
                    val safeStart = newStartMs.coerceIn(0L, (maxTotal - 400L).coerceAtLeast(0L))
                    val safeEnd = newEndMs.coerceIn(safeStart + 400L, maxTotal.coerceAtLeast(safeStart + 400L))
                    line.copy(startMs = safeStart, endMs = safeEnd)
                } else {
                    line
                }
            }.sortedBy { it.startMs }
            state.copy(
                lines = updated,
                activeLineIndex = findActiveLineIndex(state.currentTimeMs, updated)
            )
        }
        scheduleSave()
    }

    fun nudgeLineStart(lineId: Int, deltaMs: Long) {
        val line = _uiState.value.lines.firstOrNull { it.id == lineId } ?: return
        val newStart = (line.startMs + deltaMs).coerceIn(0L, (line.endMs - 400L).coerceAtLeast(0L))
        updateLineTiming(lineId, newStart, line.endMs)
    }

    fun nudgeLineEnd(lineId: Int, deltaMs: Long) {
        val line = _uiState.value.lines.firstOrNull { it.id == lineId } ?: return
        val newEnd = (line.endMs + deltaMs).coerceIn(line.startMs + 400L, _uiState.value.totalDurationMs)
        updateLineTiming(lineId, line.startMs, newEnd)
    }

    fun stampLineStartAtCurrent(lineIndex: Int) {
        val state = _uiState.value
        val lines = state.lines.toMutableList()
        if (lineIndex !in lines.indices) return
        val now = state.currentTimeMs.coerceIn(0L, state.totalDurationMs - 300L)

        // Smoothly close previous line right before this line starts
        if (lineIndex > 0) {
            val prev = lines[lineIndex - 1]
            if (now > prev.startMs + 300L) {
                lines[lineIndex - 1] = prev.copy(endMs = (now - 80L).coerceAtLeast(prev.startMs + 300L))
            }
        }

        val current = lines[lineIndex]
        val nextStart = lines.getOrNull(lineIndex + 1)?.startMs
        val newEnd = when {
            nextStart != null && nextStart > now + 450L -> nextStart - 80L
            else -> (now + current.durationMs.coerceAtLeast(1800L)).coerceAtMost(state.totalDurationMs)
        }
        lines[lineIndex] = current.copy(startMs = now, endMs = newEnd.coerceAtLeast(now + 400L))

        val nextCursor = (lineIndex + 1).coerceAtMost(lines.lastIndex)
        _uiState.update {
            it.copy(
                lines = lines,
                syncCursorIndex = nextCursor,
                activeLineIndex = findActiveLineIndex(it.currentTimeMs, lines),
                toastMessage = "Line ${lineIndex + 1} stamped"
            )
        }
        scheduleSave()
    }

    fun stampNextLineInSync() {
        stampLineStartAtCurrent(_uiState.value.syncCursorIndex)
    }

    fun resetSyncCursor() {
        _uiState.update { it.copy(syncCursorIndex = 0) }
    }

    fun updateLineText(lineId: Int, newText: String) {
        val cleaned = newText.trim()
        if (cleaned.isEmpty()) return
        _uiState.update { state ->
            val updated = state.lines.map { line ->
                if (line.id == lineId) line.copy(text = cleaned) else line
            }
            state.copy(
                lines = updated,
                selectedLineIdForEdit = null
            )
        }
        scheduleSave()
    }

    fun openLineEditor(lineId: Int?) {
        _uiState.update { it.copy(selectedLineIdForEdit = lineId) }
    }

    fun autoDistributeTimings() {
        val total = _uiState.value.totalDurationMs
        val updated = DefaultLyrics.redistribute(_uiState.value.lines, total)
        _uiState.update {
            it.copy(
                lines = updated,
                syncCursorIndex = 0,
                activeLineIndex = findActiveLineIndex(it.currentTimeMs, updated),
                toastMessage = "Timings distributed across ${total / 1000L}s"
            )
        }
        scheduleSave()
    }

    // ---- Style Controls ----

    fun setFontOption(option: LyricFontOption) {
        _uiState.update { it.copy(style = it.style.copy(fontOption = option)) }
        scheduleSave()
    }

    fun setFontSizeSp(size: Float) {
        _uiState.update { it.copy(style = it.style.copy(fontSizeSp = size.coerceIn(28f, 78f))) }
        scheduleSave()
    }

    fun setTextColor(argb: Int) {
        _uiState.update { it.copy(style = it.style.copy(textColorArgb = argb)) }
        scheduleSave()
    }

    fun setGlowColor(argb: Int) {
        _uiState.update { it.copy(style = it.style.copy(glowColorArgb = argb)) }
        scheduleSave()
    }

    fun setGlowIntensity(value: Float) {
        _uiState.update { it.copy(style = it.style.copy(glowIntensity = value.coerceIn(0f, 1f))) }
        scheduleSave()
    }

    fun setAnimationSpeed(value: Float) {
        _uiState.update { it.copy(style = it.style.copy(animationSpeed = value.coerceIn(0.4f, 2.2f))) }
        scheduleSave()
    }

    fun setZoomIntensity(value: Float) {
        _uiState.update { it.copy(style = it.style.copy(zoomIntensity = value.coerceIn(0f, 1.5f))) }
        scheduleSave()
    }

    fun setHighlightPhrase(phrase: String) {
        _uiState.update { it.copy(style = it.style.copy(highlightPhrase = phrase)) }
        scheduleSave()
    }

    fun setHighlightEnabled(enabled: Boolean) {
        _uiState.update { it.copy(style = it.style.copy(highlightEnabled = enabled)) }
        scheduleSave()
    }

    fun setHighlightBoost(boost: Float) {
        _uiState.update { it.copy(style = it.style.copy(highlightBoost = boost.coerceIn(0.3f, 1.5f))) }
        scheduleSave()
    }

    // ---- Export Controls ----

    fun setTrimEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                exportState = state.exportState.copy(
                    trimEnabled = enabled,
                    trimStartMs = if (enabled) state.exportState.trimStartMs.coerceIn(0L, state.totalDurationMs - 1_000L) else 0L,
                    trimEndMs = if (enabled) state.exportState.trimEndMs.coerceIn(1_000L, state.totalDurationMs) else state.totalDurationMs
                )
            )
        }
    }

    fun setTrimRange(startMs: Long, endMs: Long) {
        val total = _uiState.value.totalDurationMs
        val safeStart = startMs.coerceIn(0L, (total - 1_000L).coerceAtLeast(0L))
        val safeEnd = endMs.coerceIn(safeStart + 1_000L, total)
        _uiState.update { state ->
            state.copy(
                exportState = state.exportState.copy(
                    trimStartMs = safeStart,
                    trimEndMs = safeEnd
                )
            )
        }
    }

    fun startExport() {
        val state = _uiState.value
        if (state.exportState.isRunning) return
        pause()

        val exportStart = if (state.exportState.trimEnabled) state.exportState.trimStartMs else 0L
        val exportEnd = if (state.exportState.trimEnabled) {
            state.exportState.trimEndMs.coerceAtLeast(exportStart + 1_000L)
        } else {
            state.totalDurationMs
        }

        exportJob = viewModelScope.launch {
            try {
                val result = exporter.exportVideo(
                    lines = state.lines,
                    style = state.style,
                    audioTrack = state.audioTrack,
                    startMs = exportStart,
                    endMs = exportEnd,
                    onProgress = { update ->
                        _uiState.update { cur ->
                            cur.copy(
                                exportState = cur.exportState.copy(
                                    stage = update.stage,
                                    progress = update.progress,
                                    currentFrame = update.currentFrame,
                                    totalFrames = update.totalFrames,
                                    statusMessage = update.message,
                                    errorMessage = null
                                )
                            )
                        }
                    }
                )
                _uiState.update { cur ->
                    cur.copy(
                        exportState = cur.exportState.copy(
                            stage = ExportStage.COMPLETED,
                            progress = 1f,
                            outputUriString = result.uriString,
                            outputDisplayName = result.displayName,
                            statusMessage = if (result.savedToGallery) {
                                "Saved to Movies/BanglaLyricStudio/${result.displayName}"
                            } else {
                                "Ready to share: ${result.displayName}"
                            }
                        ),
                        toastMessage = "1080×1920 MP4 exported!"
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update { cur ->
                    cur.copy(
                        exportState = cur.exportState.copy(
                            stage = ExportStage.CANCELLED,
                            progress = 0f,
                            statusMessage = "Export cancelled"
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update { cur ->
                    cur.copy(
                        exportState = cur.exportState.copy(
                            stage = ExportStage.FAILED,
                            progress = 0f,
                            errorMessage = e.localizedMessage ?: "Export failed on this device.",
                            statusMessage = "Export failed"
                        )
                    )
                }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(350L)
            val s = _uiState.value
            storage.save(s.lines, s.style, s.audioTrack)
        }
    }

    private fun rescaleLinesToDuration(lines: List<LyricLine>, newDurationMs: Long): List<LyricLine> {
        val oldEnd = lines.maxOfOrNull { it.endMs } ?: return DefaultLyrics.createTimedLines(newDurationMs)
        if (oldEnd <= 0L) return DefaultLyrics.createTimedLines(newDurationMs)
        val ratio = newDurationMs.toDouble() / oldEnd.toDouble()
        return lines.mapIndexed { idx, line ->
            val start = (line.startMs * ratio).toLong().coerceIn(0L, (newDurationMs - 400L).coerceAtLeast(0L))
            val end = if (idx == lines.lastIndex) {
                newDurationMs
            } else {
                (line.endMs * ratio).toLong().coerceIn(start + 400L, newDurationMs)
            }
            line.copy(startMs = start, endMs = end)
        }
    }

    private fun findActiveLineIndex(timeMs: Long, lines: List<LyricLine>): Int {
        return lines.indexOfFirst { timeMs in it.startMs..it.endMs }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        exportJob?.cancel()
        audioManager.release()
    }
}

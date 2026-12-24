package com.example.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.AudioTrackInfo
import com.example.model.ExportStage
import com.example.model.LyricLine
import com.example.model.LyricStyleConfig
import com.example.render.LyricFrameRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

data class ExportProgressUpdate(
    val stage: ExportStage,
    val progress: Float,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val message: String = ""
)

data class ExportResult(
    val uriString: String,
    val displayName: String,
    val savedToGallery: Boolean
)

/**
 * Exports a genuine 1080x1920 (9:16) 30 FPS H.264 MP4 video suitable for
 * Instagram Reels & TikTok using our exact shared LyricFrameRenderer.
 *
 * Uses a deadlock-free 3-stage pipeline:
 * 1) Encode pure-black + Bengali glowing lyric frames via MediaCodec AVC InputSurface
 * 2) Prepare AAC audio segment (direct copy for AAC/M4A, or decode->AAC transcode for MP3/WAV/OGG)
 * 3) Mux video + audio cleanly into MP4 and publish atomically to Gallery via MediaStore
 */
class LyricVideoExporter(private val context: Context) {

    companion object {
        const val VIDEO_WIDTH = 1080
        const val VIDEO_HEIGHT = 1920
        const val VIDEO_FPS = 30
        const val VIDEO_BITRATE = 5_500_000
        const val AUDIO_BITRATE = 192_000
        private const val TIMEOUT_US = 10_000L
    }

    suspend fun exportVideo(
        lines: List<LyricLine>,
        style: LyricStyleConfig,
        audioTrack: AudioTrackInfo?,
        startMs: Long,
        endMs: Long,
        onProgress: (ExportProgressUpdate) -> Unit
    ): ExportResult = withContext(Dispatchers.Default) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = System.currentTimeMillis()
        val displayName = "BanglaLyric_$stamp.mp4"
        val tempVideoFile = File(exportDir, "tmp_video_$stamp.mp4")
        val tempAudioFile = File(exportDir, "tmp_audio_$stamp.m4a")
        val finalFile = File(exportDir, displayName)

        try {
            val safeStart = startMs.coerceAtLeast(0L)
            val safeEnd = endMs.coerceAtLeast(safeStart + 1_000L)
            val exportDurationMs = safeEnd - safeStart
            val totalFrames = ((exportDurationMs * VIDEO_FPS) / 1000L).toInt().coerceAtLeast(30)

            onProgress(
                ExportProgressUpdate(
                    stage = ExportStage.PREPARING,
                    progress = 0.02f,
                    totalFrames = totalFrames,
                    message = "Initializing 1080×1920 H.264 encoder…"
                )
            )

            // Shift lyrics relative to trim start so frame 0 == startMs
            val renderer = LyricFrameRenderer(context)
            encodeVideoOnly(
                outputFile = tempVideoFile,
                renderer = renderer,
                lines = lines,
                style = style,
                startMs = safeStart,
                totalFrames = totalFrames,
                onProgress = onProgress
            )

            coroutineContext.ensureActive()

            var hasAudioTrack = false
            if (audioTrack != null) {
                onProgress(
                    ExportProgressUpdate(
                        stage = ExportStage.MUXING_AUDIO,
                        progress = 0.80f,
                        currentFrame = totalFrames,
                        totalFrames = totalFrames,
                        message = "Synchronizing music track…"
                    )
                )
                hasAudioTrack = runCatching {
                    prepareAudioM4a(
                        uri = Uri.parse(audioTrack.uriString),
                        outputFile = tempAudioFile,
                        startMs = safeStart,
                        endMs = safeEnd
                    )
                }.getOrDefault(false)
            }

            coroutineContext.ensureActive()

            onProgress(
                ExportProgressUpdate(
                    stage = ExportStage.MUXING_AUDIO,
                    progress = 0.90f,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames,
                    message = "Muxing final 9:16 MP4…"
                )
            )

            val outputSource = if (hasAudioTrack && tempAudioFile.exists() && tempAudioFile.length() > 0L) {
                muxVideoAndAudio(tempVideoFile, tempAudioFile, finalFile)
                finalFile
            } else {
                tempVideoFile.copyTo(finalFile, overwrite = true)
                finalFile
            }

            onProgress(
                ExportProgressUpdate(
                    stage = ExportStage.SAVING_GALLERY,
                    progress = 0.96f,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames,
                    message = "Saving to Gallery…"
                )
            )

            val galleryUri = saveToMediaStore(outputSource, displayName)
            val resultUri = galleryUri ?: FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputSource
            )

            onProgress(
                ExportProgressUpdate(
                    stage = ExportStage.COMPLETED,
                    progress = 1f,
                    currentFrame = totalFrames,
                    totalFrames = totalFrames,
                    message = if (galleryUri != null) {
                        "Saved to Movies/BanglaLyricStudio"
                    } else {
                        "Export ready to share"
                    }
                )
            )

            ExportResult(
                uriString = resultUri.toString(),
                displayName = displayName,
                savedToGallery = galleryUri != null
            )
        } finally {
            runCatching { tempVideoFile.delete() }
            runCatching { tempAudioFile.delete() }
        }
    }

    private suspend fun encodeVideoOnly(
        outputFile: File,
        renderer: LyricFrameRenderer,
        lines: List<LyricLine>,
        style: LyricStyleConfig,
        startMs: Long,
        totalFrames: Int,
        onProgress: (ExportProgressUpdate) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            VIDEO_WIDTH,
            VIDEO_HEIGHT
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var videoTrackIndex = -1
        var encodedFrameIndex = 0L
        val bufferInfo = MediaCodec.BufferInfo()

        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                while (true) {
                    val status = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) TIMEOUT_US else 0L)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                videoTrackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        status >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(status)
                            if (encodedData != null && bufferInfo.size > 0 &&
                                (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                // Enforce exact deterministic 30 fps presentation timestamp
                                bufferInfo.presentationTimeUs = encodedFrameIndex * 1_000_000L / VIDEO_FPS
                                muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                                encodedFrameIndex++
                            }
                            encoder.releaseOutputBuffer(status, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                break
                            }
                        }
                    }
                }
            }

            for (frame in 0 until totalFrames) {
                coroutineContext.ensureActive()
                val frameTimeMs = startMs + (frame * 1000L) / VIDEO_FPS

                val canvas = try {
                    inputSurface.lockCanvas(null)
                } catch (_: Exception) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        inputSurface.lockHardwareCanvas()
                    } else {
                        throw IllegalStateException("Unable to acquire video encoder canvas")
                    }
                }

                try {
                    renderer.drawFrame(canvas, VIDEO_WIDTH, VIDEO_HEIGHT, frameTimeMs, lines, style)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainEncoder(endOfStream = false)

                if (frame % 3 == 0 || frame == totalFrames - 1) {
                    val pct = 0.05f + 0.72f * ((frame + 1).toFloat() / totalFrames.toFloat())
                    onProgress(
                        ExportProgressUpdate(
                            stage = ExportStage.RENDERING_FRAMES,
                            progress = pct,
                            currentFrame = frame + 1,
                            totalFrames = totalFrames,
                            message = "Rendering frame ${frame + 1} / $totalFrames"
                        )
                    )
                }
            }

            drainEncoder(endOfStream = true)
            inputSurface.release()
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
        }
    }

    /**
     * Produces an AAC/M4A temp file covering [startMs..endMs].
     * Direct-copies AAC streams when possible; otherwise decodes & re-encodes MP3/WAV/OGG to AAC.
     */
    private fun prepareAudioM4a(
        uri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long
    ): Boolean {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            val audioTrackIdx = (0 until extractor.trackCount).firstOrNull { idx ->
                val mime = extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME) ?: ""
                mime.startsWith("audio/")
            } ?: return false

            extractor.selectTrack(audioTrackIdx)
            val inFormat = extractor.getTrackFormat(audioTrackIdx)
            val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: return false

            if (mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                return copyAacTrack(extractor, inFormat, outputFile, startMs, endMs)
            }
            return transcodeAudioToAac(extractor, inFormat, outputFile, startMs, endMs)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun copyAacTrack(
        extractor: MediaExtractor,
        inFormat: MediaFormat,
        outputFile: File,
        startMs: Long,
        endMs: Long
    ): Boolean {
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        return try {
            val trackIdx = muxer.addTrack(inFormat)
            muxer.start()
            muxerStarted = true

            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break
                if (sampleTimeUs >= startUs) {
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTimeUs - startUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(trackIdx, buffer, info)
                }
                extractor.advance()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun transcodeAudioToAac(
        extractor: MediaExtractor,
        inFormat: MediaFormat,
        outputFile: File,
        startMs: Long,
        endMs: Long
    ): Boolean {
        val mime = inFormat.getString(MediaFormat.KEY_MIME) ?: return false
        val sampleRate = if (inFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else {
            44_100
        }
        val channelCount = if (inFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
        } else {
            2
        }

        val decoder = MediaCodec.createDecoderByType(mime)
        val aacFormat = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            sampleRate,
            channelCount
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        var muxerStarted = false
        var muxTrackIdx = -1
        var sawInputEos = false
        var sawDecoderEos = false
        var sawEncoderEos = false
        val startUs = startMs * 1000L
        val endUs = endMs * 1000L

        return try {
            decoder.configure(inFormat, null, null, 0)
            decoder.start()
            encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()

            while (!sawEncoderEos) {
                // Feed compressed source audio into decoder
                if (!sawInputEos) {
                    val inIdx = decoder.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || sampleTime > endUs) {
                            decoder.queueInputBuffer(
                                inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            sawInputEos = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Drain PCM from decoder and push into AAC encoder
                if (!sawDecoderEos) {
                    val decOutIdx = decoder.dequeueOutputBuffer(decInfo, TIMEOUT_US)
                    if (decOutIdx >= 0) {
                        val pcmBuf = decoder.getOutputBuffer(decOutIdx)
                        val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                        if (pcmBuf != null && decInfo.size > 0 && decInfo.presentationTimeUs >= startUs) {
                            var remaining = decInfo.size
                            var offset = decInfo.offset
                            val basePts = (decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                            val bytesPerFrame = (channelCount * 2).coerceAtLeast(2)
                            var writtenBytes = 0

                            while (remaining > 0) {
                                val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                                if (encInIdx >= 0) {
                                    val encBuf = encoder.getInputBuffer(encInIdx)!!
                                    encBuf.clear()
                                    val toCopy = remaining.coerceAtMost(encBuf.capacity())
                                    pcmBuf.position(offset)
                                    pcmBuf.limit(offset + toCopy)
                                    encBuf.put(pcmBuf)
                                    val chunkPts = basePts + (writtenBytes.toLong() * 1_000_000L) /
                                        (sampleRate.toLong() * bytesPerFrame.toLong())
                                    encoder.queueInputBuffer(encInIdx, 0, toCopy, chunkPts, 0)
                                    offset += toCopy
                                    writtenBytes += toCopy
                                    remaining -= toCopy
                                }
                            }
                        }

                        decoder.releaseOutputBuffer(decOutIdx, false)

                        if (isEos) {
                            sawDecoderEos = true
                            val encInIdx = encoder.dequeueInputBuffer(TIMEOUT_US)
                            if (encInIdx >= 0) {
                                encoder.queueInputBuffer(
                                    encInIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                            }
                        }
                    }
                }

                // Drain AAC packets into muxer
                var draining = true
                while (draining) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, if (sawDecoderEos) TIMEOUT_US else 0L)
                    when {
                        encOutIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> draining = false
                        encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxTrackIdx = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                        }
                        encOutIdx >= 0 -> {
                            val outBuf = encoder.getOutputBuffer(encOutIdx)
                            if (outBuf != null && encInfo.size > 0 &&
                                (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                muxerStarted
                            ) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                muxer.writeSampleData(muxTrackIdx, outBuf, encInfo)
                            }
                            encoder.releaseOutputBuffer(encOutIdx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawEncoderEos = true
                                draining = false
                            }
                        }
                    }
                }
            }
            muxerStarted
        } catch (_: Exception) {
            false
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File
    ) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val vSrcIdx = (0 until videoExtractor.trackCount).first {
                (videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")
            }
            val aSrcIdx = (0 until audioExtractor.trackCount).first {
                (audioExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")
            }

            videoExtractor.selectTrack(vSrcIdx)
            audioExtractor.selectTrack(aSrcIdx)

            val vOutIdx = muxer.addTrack(videoExtractor.getTrackFormat(vSrcIdx))
            val aOutIdx = muxer.addTrack(audioExtractor.getTrackFormat(aSrcIdx))
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            // Write video samples
            while (true) {
                val size = videoExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(vOutIdx, buffer, info)
                videoExtractor.advance()
            }

            // Write audio samples
            while (true) {
                val size = audioExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = audioExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(aOutIdx, buffer, info)
                audioExtractor.advance()
            }
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun saveToMediaStore(sourceFile: File, displayName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/BanglaLyricStudio"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }
}

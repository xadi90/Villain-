package com.example.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.AudioTrackInfo
import com.example.model.DefaultLyrics

class AudioPlaybackManager(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var loadedUriString: String? = null
    private var isPrepared: Boolean = false

    fun inspectTrack(uri: Uri): AudioTrackInfo? {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val displayName = resolveDisplayName(uri) ?: "Selected Audio"
        val mimeType = context.contentResolver.getType(uri) ?: "audio/mpeg"
        val durationMs = resolveDurationMs(uri) ?: DefaultLyrics.DEFAULT_TOTAL_DURATION_MS

        return AudioTrackInfo(
            uriString = uri.toString(),
            displayName = displayName,
            durationMs = durationMs.coerceAtLeast(3_000L),
            mimeType = mimeType
        )
    }

    fun prepare(track: AudioTrackInfo?, startPositionMs: Long = 0L): Boolean {
        if (track == null) {
            release()
            return false
        }
        if (loadedUriString == track.uriString && isPrepared && mediaPlayer != null) {
            return true
        }
        release()
        return runCatching {
            val uri = Uri.parse(track.uriString)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(context, uri)
                prepare()
                if (startPositionMs > 0L) {
                    seekTo(startPositionMs.toInt().coerceAtMost(duration))
                }
            }
            mediaPlayer = player
            loadedUriString = track.uriString
            isPrepared = true
            true
        }.getOrElse {
            release()
            false
        }
    }

    fun play(onCompletion: () -> Unit): Boolean {
        val player = mediaPlayer ?: return false
        if (!isPrepared) return false
        return runCatching {
            player.setOnCompletionListener { onCompletion() }
            if (!player.isPlaying) {
                player.start()
            }
            true
        }.getOrDefault(false)
    }

    fun pause() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        if (!isPrepared) return
        runCatching {
            player.seekTo(positionMs.coerceIn(0L, player.duration.toLong()).toInt())
        }
    }

    fun currentPositionMs(): Long? {
        val player = mediaPlayer ?: return null
        if (!isPrepared) return null
        return runCatching { player.currentPosition.toLong() }.getOrNull()
    }

    fun isPlaying(): Boolean {
        return runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
    }

    fun release() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.reset() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        loadedUriString = null
        isPrepared = false
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun resolveDurationMs(uri: Uri): Long? {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        }.getOrNull().also {
            runCatching { retriever.release() }
        }
    }
}

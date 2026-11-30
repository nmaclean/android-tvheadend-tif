package com.nmaclean.iptv.tif

import android.content.Context
import android.media.tv.TvInputManager
import android.media.tv.TvInputService
import android.net.Uri
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.preference.PreferenceManager

@UnstableApi
class IptvTvInputService : TvInputService() {
    companion object {
        const val TAG = "IptvTvInputService"
    }

    private fun isIptvTifEnabled(): Boolean {
        return PreferenceManager.getDefaultSharedPreferences(this)
            .getBoolean("iptv_tif_enabled", true)
    }

    override fun onCreateSession(inputId: String): Session {
        return IptvSession(this)
    }

    inner class IptvSession(context: Context) : Session(context), Player.Listener {
        private var player: ExoPlayer? = null
        private var surface: Surface? = null
        private var currentVolume = 1.0f

        init {
            setOverlayViewEnabled(false)
        }

        private fun getOrCreatePlayer(): ExoPlayer {
            val existing = player
            if (existing != null) return existing
            val renderersFactory = androidx.media3.exoplayer.DefaultRenderersFactory(baseContext)
                .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)
            val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_500, 15_000, 1_000, 2_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
            val okHttpClient = okhttp3.OkHttpClient.Builder()
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val dataSourceFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(okHttpClient)
            val extractorsFactory = buildExtractorsFactory()
            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .build()
            val newPlayer = ExoPlayer.Builder(baseContext, renderersFactory)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(mediaSourceFactory)
                .setAudioAttributes(audioAttributes, true)
                .build()
                .apply {
                    addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger("IptvExoPlayerLogger"))
                    addListener(this@IptvSession)
                }
            player = newPlayer
            return newPlayer
        }

        override fun onSetSurface(surface: Surface?): Boolean {
            this.surface = surface
            player?.setVideoSurface(surface)
            return true
        }

        override fun onSetStreamVolume(volume: Float) {
            currentVolume = volume
            player?.volume = volume
        }

        override fun onSetCaptionEnabled(enabled: Boolean) {
            // Optional caption handling
        }

        override fun onTune(uri: Uri): Boolean {
            Log.i(TAG, "IptvSession onTune: uri=$uri")
            if (!isIptvTifEnabled()) {
                Log.w(TAG, "IPTV TIF is disabled; blocking tune for $uri")
                player?.stop()
                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
                return false
            }
            notifyContentAllowed()

            val resolved = IptvStreamResolver.resolve(contentResolver, uri, baseContext)
            if (resolved == null) {
                Log.e(TAG, "Failed to resolve IPTV stream for URI: $uri")
                notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
                return false
            }
            val cleanUrl = resolved.streamUrl.trim().replace("\r", "").replace("\n", "")
            Log.i(TAG, "IPTV resolved stream url=$cleanUrl")
            currentStreamUrl = cleanUrl
            recoveryAttempts = 0

            val p = getOrCreatePlayer()
            p.stop()
            if (surface != null && surface?.isValid == true) {
                p.setVideoSurface(surface)
            }

            val dataSourceFactory = DefaultHttpDataSource.Factory().apply {
                if (resolved.headers.isNotEmpty()) {
                    setDefaultRequestProperties(resolved.headers)
                }
                setUserAgent("Mozilla/5.0 (Linux; Android 14; ATV) AppleWebKit/537.36")
            }

            val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, buildExtractorsFactory())
            val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(cleanUrl))
            if (cleanUrl.contains("matroska") || cleanUrl.contains("mkv")) {
                mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_MATROSKA)
            } else {
                mediaItemBuilder.setMimeType(androidx.media3.common.MimeTypes.VIDEO_MP2T)
            }
            val mediaSource = mediaSourceFactory.createMediaSource(mediaItemBuilder.build())

            p.setMediaSource(mediaSource, true)
            p.volume = if (currentVolume > 0.0f) currentVolume else 1.0f
            p.prepare()
            p.playWhenReady = true

            return true
        }

        override fun onRelease() {
            player?.removeListener(this)
            player?.clearVideoSurface()
            player?.stop()
            player?.release()
            player = null
            surface = null
        }

        private fun recoverIptvStream(reason: String) {
            val url = currentStreamUrl ?: return
            if (recoveryAttempts >= 3) {
                Log.w(TAG, "IPTV $reason; max recovery attempts reached")
                return
            }
            recoveryAttempts++
            Log.w(TAG, "IPTV $reason; re-preparing stream (attempt $recoveryAttempts): $url")
            player?.let { p ->
                p.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
                p.prepare()
                p.playWhenReady = true
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val stateName = when (playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> "UNKNOWN($playbackState)"
            }
            Log.d(TAG, "IPTV playback state changed to: $stateName")
            when (playbackState) {
                Player.STATE_READY -> {
                    recoveryAttempts = 0
                    notifyVideoAvailable()
                }
                Player.STATE_BUFFERING -> {
                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING)
                }
                Player.STATE_ENDED -> {
                    recoverIptvStream("unexpected STATE_ENDED")
                }
            }
        }

        override fun onTimeShiftPause() {
            val p = player ?: return
            if (p.isCurrentMediaItemSeekable) {
                p.pause()
            }
        }

        override fun onTimeShiftResume() {
            val p = player ?: return
            p.play()
        }

        override fun onTimeShiftSeekTo(timeMs: Long) {
            val p = player ?: return
            if (p.isCurrentMediaItemSeekable) {
                p.seekTo(timeMs)
            }
        }

        override fun onTimeShiftGetCurrentPosition(): Long {
            val p = player ?: return TvInputManager.TIME_SHIFT_INVALID_TIME
            return if (p.isCurrentMediaItemSeekable) p.currentPosition else TvInputManager.TIME_SHIFT_INVALID_TIME
        }

        override fun onTracksChanged(tracks: Tracks) {
            val summary = tracks.groups.joinToString("; ") { group ->
                val fmt = if (group.length > 0) group.getTrackFormat(0).sampleMimeType else "unknown"
                "type=${group.type},mime=$fmt,selected=${group.isSelected}"
            }
            Log.i(TAG, "IPTV ExoPlayer tracks: $summary")
        }

        private fun buildExtractorsFactory(): androidx.media3.extractor.ExtractorsFactory {
            return DefaultExtractorsFactory()
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
                .setTsExtractorTimestampSearchBytes(2 * 1024 * 1024)
        }

        private var currentStreamUrl: String? = null
        private var recoveryAttempts = 0

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            Log.e(TAG, "IPTV ExoPlayer error [code=${error.errorCode}, message=${error.message}]", error)
            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING)

            if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player?.let { p ->
                    p.seekToDefaultPosition()
                    p.stop()
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }
            if ((error.cause is IllegalStateException || error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) && recoveryAttempts < 3) {
                recoveryAttempts++
                player?.let { p ->
                    p.stop()
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }
            val isCodecReinit = error.cause is androidx.media3.exoplayer.mediacodec.MediaCodecRenderer.DecoderInitializationException
            if (isCodecReinit && recoveryAttempts < 3) {
                recoveryAttempts++
                player?.let { p ->
                    p.stop()
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }
            player?.let { p ->
                p.stop()
            }
            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
        }
    }
}

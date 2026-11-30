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
import android.content.ComponentName
import android.media.tv.TvContract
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
        private val watchdogHandler = android.os.Handler(android.os.Looper.getMainLooper())
        private var startupWatchdogRunnable: Runnable? = null

        private fun cancelStartupWatchdog() {
            startupWatchdogRunnable?.let { watchdogHandler.removeCallbacks(it) }
            startupWatchdogRunnable = null
        }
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
            val newPlayer = ExoPlayer.Builder(baseContext, renderersFactory)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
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

        private var matroskaFallbackAttempted = false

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
            matroskaFallbackAttempted = false
            hasReachedReadyState = false
            cancelStartupWatchdog()

            if (cleanUrl.contains("profile=pass")) {
                val r = Runnable {
                    val url = currentStreamUrl
                    if (!hasReachedReadyState && !matroskaFallbackAttempted && url != null && url.contains("profile=pass")) {
                        matroskaFallbackAttempted = true
                        val fallbackUrl = url.replace("profile=pass", "profile=matroska")
                        currentStreamUrl = fallbackUrl
                        Log.w(TAG, "Startup watchdog (3.5s): profile=pass stalled in BUFFERING. Action: falling back to profile=matroska: $fallbackUrl")
                        player?.let { p ->
                            p.stop()
                            val fallbackItem = MediaItem.Builder()
                                .setUri(Uri.parse(fallbackUrl))
                                .setMimeType(androidx.media3.common.MimeTypes.VIDEO_MATROSKA)
                                .build()
                            p.setMediaItem(fallbackItem)
                            p.prepare()
                            p.playWhenReady = true
                        }
                    }
                }
                startupWatchdogRunnable = r
                watchdogHandler.postDelayed(r, 3500L)
            }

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

        private var hasReachedReadyState = false
        private var bufferingWatchdogRunnable: Runnable? = null

        private fun cancelBufferingWatchdog() {
            bufferingWatchdogRunnable?.let { watchdogHandler.removeCallbacks(it) }
            bufferingWatchdogRunnable = null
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
                    hasReachedReadyState = true
                    recoveryAttempts = 0
                    cancelBufferingWatchdog()
                    cancelStartupWatchdog()
                    Log.i(TAG, "IPTV stream ready and playing. Action: notifying video available.")
                    notifyVideoAvailable()
                }
                Player.STATE_BUFFERING -> {
                    if (hasReachedReadyState) {
                        Log.w(TAG, "IPTV stream rebuffering. Action: notifying buffering state and scheduling recovery watchdog (>5s).")
                        notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING)
                        cancelBufferingWatchdog()
                        val r = Runnable {
                            if (player?.playbackState == Player.STATE_BUFFERING) {
                                Log.w(TAG, "IPTV buffering exceeded 5s. Action: triggering stream re-preparation / recovery.")
                                recoverIptvStream("mid-stream STATE_BUFFERING >5s")
                            }
                        }
                        bufferingWatchdogRunnable = r
                        watchdogHandler.postDelayed(r, 5_000L)
                    }
                }
                Player.STATE_ENDED -> {
                    Log.w(TAG, "IPTV stream ended unexpectedly. Action: attempting stream recovery.")
                    cancelBufferingWatchdog()
                    recoverIptvStream("unexpected STATE_ENDED")
                }
                else -> cancelBufferingWatchdog()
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
            val baseExtractorsFactory = DefaultExtractorsFactory()
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
                .setTsExtractorTimestampSearchBytes(2 * 1024 * 1024)
            return androidx.media3.extractor.ExtractorsFactory {
                val tsExtractor = androidx.media3.extractor.ts.TsExtractor(
                    androidx.media3.extractor.ts.TsExtractor.MODE_SINGLE_PMT,
                    androidx.media3.common.util.TimestampAdjuster(0),
                    AdtsWrappingTsPayloadReaderFactory()
                )
                val fallbacks = baseExtractorsFactory.createExtractors()
                    .filterNot { it is androidx.media3.extractor.ts.TsExtractor }
                (listOf(tsExtractor) + fallbacks).toTypedArray()
            }
        }

        private var currentStreamUrl: String? = null
        private var recoveryAttempts = 0

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            Log.e(TAG, "IPTV ExoPlayer error [code=${error.errorCode}, message=${error.message}]. Action: notifying buffering state and evaluating recovery.", error)
            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING)

            if (currentStreamUrl?.contains("profile=pass") == true && !matroskaFallbackAttempted) {
                matroskaFallbackAttempted = true
                val fallbackUrl = currentStreamUrl!!.replace("profile=pass", "profile=matroska")
                currentStreamUrl = fallbackUrl
                Log.w(TAG, "IPTV player error on profile=pass. Action: falling back to profile=matroska: $fallbackUrl")
                player?.let { p ->
                    p.stop()
                    val fallbackItem = MediaItem.Builder()
                        .setUri(Uri.parse(fallbackUrl))
                        .setMimeType(androidx.media3.common.MimeTypes.VIDEO_MATROSKA)
                        .build()
                    p.setMediaItem(fallbackItem)
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }

            if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                Log.w(TAG, "IPTV behind live window. Action: seeking to default position and re-preparing stream.")
                player?.let { p ->
                    p.seekToDefaultPosition()
                    p.stop()
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }
            if ((error.cause is IllegalStateException || error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) && recoveryAttempts < 3) {
                val delayMs = if (recoveryAttempts == 0) 500L else 1500L
                recoveryAttempts++
                Log.w(TAG, "IPTV playback starvation / network error (attempt $recoveryAttempts/3). Action: retrying playback in ${delayMs}ms. Check network connection or upstream server.")
                watchdogHandler.postDelayed({
                    player?.let { p ->
                        p.stop()
                        p.prepare()
                        p.playWhenReady = true
                    }
                }, delayMs)
                return
            }
            val isCodecReinit = error.cause is androidx.media3.exoplayer.mediacodec.MediaCodecRenderer.DecoderInitializationException
            if (isCodecReinit && recoveryAttempts < 3) {
                recoveryAttempts++
                Log.w(TAG, "IPTV decoder reinitialization needed (attempt $recoveryAttempts/3). Action: stopping and re-preparing player.")
                player?.let { p ->
                    p.stop()
                    p.prepare()
                    p.playWhenReady = true
                }
                return
            }
            Log.e(TAG, "IPTV unrecoverable playback error. Action: stopping player and marking video unavailable (reason=UNKNOWN). Check stream URL validity and decoder support.")
            player?.let { p ->
                p.stop()
            }
            notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
        }
    }
}

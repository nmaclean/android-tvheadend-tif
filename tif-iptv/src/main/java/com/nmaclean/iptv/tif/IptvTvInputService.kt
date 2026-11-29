package com.nmaclean.iptv.tif

import android.content.Context
import android.media.tv.TvInputManager
import android.media.tv.TvInputService
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer

/**
 * Android TV Input Framework (TIF) service for IPTV Stream Input, backed by LibVLC.
 */
class IptvTvInputService : TvInputService() {

    companion object {
        private const val TAG = "IptvTvInputService"
    }

    override fun onCreateSession(inputId: String): Session {
        return IptvSession(this)
    }

    private inner class IptvSession(context: Context) : Session(context), MediaPlayer.EventListener {
        private var libVlc: LibVLC? = null
        private var mediaPlayer: MediaPlayer? = null
        private var surface: Surface? = null
        private var currentStreamUrl: String? = null
        private var matroskaFallbackAttempted: Boolean = false
        private val watchdogHandler = Handler(Looper.getMainLooper())
        private var startupWatchdogRunnable: Runnable? = null

        private fun cancelStartupWatchdog() {
            startupWatchdogRunnable?.let { watchdogHandler.removeCallbacks(it) }
            startupWatchdogRunnable = null
        }

        private fun isIptvTifEnabled(): Boolean {
            val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(baseContext)
            return prefs.getBoolean("iptv_tif_enabled", true)
        }

        private fun getOrCreatePlayer(): MediaPlayer {
            val existing = mediaPlayer
            if (existing != null) return existing

            val vlc = LibVLC(
                baseContext,
                arrayListOf(
                    "--network-caching=1500",
                    "--live-caching=1500",
                    "--clock-jitter=0",
                    "--clock-synchro=0",
                    "--no-drop-late-frames",
                    "--no-skip-frames"
                )
            )
            libVlc = vlc

            val mp = MediaPlayer(vlc).apply {
                setEventListener(this@IptvSession)
            }
            surface?.let { s ->
                mp.vlcVout.setVideoSurface(s, null)
                mp.vlcVout.attachViews()
            }
            mediaPlayer = mp
            return mp
        }

        override fun onSetSurface(surface: Surface?): Boolean {
            this.surface = surface
            val mp = mediaPlayer ?: return true
            if (surface != null) {
                mp.vlcVout.detachViews()
                mp.vlcVout.setVideoSurface(surface, null)
                mp.vlcVout.attachViews()
            } else {
                mp.vlcVout.detachViews()
            }
            return true
        }

        override fun onSetStreamVolume(volume: Float) {
            mediaPlayer?.volume = (volume * 100f).toInt().coerceIn(0, 100)
        }

        override fun onSetCaptionEnabled(enabled: Boolean) {
            // Subtitles can be wired here later if needed
        }

        override fun onTune(uri: Uri): Boolean {
            Log.i(TAG, "IptvSession onTune: uri=$uri")
            if (!isIptvTifEnabled()) {
                Log.w(TAG, "IPTV TIF is disabled; blocking tune for $uri")
                mediaPlayer?.stop()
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
            Log.i(TAG, "IPTV resolved stream url=${resolved.streamUrl}")
            currentStreamUrl = resolved.streamUrl
            matroskaFallbackAttempted = false
            cancelStartupWatchdog()

            if (resolved.streamUrl.contains("profile=pass")) {
                val r = Runnable {
                    val url = currentStreamUrl
                    if (!matroskaFallbackAttempted && url != null && url.contains("profile=pass")) {
                        matroskaFallbackAttempted = true
                        val fallbackUrl = url.replace("profile=pass", "profile=matroska")
                        currentStreamUrl = fallbackUrl
                        Log.w(TAG, "Startup watchdog (5s): falling back from pass to matroska: $fallbackUrl")
                        playUrl(fallbackUrl)
                    }
                }
                startupWatchdogRunnable = r
                watchdogHandler.postDelayed(r, 5_000L)
            }

            playUrl(resolved.streamUrl)
            return true
        }

        private fun playUrl(url: String) {
            val mp = getOrCreatePlayer()
            val vlc = libVlc ?: return
            surface?.let { s ->
                if (!mp.vlcVout.areViewsAttached()) {
                    mp.vlcVout.setVideoSurface(s, null)
                    mp.vlcVout.attachViews()
                }
            }
            val media = Media(vlc, Uri.parse(url)).apply {
                setHWDecoderEnabled(true, false)
            }
            mp.media = media
            media.release()
            mp.play()
        }

        override fun onRelease() {
            cancelStartupWatchdog()
            mediaPlayer?.let { mp ->
                mp.setEventListener(null)
                mp.stop()
                mp.vlcVout.detachViews()
                mp.release()
            }
            mediaPlayer = null
            libVlc?.release()
            libVlc = null
            surface = null
        }

        override fun onEvent(event: MediaPlayer.Event) {
            when (event.type) {
                MediaPlayer.Event.Playing,
                MediaPlayer.Event.Vout -> {
                    cancelStartupWatchdog()
                    notifyVideoAvailable()
                }
                MediaPlayer.Event.EncounteredError -> {
                    Log.e(TAG, "LibVLC EncounteredError for $currentStreamUrl")
                    val url = currentStreamUrl
                    if (!matroskaFallbackAttempted && url != null && url.contains("profile=pass")) {
                        matroskaFallbackAttempted = true
                        val fallbackUrl = url.replace("profile=pass", "profile=matroska")
                        currentStreamUrl = fallbackUrl
                        Log.w(TAG, "Falling back from pass to matroska profile: $fallbackUrl")
                        playUrl(fallbackUrl)
                        return
                    }
                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
                }
            }
        }
    }
}

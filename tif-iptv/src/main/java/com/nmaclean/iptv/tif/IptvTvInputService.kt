package com.nmaclean.iptv.tif

import android.content.Context
import android.media.tv.TvInputManager
import android.media.tv.TvInputService
import android.net.Uri
import android.util.Log
import android.view.Surface
import com.nmaclean.iptv.epg.IptvEpgSyncWorker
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

    override fun onCreate() {
        super.onCreate()
        IptvEpgSyncWorker.schedulePeriodicSync(applicationContext)
    }

    override fun onCreateSession(inputId: String): Session {
        return IptvSession(this)
    }

    private inner class IptvSession(context: Context) : Session(context), MediaPlayer.EventListener {
        private var libVlc: LibVLC? = null
        private var mediaPlayer: MediaPlayer? = null
        private var surface: Surface? = null
        private var currentStreamUrl: String? = null

        private fun isIptvTifEnabled(): Boolean {
            val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(baseContext)
            return prefs.getBoolean("iptv_tif_enabled", true)
        }

        private fun applyVlcWindowSize(mp: MediaPlayer) {
            val wm = baseContext.getSystemService(Context.WINDOW_SERVICE) as? android.view.WindowManager
            val (width, height) = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && wm != null) {
                val bounds = wm.currentWindowMetrics.bounds
                bounds.width() to bounds.height()
            } else if (wm != null) {
                val dm = android.util.DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(dm)
                dm.widthPixels to dm.heightPixels
            } else {
                val dm = baseContext.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
            Log.i(TAG, "Configuring LibVLC window size for device display: ${width}x${height}")
            mp.vlcVout.setWindowSize(width, height)
            mp.aspectRatio = null
            mp.videoScale = MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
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
                applyVlcWindowSize(mp)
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
                applyVlcWindowSize(mp)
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
            val cleanUrl = resolved.streamUrl.trim().replace("\r", "").replace("\n", "")
            Log.i(TAG, "IPTV resolved stream url=$cleanUrl")
            currentStreamUrl = cleanUrl

            playUrl(cleanUrl)
            return true
        }

        private fun playUrl(url: String) {
            val mp = getOrCreatePlayer()
            val vlc = libVlc ?: return
            surface?.let { s ->
                if (!mp.vlcVout.areViewsAttached()) {
                    mp.vlcVout.setVideoSurface(s, null)
                    applyVlcWindowSize(mp)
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
                    Log.i(TAG, "LibVLC playback started / Vout ready for $currentStreamUrl")
                    mediaPlayer?.let { applyVlcWindowSize(it) }
                    notifyVideoAvailable()
                }
                MediaPlayer.Event.Buffering -> {
                    if (event.buffering < 100f) {
                        notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_BUFFERING)
                    }
                }
                MediaPlayer.Event.EncounteredError -> {
                    Log.e(TAG, "LibVLC EncounteredError for $currentStreamUrl")
                    notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_UNKNOWN)
                }
            }
        }
    }
}

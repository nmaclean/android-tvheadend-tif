package com.nmaclean.tvheadend.iptv.epg

import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.work.ListenableWorker.Result
import com.nmaclean.tvheadend.iptv.storage.AllowlistRepository
import com.nmaclean.tvheadend.iptv.tif.IptvTvInputService
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class IptvEpgSyncStrategy {
    val workName: String = "iptv_periodic_epg_sync_work"
    val repeatIntervalHours: Long = 12L
    val componentName: ComponentName = ComponentName("com.nmaclean.tvheadend", "com.nmaclean.tvheadend.iptv.tif.IptvTvInputService")

    fun isEnabled(context: Context): Boolean {
        val store = IptvEpgSettingsStore(context)
        return store.isEpgEnabled && store.epgUrl.trim().startsWith("http")
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    suspend fun performSync(context: Context): Result {
        if (!isEnabled(context)) return Result.success()

        val store = IptvEpgSettingsStore(context)
        val epgUrlStr = store.epgUrl.trim()
        val localEpg = File(context.filesDir, "iptv_epg.xml")

        fun downloadToFile(targetUrl: String): Boolean {
            return try {
                Log.i("IptvEpgSyncStrategy", "Downloading XMLTV EPG from $targetUrl")
                val url = URL(targetUrl)
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                val code = conn.responseCode
                if (code !in 200..299) {
                    Log.w("IptvEpgSyncStrategy", "HTTP $code fetching XMLTV from $targetUrl")
                    conn.disconnect()
                    return false
                }
                conn.inputStream.use { netStream ->
                    localEpg.outputStream().use { fileOut ->
                        netStream.copyTo(fileOut)
                    }
                }
                conn.disconnect()
                localEpg.exists() && localEpg.length() > 0L
            } catch (e: Exception) {
                Log.w("IptvEpgSyncStrategy", "Failed downloading XMLTV from $targetUrl: ${e.message}")
                false
            }
        }

        val candidates = buildList {
            if (epgUrlStr.startsWith("http")) add(epgUrlStr)
            val fb = store.epgFallbackUrl.trim()
            if (fb.startsWith("http") && fb != epgUrlStr) add(fb)
            val altDefault = "https://example.invalid/tv/epg.xml"
            if (altDefault !in this) add(altDefault)
        }

        val downloaded = candidates.any { downloadToFile(it) }
        if (!downloaded || !localEpg.exists() || localEpg.length() == 0L) {
            Log.w("IptvEpgSyncStrategy", "All XMLTV download candidates failed (${candidates.joinToString()}); retrying.")
            return Result.retry()
        }

        return try {
            val minEpoch = System.currentTimeMillis() - 12 * 3600 * 1000L
            val parseResult = localEpg.inputStream().use { StreamingXmltvParser.parse(it, minEpochMs = minEpoch) }
            val allowlistRepo = AllowlistRepository(context.filesDir)
            val iptvComponent = ComponentName(context, IptvTvInputService::class.java)
            val epgSyncer = IptvEpgSyncer(context.contentResolver, iptvComponent, allowlistRepo)
            val synced = epgSyncer.syncPrograms(parseResult)
            Log.i("IptvEpgSyncStrategy", "IPTV EPG sync completed with $synced programmes synced.")
            Result.success()
        } catch (e: Exception) {
            Log.e("IptvEpgSyncStrategy", "IPTV EPG parse/sync failed: ${e.message}", e)
            Result.failure()
        }
    }
}

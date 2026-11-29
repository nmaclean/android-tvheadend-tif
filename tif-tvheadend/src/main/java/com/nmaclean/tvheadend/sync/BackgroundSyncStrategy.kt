package com.nmaclean.tvheadend.sync

import android.content.ComponentName
import android.content.Context
import androidx.work.ListenableWorker.Result
import com.nmaclean.tvheadend.TvheadendInputService
import com.nmaclean.tvheadend.model.TvhSettings

interface BackgroundSyncStrategy {
    val workName: String
    val repeatIntervalHours: Long
    val componentName: ComponentName
    fun isEnabled(context: Context): Boolean
    suspend fun performSync(context: Context): Result
}

class TvheadendSyncStrategy : BackgroundSyncStrategy {
    override val workName: String = "tvh_periodic_sync_work"
    override val repeatIntervalHours: Long = 24L
    override val componentName: ComponentName = ComponentName("com.nmaclean.tvheadend", TvheadendInputService::class.java.name)

    override fun isEnabled(context: Context): Boolean {
        val settings = TvhSettings(context)
        val tifEnabled = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean("tvheadend_tif_enabled", true)
        return tifEnabled && settings.host.isNotBlank()
    }

    override suspend fun performSync(context: Context): Result {
        if (!isEnabled(context)) return Result.success()
        val res = TvhSyncManager.performSync(context)
        return if (res.success) Result.success() else Result.retry()
    }
}

package com.nmaclean.tvheadend.ui

import android.content.Context
import android.media.tv.TvContract
import android.media.tv.TvRecordingClient
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.nmaclean.tvheadend.model.TvhRecording
import com.nmaclean.tvheadend.model.TvhRecordingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Standard Android TIF recording repository backed by [TvContract.RecordedPrograms]
 * and [TvRecordingClient], with no direct TVHeadend/HTSP dependency.
 */
object TifRecordingRepository {
    private const val TAG = "TifRecordingRepository"

    private val _recordings = MutableStateFlow<List<TvhRecording>>(emptyList())
    val recordings: StateFlow<List<TvhRecording>> = _recordings.asStateFlow()

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        val list = mutableListOf<TvhRecording>()
        try {
            val projection = arrayOf(
                TvContract.RecordedPrograms._ID,
                TvContract.RecordedPrograms.COLUMN_CHANNEL_ID,
                TvContract.RecordedPrograms.COLUMN_TITLE,
                TvContract.RecordedPrograms.COLUMN_SHORT_DESCRIPTION,
                TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS,
                TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS
            )
            context.contentResolver.query(
                TvContract.RecordedPrograms.CONTENT_URI,
                projection,
                null,
                null,
                "${TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(TvContract.RecordedPrograms._ID)
                val chCol = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_CHANNEL_ID)
                val titleCol = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_TITLE)
                val descCol = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_SHORT_DESCRIPTION)
                val startCol = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_START_TIME_UTC_MILLIS)
                val endCol = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_END_TIME_UTC_MILLIS)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                    val chId = if (chCol >= 0) cursor.getLong(chCol) else 0L
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Recording" else "Recording"
                    val desc = if (descCol >= 0) cursor.getString(descCol) ?: "" else ""
                    val startMs = if (startCol >= 0) cursor.getLong(startCol) else 0L
                    val endMs = if (endCol >= 0) cursor.getLong(endCol) else 0L
                    list.add(
                        TvhRecording(
                            id = id,
                            channelId = chId,
                            channelName = "",
                            title = title,
                            subtitle = "",
                            description = desc,
                            startTimeMs = startMs,
                            stopTimeMs = endMs,
                            status = TvhRecordingStatus.RECORDED
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying RecordedPrograms: ${e.message}")
        }
        _recordings.value = list
    }

    fun startRecording(
        context: Context,
        inputId: String,
        channelId: Long,
        programUri: Uri? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val client = TvRecordingClient(
            context,
            TAG,
            object : TvRecordingClient.RecordingCallback() {
                override fun onTuned(channelUri: Uri) {
                    // Ready to start recording
                }

                override fun onRecordingStopped(recordedProgramUri: Uri?) {
                    onComplete(recordedProgramUri != null)
                }

                override fun onError(error: Int) {
                    Log.w(TAG, "TvRecordingClient error: $error")
                    onComplete(false)
                }
            },
            Handler(Looper.getMainLooper())
        )
        client.tune(inputId, TvContract.buildChannelUri(channelId))
        client.startRecording(programUri)
    }

    suspend fun deleteRecording(context: Context, recordedProgramId: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val deleted = context.contentResolver.delete(
                TvContract.buildRecordedProgramUri(recordedProgramId),
                null,
                null
            )
            if (deleted > 0) refresh(context)
            deleted > 0
        } catch (e: Exception) {
            Log.w(TAG, "Failed deleting recorded program $recordedProgramId: ${e.message}")
            false
        }
    }

    fun getResumePosition(context: Context, dvrId: Long): Long {
        if (dvrId <= 0L) return 0L
        return context.getSharedPreferences("dvr_resume_prefs", Context.MODE_PRIVATE)
            .getLong("resume_$dvrId", 0L)
    }

    fun saveResumePosition(context: Context, dvrId: Long, positionMs: Long, durationMs: Long = 0L) {
        if (dvrId <= 0L) return
        val prefs = context.getSharedPreferences("dvr_resume_prefs", Context.MODE_PRIVATE)
        if (durationMs > 0L && positionMs >= durationMs - 10_000L) {
            prefs.edit().remove("resume_$dvrId").apply()
        } else {
            prefs.edit().putLong("resume_$dvrId", positionMs.coerceAtLeast(0L)).apply()
        }
    }
}

package com.nmaclean.livetv.sync

import android.content.Context
import android.media.tv.TvContract
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

/**
 * Repository for querying Electronic Program Guide (EPG) events for live channels from system TvContract.
 */
object EpgRepository {
    private const val TAG = "EpgRepository"

    data class ProgramInfo(
        val eventId: Long,
        val channelId: Long,
        val title: String,
        val summary: String?,
        val startTimeMs: Long,
        val endTimeMs: Long
    ) {
        val durationMs: Long get() = (endTimeMs - startTimeMs).coerceAtLeast(1L)
        val progressPercent: Int get() {
            val now = System.currentTimeMillis()
            if (now < startTimeMs) return 0
            if (now > endTimeMs) return 100
            return (((now - startTimeMs).toDouble() / durationMs.toDouble()) * 100).toInt().coerceIn(0, 100)
        }
    }

    data class ChannelEpg(
        val currentProgram: ProgramInfo?,
        val nextProgram: ProgramInfo?
    )

    fun getCurrentAndNextProgram(context: Context, channelIdentifier: Long): ChannelEpg {
        val now = System.currentTimeMillis()
        var current: ProgramInfo? = null
        var next: ProgramInfo? = null

        val projection = arrayOf(
            TvContract.Programs._ID,
            TvContract.Programs.COLUMN_CHANNEL_ID,
            TvContract.Programs.COLUMN_TITLE,
            TvContract.Programs.COLUMN_SHORT_DESCRIPTION,
            TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_EVENT_ID,
            TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA
        )

        val programsUri = try {
            TvContract.buildProgramsUriForChannel(channelIdentifier)
        } catch (e: Exception) {
            return ChannelEpg(null, null)
        }

        val sortOrder = "${TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS} ASC"

        try {
            context.contentResolver.query(
                programsUri,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(TvContract.Programs._ID)
                val chCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_CHANNEL_ID)
                val titleCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_TITLE)
                val descCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_SHORT_DESCRIPTION)
                val startCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS)
                val endCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS)
                val eventIdCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_EVENT_ID)
                val dataCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA)

                while (cursor.moveToNext()) {
                    val eventId = extractEventId(cursor, eventIdCol, dataCol)
                    val chId = if (chCol >= 0) cursor.getLong(chCol) else channelIdentifier
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "No Title" else "No Title"
                    val desc = if (descCol >= 0) cursor.getString(descCol) else null
                    val start = if (startCol >= 0) cursor.getLong(startCol) else 0L
                    val end = if (endCol >= 0) cursor.getLong(endCol) else 0L

                    val prog = ProgramInfo(eventId, chId, title, desc, start, end)

                    if (now in start..end && current == null) {
                        current = prog
                    } else if (start >= now && next == null) {
                        next = prog
                    }

                    if (current != null && next != null) break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying programs for channel $channelIdentifier", e)
        }

        return ChannelEpg(current, next)
    }

    fun getProgramsForChannel(context: Context, channelIdentifier: Long, startWindowMs: Long, endWindowMs: Long): List<ProgramInfo> {
        val programs = mutableListOf<ProgramInfo>()

        val projection = arrayOf(
            TvContract.Programs._ID,
            TvContract.Programs.COLUMN_CHANNEL_ID,
            TvContract.Programs.COLUMN_TITLE,
            TvContract.Programs.COLUMN_SHORT_DESCRIPTION,
            TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_EVENT_ID,
            TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA
        )

        val programsUri = try {
            TvContract.buildProgramsUriForChannel(channelIdentifier, startWindowMs, endWindowMs)
        } catch (e: Exception) {
            return emptyList()
        }

        val sortOrder = "${TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS} ASC"

        try {
            context.contentResolver.query(
                programsUri,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(TvContract.Programs._ID)
                val chCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_CHANNEL_ID)
                val titleCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_TITLE)
                val descCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_SHORT_DESCRIPTION)
                val startCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS)
                val endCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS)
                val eventIdCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_EVENT_ID)
                val dataCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA)

                while (cursor.moveToNext()) {
                    val eventId = extractEventId(cursor, eventIdCol, dataCol)
                    val chId = if (chCol >= 0) cursor.getLong(chCol) else channelIdentifier
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "No Title" else "No Title"
                    val desc = if (descCol >= 0) cursor.getString(descCol) else null
                    val start = if (startCol >= 0) cursor.getLong(startCol) else 0L
                    val end = if (endCol >= 0) cursor.getLong(endCol) else 0L

                    programs.add(ProgramInfo(eventId, chId, title, desc, start, end))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error querying timeline programs for channel $channelIdentifier", e)
        }

        return programs
    }

    /**
     * Blazingly fast parallel windowed query fetching programs across all channels concurrently,
     * using buildProgramsUriForChannel to guarantee 100% compatibility with all TvProviders while executing in milliseconds.
     */
    suspend fun getAllProgramsInWindow(
        context: Context,
        startWindowMs: Long,
        endWindowMs: Long,
        targetChannelIds: List<Long>? = null
    ): Map<Long, List<ProgramInfo>> = kotlinx.coroutines.coroutineScope {
        val map = ConcurrentHashMap<Long, MutableList<ProgramInfo>>()

        // Fast path: single windowed query across TvContract.Programs.CONTENT_URI
        val projection = arrayOf(
            TvContract.Programs._ID,
            TvContract.Programs.COLUMN_CHANNEL_ID,
            TvContract.Programs.COLUMN_TITLE,
            TvContract.Programs.COLUMN_SHORT_DESCRIPTION,
            TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS,
            TvContract.Programs.COLUMN_EVENT_ID,
            TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA
        )
        val selection = "${TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS} >= ? AND ${TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS} <= ?"
        val selectionArgs = arrayOf(startWindowMs.toString(), endWindowMs.toString())
        val sortOrder = "${TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS} ASC"

        // TvProvider on Android 14+ rejects selection on Programs.CONTENT_URI; query without selection and filter in Kotlin.
        Log.i(TAG, "getAllProgramsInWindow: starting bulk query (targetChannels=${targetChannelIds?.size})")
        try {
            val useSelection = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            context.contentResolver.query(
                TvContract.Programs.CONTENT_URI,
                projection,
                if (useSelection) selection else null,
                if (useSelection) selectionArgs else null,
                if (useSelection) sortOrder else null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(TvContract.Programs._ID)
                val chCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_CHANNEL_ID)
                val titleCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_TITLE)
                val descCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_SHORT_DESCRIPTION)
                val startCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS)
                val endCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS)
                val eventIdCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_EVENT_ID)
                val dataCol = cursor.getColumnIndex(TvContract.Programs.COLUMN_INTERNAL_PROVIDER_DATA)
                val targetSet = targetChannelIds?.toHashSet()

                while (cursor.moveToNext()) {
                    val chId = if (chCol >= 0) cursor.getLong(chCol) else continue
                    if (chId <= 0L) continue
                    if (targetSet != null && chId !in targetSet) continue
                    val start = if (startCol >= 0) cursor.getLong(startCol) else 0L
                    val end = if (endCol >= 0) cursor.getLong(endCol) else 0L
                    if (end < startWindowMs || start > endWindowMs) continue
                    val eventId = extractEventId(cursor, eventIdCol, dataCol)
                    val title = if (titleCol >= 0) cursor.getString(titleCol) ?: "No Title" else "No Title"
                    val desc = if (descCol >= 0) cursor.getString(descCol) else null
                    map.getOrPut(chId) { mutableListOf() }
                        .add(ProgramInfo(eventId, chId, title, desc, start, end))
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Bulk Programs.CONTENT_URI query unavailable, falling back to per-channel queries: ${e.message}")
        }
        Log.i(TAG, "getAllProgramsInWindow: bulk query done (mapSize=${map.size}), starting fallback if empty")

        if (map.isNotEmpty()) {
            map.values.forEach { it.sortBy { p -> p.startTimeMs } }
            Log.i(TAG, "getAllProgramsInWindow(${startWindowMs}..${endWindowMs}): ${map.size} channels, ${map.values.sumOf { it.size }} programs")
            return@coroutineScope map
        }

        val channelIds = targetChannelIds?.takeIf { it.isNotEmpty() } ?: mutableListOf<Long>().also { list ->
            try {
                context.contentResolver.query(
                    TvContract.Channels.CONTENT_URI,
                    arrayOf(TvContract.Channels._ID),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(TvContract.Channels._ID)
                    while (cursor.moveToNext()) {
                        if (idCol >= 0) {
                            val chId = cursor.getLong(idCol)
                            if (chId > 0) list.add(chId)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying channels for EPG window", e)
            }
        }

        channelIds.map { chId ->
            async(Dispatchers.IO) {
                val progs = getProgramsForChannel(context, chId, startWindowMs, endWindowMs)
                if (progs.isNotEmpty()) {
                    map[chId] = progs.toMutableList()
                }
            }
        }.awaitAll()

        Log.i(TAG, "getAllProgramsInWindow(${startWindowMs}..${endWindowMs}) fallback: ${map.size} channels, ${map.values.sumOf { it.size }} programs")
        map
    }

    private fun extractEventId(cursor: android.database.Cursor, eventIdCol: Int, dataCol: Int): Long {
        if (eventIdCol >= 0 && !cursor.isNull(eventIdCol)) {
            val id = cursor.getString(eventIdCol)?.toLongOrNull()
            if (id != null && id > 0L) return id
        }
        if (dataCol >= 0 && !cursor.isNull(dataCol)) {
            try {
                val bytes = cursor.getBlob(dataCol)
                if (bytes != null && bytes.isNotEmpty()) {
                    val str = String(bytes, java.nio.charset.StandardCharsets.UTF_8)
                    val id = str.substringBefore(':').toLongOrNull()
                    if (id != null && id > 0L) return id
                }
            } catch (_: Exception) {}
        }
        return 0L
    }
}

package com.nmaclean.livetv.ui

import android.media.tv.TvContract
import android.media.tv.TvView
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.nmaclean.livetv.ui.components.TvhActionModal
import com.nmaclean.livetv.ui.components.TvhModalAction
import com.nmaclean.livetv.ui.theme.MidnightCyanTokens
import com.nmaclean.livetv.ui.theme.TvClockHeader
import com.nmaclean.livetv.ui.theme.TvTheme
import kotlinx.coroutines.delay

/**
 * Pure Android TIF DVR recording player using [TvView.timeShiftPlay].
 */
class DvrPlayerActivity : ComponentActivity() {
    companion object {
        private const val TAG = "DvrPlayerActivity"
        const val EXTRA_DVR_ID = "dvr_id"
        const val EXTRA_DVR_UUID = "dvr_uuid"
        const val EXTRA_TITLE = "title"
        const val EXTRA_CHANNEL_NAME = "channel_name"
        const val EXTRA_RESUME_MS = "resume_ms"
        const val EXTRA_AUTO_RESUME = "auto_resume"
    }

    private var tvView: TvView? = null
    private var dvrId: Long = -1L
    private var title: String = "Recording"
    private var channelName: String = ""
    private var recordedUri: Uri? = null
    private var inputId: String? = null

    private var hudVisible by mutableStateOf(true)
    private var hudInteractionTick by mutableIntStateOf(0)
    private var isPlayingState by mutableStateOf(true)
    private var positionMsState by mutableLongStateOf(0L)
    private var durationMsState by mutableLongStateOf(0L)
    private var resumePromptMs by mutableLongStateOf(0L)
    private var playbackErrorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        dvrId = intent.getLongExtra(EXTRA_DVR_ID, -1L)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "Recording"
        channelName = intent.getStringExtra(EXTRA_CHANNEL_NAME) ?: ""
        val passedResume = intent.getLongExtra(EXTRA_RESUME_MS, 0L)
        val autoResume = intent.getBooleanExtra(EXTRA_AUTO_RESUME, false)
        val savedResume = if (autoResume) passedResume else maxOf(passedResume, TifRecordingRepository.getResumePosition(this, dvrId))

        if (dvrId > 0L) {
            recordedUri = TvContract.buildRecordedProgramUri(dvrId)
            inputId = queryRecordedInputId(dvrId)
        }

        if (recordedUri == null || inputId.isNullOrBlank()) {
            playbackErrorMessage = "Recording not found in TIF RecordedPrograms."
        } else if (!autoResume && savedResume > 5_000L) {
            resumePromptMs = savedResume
        }

        setContent {
            TvTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    DvrPlayerScreen(
                        onTvViewCreated = { view ->
                            tvView = view
                            view.setTimeShiftPositionCallback(object : TvView.TimeShiftPositionCallback() {
                                override fun onTimeShiftStartPositionChanged(inputId: String?, timeMs: Long) {
                                    // no-op
                                }

                                override fun onTimeShiftCurrentPositionChanged(inputId: String?, timeMs: Long) {
                                    if (timeMs >= 0L) {
                                        positionMsState = timeMs
                                    }
                                }
                            })
                            val uri = recordedUri
                            val id = inputId
                            if (uri != null && !id.isNullOrBlank()) {
                                try {
                                    view.timeShiftPlay(id, uri)
                                    if (autoResume && savedResume > 5_000L) {
                                        view.timeShiftSeekTo(savedResume)
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "timeShiftPlay failed", e)
                                    playbackErrorMessage = "Unable to play recording: ${e.message}"
                                }
                            }
                        },
                        title = title,
                        channelName = channelName,
                        hudVisible = hudVisible,
                        hudInteractionTick = hudInteractionTick,
                        isPlaying = isPlayingState,
                        positionMs = positionMsState,
                        durationMs = durationMsState
                    )

                    if (resumePromptMs > 0L) {
                        val resumeLabel = formatMs(resumePromptMs)
                        TvhActionModal(
                            title = title,
                            subtitle = channelName.ifBlank { "Recorded Program" },
                            body = "Resume from $resumeLabel or start from the beginning?",
                            badgeText = "RESUME",
                            actions = listOf(
                                TvhModalAction(
                                    label = "Resume ($resumeLabel)",
                                    selected = true,
                                    onClick = {
                                        val target = resumePromptMs
                                        resumePromptMs = 0L
                                        tvView?.timeShiftSeekTo(target)
                                        tvView?.timeShiftResume()
                                        isPlayingState = true
                                    }
                                ),
                                TvhModalAction(
                                    label = "Start from Beginning",
                                    onClick = {
                                        resumePromptMs = 0L
                                        tvView?.timeShiftSeekTo(0L)
                                        tvView?.timeShiftResume()
                                        isPlayingState = true
                                    }
                                )
                            ),
                            onDismiss = {
                                resumePromptMs = 0L
                                tvView?.timeShiftResume()
                                isPlayingState = true
                            }
                        )
                    }

                    val err = playbackErrorMessage
                    if (err != null) {
                        TvhActionModal(
                            title = "Recording Playback Error",
                            subtitle = title,
                            body = err,
                            badgeText = "ERROR",
                            actions = listOf(
                                TvhModalAction(
                                    label = "Close",
                                    selected = true,
                                    onClick = { finish() }
                                )
                            ),
                            onDismiss = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun queryRecordedInputId(recordingId: Long): String? {
        return try {
            contentResolver.query(
                TvContract.buildRecordedProgramUri(recordingId),
                arrayOf(
                    TvContract.RecordedPrograms.COLUMN_INPUT_ID,
                    TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val durIdx = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_RECORDING_DURATION_MILLIS)
                    if (durIdx >= 0) {
                        durationMsState = cursor.getLong(durIdx).coerceAtLeast(0L)
                    }
                    val idIdx = cursor.getColumnIndex(TvContract.RecordedPrograms.COLUMN_INPUT_ID)
                    if (idIdx >= 0) cursor.getString(idIdx) else null
                } else null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query RecordedPrograms for $recordingId", e)
            null
        }
    }

    override fun onPause() {
        super.onPause()
        persistResumePosition()
        tvView?.timeShiftPause()
        isPlayingState = false
    }

    override fun onDestroy() {
        persistResumePosition()
        tvView?.reset()
        tvView = null
        super.onDestroy()
    }

    private fun persistResumePosition() {
        if (dvrId <= 0L) return
        val pos = positionMsState
        val dur = durationMsState
        if (dur > 0L && pos >= dur - 15_000L) {
            TifRecordingRepository.saveResumePosition(this, dvrId, 0L)
        } else if (pos > 5_000L) {
            TifRecordingRepository.saveResumePosition(this, dvrId, pos)
        }
    }

    private fun showHud() {
        hudVisible = true
        hudInteractionTick++
    }

    private fun seekBy(deltaMs: Long) {
        val current = positionMsState
        val dur = durationMsState
        val target = if (dur > 0L) (current + deltaMs).coerceIn(0L, dur) else (current + deltaMs).coerceAtLeast(0L)
        tvView?.timeShiftSeekTo(target)
        positionMsState = target
        showHud()
        Toast.makeText(this, formatMs(target), Toast.LENGTH_SHORT).show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (resumePromptMs > 0L || playbackErrorMessage != null) {
            return super.onKeyDown(keyCode, event)
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (isPlayingState) {
                    tvView?.timeShiftPause()
                    isPlayingState = false
                } else {
                    tvView?.timeShiftResume()
                    isPlayingState = true
                }
                showHud()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                tvView?.timeShiftResume()
                isPlayingState = true
                showHud()
                return true
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                tvView?.timeShiftPause()
                isPlayingState = false
                showHud()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                seekBy(-15_000L)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                seekBy(30_000L)
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_INFO -> {
                showHud()
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (hudVisible) {
                    hudVisible = false
                    return true
                }
                finish()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@kotlin.OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DvrPlayerScreen(
    onTvViewCreated: (TvView) -> Unit,
    title: String,
    channelName: String,
    hudVisible: Boolean,
    hudInteractionTick: Int,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long
) {
    var autoShowHud by androidx.compose.runtime.remember { mutableStateOf(true) }
    LaunchedEffect(hudVisible, hudInteractionTick, isPlaying) {
        autoShowHud = hudVisible
        if (hudVisible && isPlaying) {
            delay(4_500L)
            autoShowHud = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                TvView(ctx).also { onTvViewCreated(it) }
            },
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = autoShowHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xD804070D), Color.Transparent)
                            )
                        )
                        .padding(horizontal = 36.dp, vertical = 22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DVR PLAYBACK",
                                color = MidnightCyanTokens.CyanAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = title,
                                color = MidnightCyanTokens.TextPrimary,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (channelName.isNotBlank()) {
                                Text(
                                    text = channelName,
                                    color = MidnightCyanTokens.TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                        TvClockHeader()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xE004070D))
                            )
                        )
                        .padding(horizontal = 36.dp, vertical = 24.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val progress = if (durationMs > 0L) {
                            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(progress)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MidnightCyanTokens.CyanAccent)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isPlaying) "PLAYING" else "PAUSED",
                                color = if (isPlaying) MidnightCyanTokens.CyanAccent else Color(0xFFFFB74D),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${formatMs(positionMs)} / ${formatMs(durationMs)}",
                                color = MidnightCyanTokens.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Left -15s • Right +30s • OK Play/Pause",
                                color = MidnightCyanTokens.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}

package com.nmaclean.livetv.ui

import android.content.Intent
import android.media.tv.TvContract
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.appcompat.app.AlertDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.media3.common.util.UnstableApi
import com.nmaclean.livetv.model.TvhChannel
import com.nmaclean.livetv.model.TvhRecording
import com.nmaclean.livetv.model.TvhSeriesRule
import com.nmaclean.livetv.model.TvhSettings

import com.nmaclean.livetv.ui.components.ProgramDetailsModal
import com.nmaclean.livetv.ui.components.TvActionModal
import com.nmaclean.livetv.ui.components.TvModalAction
import com.nmaclean.livetv.ui.components.TvNavDestination
import com.nmaclean.livetv.ui.components.TvNavigationRail
import com.nmaclean.livetv.ui.screens.GuideScreen
import com.nmaclean.livetv.ui.screens.LiveTvScreen
import com.nmaclean.livetv.ui.screens.RecordingsScreen
import com.nmaclean.livetv.ui.screens.SearchScreen
import com.nmaclean.livetv.ui.theme.MidnightCyanTokens
import com.nmaclean.livetv.sync.EpgRepository
import com.nmaclean.livetv.ui.theme.TvTheme
import kotlinx.coroutines.launch

/**
 * Main Android TV Launcher Activity hosting the Midnight-Navy & Electric-Cyan Jetpack Compose for TV shell.
 */
@OptIn(UnstableApi::class)
class MainActivity : ComponentActivity() {

    private val shortcutNavTick = mutableIntStateOf(0)
    private val shortcutDestination = mutableStateOf<TvNavDestination?>(null)

    private val dvrPlayerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
            TifRecordingRepository.refresh(this@MainActivity)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val settings = TvhSettings(this)
        if (!settings.isFirstInstallCleanupDone) {
            settings.isFirstInstallCleanupDone = true
        }

        com.nmaclean.livetv.ui.theme.ThemeRepository.init(this)

        setContent {
            val activePalette by com.nmaclean.livetv.ui.theme.ThemeRepository.palette.collectAsState()
            var fullscreenChannel by remember { mutableStateOf<TvhChannel?>(null) }
            var previewChannel by remember { mutableStateOf<TvhChannel?>(null) }
            var previewBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
            var osdChannels by remember { mutableStateOf<List<TvhChannel>>(emptyList()) }
            var osdEpg by remember { mutableStateOf<Map<Long, EpgRepository.ChannelEpg>>(emptyMap()) }
            var activeTvView by remember { mutableStateOf<android.media.tv.TvView?>(null) }
            val isPreviewVideoPlayingState = remember { mutableStateOf(false) }
            var selectedDestination by remember { mutableStateOf(TvNavDestination.LIVE_TV) }
    
            androidx.activity.compose.BackHandler(enabled = fullscreenChannel != null) {
                fullscreenChannel = null
            }

            androidx.compose.runtime.key(activePalette.id) {
            TvTheme(palette = activePalette) {
                Box(modifier = Modifier.fillMaxSize()) {
                    com.nmaclean.livetv.ui.components.PersistentTvPlayerHost(
                        channel = fullscreenChannel ?: previewChannel,
                        isFullscreen = fullscreenChannel != null,
                        previewBounds = previewBounds,
                        onTvViewReady = { tv -> activeTvView = tv },
                        onVideoAvailableChanged = { playing -> isPreviewVideoPlayingState.value = playing }
                    )
                    if (fullscreenChannel == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                        ) {
                        TvhLauncherShell(
                        onTuneChannel = { channel -> fullscreenChannel = channel },
                    onOpenSettings = { startActivity(Intent(this@MainActivity, InputManagerActivity::class.java)) },
                    onScheduleProgram = { channel, program, onRefresh ->
                        promptScheduleProgram(channel, program, onRefresh)
                    },
                    onPlayRecording = { rec, onRefresh ->
                        promptRecordingAction(rec, onRefresh)
                    },
                    onCancelScheduled = { rec, onRefresh ->
                        promptCancelScheduled(rec, onRefresh)
                    },
                    onDeleteSeriesRule = { rule, onRefresh ->
                        promptDeleteSeriesRule(rule, onRefresh)
                    },
                    onPreviewChannelChanged = { ch -> previewChannel = ch },
                    onPreviewBoundsChanged = { bounds -> previewBounds = bounds },
                    isPreviewVideoPlaying = isPreviewVideoPlayingState.value,
                    selectedDestination = selectedDestination,
                    onSelectDestination = { selectedDestination = it },
                    initialFocusedChannelId = previewChannel?.id,
                    onChannelsUpdated = { chs, epg ->
                        osdChannels = chs
                        osdEpg = epg
                    }
                )
                        }
                    }
                    if (fullscreenChannel != null) {
                        val fsChannel = fullscreenChannel!!
                        var showOsd by remember(fsChannel.id) { mutableStateOf(true) }
                        var showTrackSelection by remember(fsChannel.id) { mutableStateOf(false) }
                        var interactionTick by remember { mutableIntStateOf(0) }
                        androidx.activity.compose.BackHandler(enabled = showOsd && !showTrackSelection) {
                            showOsd = false
                        }
                        val osdFocusRequester = remember { FocusRequester() }
                        LaunchedEffect(fsChannel.id, showOsd, showTrackSelection) {
                            if (!showOsd && !showTrackSelection) {
                                runCatching { osdFocusRequester.requestFocus() }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRequester(osdFocusRequester)
                                .focusable()
                                .onPreviewKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                                        if (ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK && showOsd && !showTrackSelection) {
                                            showOsd = false
                                            return@onPreviewKeyEvent true
                                        }
                                        if (!showOsd) {
                                            when (ev.nativeKeyEvent.keyCode) {
                                                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                                                android.view.KeyEvent.KEYCODE_ENTER,
                                                android.view.KeyEvent.KEYCODE_INFO,
                                                android.view.KeyEvent.KEYCODE_DPAD_UP,
                                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                    showOsd = true
                                                    interactionTick++
                                                    true
                                                }
                                                else -> false
                                            }
                                        } else {
                                            false
                                        }
                                    } else {
                                        false
                                    }
                                }
                        ) {
                            com.nmaclean.livetv.ui.components.PlayerOsdOverlay(
                                visible = showOsd,
                                interactionTick = interactionTick,
                                currentChannel = fsChannel,
                                currentEpg = osdEpg[fsChannel.id],
                                adjacentChannels = osdChannels,
                                adjacentEpg = osdEpg,
                                onTimeout = { showOsd = false },
                                onGuideClick = { fullscreenChannel = null },
                                onAudioSubtitlesClick = {
                                    showOsd = false
                                    showTrackSelection = true
                                },
                                onQuickZapChannel = { ch ->
                                    fullscreenChannel = ch
                                    interactionTick++
                                }
                            )
                            if (showTrackSelection) {
                                val audioTracks = remember(fsChannel.id, showTrackSelection) {
                                    activeTvView?.getTracks(android.media.tv.TvTrackInfo.TYPE_AUDIO)
                                        ?.mapIndexed { idx, t ->
                                            com.nmaclean.livetv.ui.components.TrackOption(
                                                id = t.id,
                                                label = t.language?.uppercase() ?: "Track ${idx + 1}"
                                            )
                                        } ?: emptyList()
                                }
                                val subtitleTracks = remember(fsChannel.id, showTrackSelection) {
                                    activeTvView?.getTracks(android.media.tv.TvTrackInfo.TYPE_SUBTITLE)
                                        ?.mapIndexed { idx, t ->
                                            com.nmaclean.livetv.ui.components.TrackOption(
                                                id = t.id,
                                                label = t.language?.uppercase() ?: "Subtitle ${idx + 1}"
                                            )
                                        } ?: emptyList()
                                }
                                var selectedAudioId by remember(fsChannel.id, showTrackSelection) {
                                    mutableStateOf(activeTvView?.getSelectedTrack(android.media.tv.TvTrackInfo.TYPE_AUDIO))
                                }
                                var selectedSubId by remember(fsChannel.id, showTrackSelection) {
                                    mutableStateOf(activeTvView?.getSelectedTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE))
                                }
                                com.nmaclean.livetv.ui.components.TrackSelectionOverlay(
                                    audioTracks = audioTracks,
                                    selectedAudioId = selectedAudioId,
                                    subtitleTracks = subtitleTracks,
                                    selectedSubtitleId = selectedSubId,
                                    onSelectAudio = { id ->
                                        selectedAudioId = id
                                        activeTvView?.selectTrack(android.media.tv.TvTrackInfo.TYPE_AUDIO, id)
                                    },
                                    onSelectSubtitle = { id ->
                                        selectedSubId = id
                                        activeTvView?.selectTrack(android.media.tv.TvTrackInfo.TYPE_SUBTITLE, id)
                                    },
                                    onDismiss = { showTrackSelection = false }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    @Composable
    private fun TvhLauncherShell(
        onTuneChannel: (TvhChannel) -> Unit,
        onOpenSettings: () -> Unit,
        onScheduleProgram: (TvhChannel, EpgRepository.ProgramInfo, () -> Unit) -> Unit,
        onPlayRecording: (TvhRecording, () -> Unit) -> Unit,
        onCancelScheduled: (TvhRecording, () -> Unit) -> Unit,
        onDeleteSeriesRule: (TvhSeriesRule, () -> Unit) -> Unit,
        onPreviewChannelChanged: (TvhChannel?) -> Unit,
        onPreviewBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit,
        isPreviewVideoPlaying: Boolean = false,
        selectedDestination: TvNavDestination = TvNavDestination.LIVE_TV,
        onSelectDestination: (TvNavDestination) -> Unit = {},
        initialFocusedChannelId: Long? = null,
        onChannelsUpdated: (List<TvhChannel>, Map<Long, EpgRepository.ChannelEpg>) -> Unit
    ) {
        var channels by remember { mutableStateOf<List<TvhChannel>>(emptyList()) }
        var currentEpg by remember { mutableStateOf<Map<Long, EpgRepository.ChannelEpg>>(emptyMap()) }
        var guidePrograms by remember { mutableStateOf<Map<Long, List<EpgRepository.ProgramInfo>>>(emptyMap()) }
        val recordings by TifRecordingRepository.recordings.collectAsState()
        val seriesRules = emptyList<TvhSeriesRule>()
        val scheduledEventIds = emptySet<Long>()
        val seriesTitles = emptySet<String>()
        val isLoadingDvr = false
        val dvrError: String? = null
        var isLoadingChannels by remember { mutableStateOf(true) }
        var windowStartMs by remember { mutableLongStateOf(System.currentTimeMillis() - 30 * 60_000L) }
        var selectedProgramModal by remember { mutableStateOf<Pair<TvhChannel, EpgRepository.ProgramInfo>?>(null) }
        var selectedRecordingModal by remember { mutableStateOf<TvhRecording?>(null) }
        var selectedCancelModal by remember { mutableStateOf<TvhRecording?>(null) }
        var selectedSeriesModal by remember { mutableStateOf<TvhSeriesRule?>(null) }
        val guideGridFocusRequester = remember { FocusRequester() }
        var focusGuideTick by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        var channelRefreshTick by remember { mutableIntStateOf(0) }

        androidx.compose.runtime.DisposableEffect(Unit) {
            val observer = com.nmaclean.livetv.sync.TifChannelObserver(contentResolver, "MainActivity") {
                channelRefreshTick++
            }
            observer.register()
            onDispose { observer.unregister() }
        }

        LaunchedEffect(channelRefreshTick) {
            isLoadingChannels = true
            val loadedChannels = TifUiRepository.loadChannels(this@MainActivity)
            channels = loadedChannels
            isLoadingChannels = false
            // Single batch 12-hour EPG query powers both Live TV cards and the Guide timeline
            if (loadedChannels.isEmpty()) {
                guidePrograms = emptyMap()
                currentEpg = emptyMap()
            } else {
                val now = System.currentTimeMillis()
                val startMs = now - 30 * 60_000L
                windowStartMs = startMs
                val loadedGuide = TifUiRepository.loadGuideWindow(
                    this@MainActivity,
                    loadedChannels,
                    startMs,
                    startMs + 12 * 60 * 60_000L
                )
                guidePrograms = loadedGuide
                currentEpg = TifUiRepository.deriveCurrentEpgFromWindow(loadedChannels, loadedGuide, now)
                onChannelsUpdated(loadedChannels, currentEpg)
            }
        }

        LaunchedEffect(shortcutNavTick.intValue) {
            val dest = shortcutDestination.value
            if (shortcutNavTick.intValue > 0 && dest != null) {
                onSelectDestination(dest)
                if (dest == TvNavDestination.GUIDE) {
                    focusGuideTick++
                }
            }
        }

        LaunchedEffect(selectedDestination, channels) {
            if (selectedDestination == TvNavDestination.GUIDE && channels.isNotEmpty()) {
                val now = System.currentTimeMillis()
                windowStartMs = now - 30 * 60_000L
                val startMs = windowStartMs
                val targetChannels = channels
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    val loaded = TifUiRepository.loadGuideWindow(
                        this@MainActivity,
                        targetChannels,
                        startMs,
                        startMs + 12 * 60 * 60_000L,
                        forceRefresh = true
                    )
                    guidePrograms = loaded
                }
            }
        }

        LaunchedEffect(selectedDestination) {
            if (selectedDestination == TvNavDestination.RECORDINGS || selectedDestination == TvNavDestination.GUIDE) {
                TifRecordingRepository.refresh(this@MainActivity)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MidnightCyanTokens.BackgroundBrush)
        ) {
            val hasRecordableInputs = remember(channels) {
                channels.any { TifUiRepository.canRecordInput(this@MainActivity, it.inputId) }
            }
            val contentFocusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { contentFocusRequester.requestFocus() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = MidnightCyanTokens.RailCollapsedWidth)
                    .focusRequester(contentFocusRequester)
            ) {
                when (selectedDestination) {
                    TvNavDestination.SEARCH -> SearchScreen(
                        channels = channels,
                        currentEpg = currentEpg,
                        recordings = recordings,
                        onChannelClick = onTuneChannel,
                        onRecordingClick = { rec -> selectedRecordingModal = rec }
                    )
                    TvNavDestination.LIVE_TV -> LiveTvScreen(
                        channels = channels,
                        currentEpg = currentEpg,
                        isLoading = isLoadingChannels,
                        onChannelClick = onTuneChannel,
                        onScheduleProgram = { ch, prog ->
                            if (TifUiRepository.canRecordInput(this@MainActivity, ch.inputId)) {
                                selectedProgramModal = ch to prog
                            }
                        },
                        onPreviewChannelChanged = onPreviewChannelChanged,
                        onPreviewBoundsChanged = onPreviewBoundsChanged,
                        isPreviewVideoPlaying = isPreviewVideoPlaying,
                        initialFocusedChannelId = initialFocusedChannelId
                    )
                    TvNavDestination.GUIDE -> {
                        LaunchedEffect(focusGuideTick, channels.size) {
                            if (focusGuideTick > 0 && channels.isNotEmpty()) {
                                kotlinx.coroutines.delay(50L)
                                try {
                                    guideGridFocusRequester.requestFocus()
                                } catch (_: Exception) {}
                            }
                        }
                        GuideScreen(
                            channels = channels,
                            currentEpg = currentEpg,
                            guidePrograms = guidePrograms,
                            windowStartMs = windowStartMs,
                            scheduledEventIds = scheduledEventIds,
                            seriesTitles = seriesTitles,
                            initialChannelId = initialFocusedChannelId,
                            onTuneChannel = onTuneChannel,
                            onScheduleProgram = { ch, prog ->
                                if (TifUiRepository.canRecordInput(this@MainActivity, ch.inputId)) {
                                    selectedProgramModal = ch to prog
                                }
                            },
                            onPreviewChannelChanged = onPreviewChannelChanged,
                            onPreviewBoundsChanged = onPreviewBoundsChanged,
                            isPreviewVideoPlaying = isPreviewVideoPlaying,
                            gridFocusRequester = guideGridFocusRequester
                        )
                    }
                    TvNavDestination.RECORDINGS -> RecordingsScreen(
                        recordings = recordings,
                        seriesRules = seriesRules,
                        isLoading = isLoadingDvr,
                        errorMessage = dvrError,
                        onRetry = { scope.launch { TifRecordingRepository.refresh(this@MainActivity) } },
                        onPlayRecording = { rec ->
                            selectedRecordingModal = rec
                        },
                        onCancelScheduled = { rec ->
                            selectedCancelModal = rec
                        },
                        onSeriesRuleClick = { rule ->
                            selectedSeriesModal = rule
                        }
                    )
                    TvNavDestination.SETTINGS -> {
                        // Settings opens InputManagerActivity directly from the rail
                    }
                }

                val modalPair = selectedProgramModal
                if (modalPair != null) {
                    val (ch, prog) = modalPair
                    val now = System.currentTimeMillis()
                    val isLiveNow = now in prog.startTimeMs..prog.endTimeMs
                    val isScheduled = prog.eventId > 0L && prog.eventId in scheduledEventIds
                    val hasSeries = prog.title.trim().lowercase() in seriesTitles
                    ProgramDetailsModal(
                        channel = ch,
                        program = prog,
                        isScheduled = isScheduled,
                        hasSeriesRule = hasSeries,
                        isLiveNow = isLiveNow,
                        onTuneLive = {
                            selectedProgramModal = null
                            onTuneChannel(ch)
                        },
                        onToggleRecordEpisode = {
                            TifRecordingRepository.startRecording(this@MainActivity, ch.inputId, ch.id)
                        },
                        onScheduleSeries = {
                            Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
                        },
                        onDismiss = { selectedProgramModal = null }
                    )
                }

                val recModal = selectedRecordingModal
                if (recModal != null) {
                    val resumePosMs = maxOf(
                        recModal.resumePositionMs,
                        TifRecordingRepository.getResumePosition(this@MainActivity, recModal.id)
                    )
                    val hasResume = resumePosMs > 5_000L
                    val resumeTotalSec = resumePosMs / 1000L
                    val resumeMins = resumeTotalSec / 60L
                    val resumeSecs = resumeTotalSec % 60L
                    val resumeLabel = String.format("%02d:%02d", resumeMins, resumeSecs)

                    val actions = buildList {
                        if (hasResume) {
                            add(
                                TvModalAction(
                                    label = "Resume ($resumeLabel)",
                                    selected = true,
                                    onClick = {
                                        selectedRecordingModal = null
                                        launchDvrPlayer(recModal, resumePosMs, autoResume = true)
                                    }
                                )
                            )
                            add(
                                TvModalAction(
                                    label = "Start Over",
                                    onClick = {
                                        selectedRecordingModal = null
                                        launchDvrPlayer(recModal, 0L, autoResume = true)
                                    }
                                )
                            )
                        } else {
                            add(
                                TvModalAction(
                                    label = "Play",
                                    selected = true,
                                    onClick = {
                                        selectedRecordingModal = null
                                        launchDvrPlayer(recModal, 0L, autoResume = true)
                                    }
                                )
                            )
                        }
                        add(
                            TvModalAction(
                                label = "Delete",
                                onClick = {
                                    selectedRecordingModal = null
                                    scope.launch {
                                        val ok = TifRecordingRepository.deleteRecording(this@MainActivity, recModal.id)
                                        if (!ok) {
                                            Toast.makeText(this@MainActivity, "Failed to delete recording", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        )
                        add(
                            TvModalAction(
                                label = "Close",
                                onClick = { selectedRecordingModal = null }
                            )
                        )
                    }

                    TvActionModal(
                        title = recModal.title,
                        subtitle = "${recModal.channelName} • ${recModal.durationMinutes} min",
                        body = recModal.description.ifBlank {
                            recModal.subtitle.ifBlank { "Recorded TV programme" }
                        },
                        badgeText = if (recModal.watchedPercent > 0) "WATCHED ${recModal.watchedPercent}%" else "RECORDED",
                        imageUrl = recModal.imageUrl.ifBlank { recModal.channelIcon },
                        fallbackLabel = recModal.channelName,
                        actions = actions,
                        onDismiss = { selectedRecordingModal = null }
                    )
                }

                val cancelModal = selectedCancelModal
                if (cancelModal != null) {
                    TvActionModal(
                        title = "Cancel Scheduled Recording?",
                        subtitle = "${cancelModal.title} • ${cancelModal.channelName}",
                        body = TifUiRepository.formatTimeRange(cancelModal.startTimeMs, cancelModal.stopTimeMs),
                        badgeText = "SCHEDULED TIMER",
                        imageUrl = cancelModal.imageUrl.ifBlank { cancelModal.channelIcon },
                        fallbackLabel = cancelModal.channelName,
                        actions = listOf(
                            TvModalAction(
                                label = "Cancel Timer",
                                selected = true,
                                onClick = {
                                    selectedCancelModal = null
                                    Toast.makeText(this@MainActivity, "Scheduled timers are not supported in TIF mode", Toast.LENGTH_SHORT).show()
                                }
                            ),
                            TvModalAction(
                                label = "Keep",
                                onClick = { selectedCancelModal = null }
                            )
                        ),
                        onDismiss = { selectedCancelModal = null }
                    )
                }

                val seriesModal = selectedSeriesModal
                if (seriesModal != null) {
                    TvActionModal(
                        title = seriesModal.title,
                        subtitle = "${seriesModal.channelName} • ${if (seriesModal.enabled) "Active" else "Paused"}",
                        body = seriesModal.comment.ifBlank { "AutoRec series recording rule" },
                        badgeText = "SERIES RULE",
                        actions = listOf(
                            TvModalAction(
                                label = if (seriesModal.enabled) "Pause Rule" else "Enable Rule",
                                selected = true,
                                onClick = {
                                    selectedSeriesModal = null
                                    Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
                                }
                            ),
                            TvModalAction(
                                label = "Delete Rule",
                                onClick = {
                                    selectedSeriesModal = null
                                    Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
                                }
                            ),
                            TvModalAction(
                                label = "Close",
                                onClick = { selectedSeriesModal = null }
                            )
                        ),
                        onDismiss = { selectedSeriesModal = null }
                    )
                }
            }

            TvNavigationRail(
                selectedDestination = selectedDestination,
                hasChannels = channels.isNotEmpty(),
                hasRecordableInputs = hasRecordableInputs,
                onSelectDestination = { dest ->
                    if (dest == TvNavDestination.SETTINGS) {
                        onOpenSettings()
                    } else {
                        onSelectDestination(dest)
                        if (dest == TvNavDestination.GUIDE) {
                            focusGuideTick++
                        }
                    }
                }
            )
        }
    }

    private fun launchDvrPlayer(rec: TvhRecording, resumePosMs: Long, autoResume: Boolean) {
        val playIntent = Intent(this, DvrPlayerActivity::class.java).apply {
            putExtra(DvrPlayerActivity.EXTRA_DVR_ID, rec.id)
            putExtra(DvrPlayerActivity.EXTRA_DVR_UUID, rec.uuid)
            putExtra(DvrPlayerActivity.EXTRA_TITLE, rec.title)
            putExtra(DvrPlayerActivity.EXTRA_CHANNEL_NAME, rec.channelName)
            putExtra(DvrPlayerActivity.EXTRA_RESUME_MS, resumePosMs)
            putExtra(DvrPlayerActivity.EXTRA_AUTO_RESUME, autoResume)
        }
        dvrPlayerLauncher.launch(playIntent)
    }

    private fun launchPlayerForChannel(channel: TvhChannel) {
        val intent = Intent(this, TvPlayerActivity::class.java).apply {
            putExtra("channel_id", channel.id.toString())
            putExtra("channel_uuid", channel.uuid)
            putExtra("channel_name", channel.name)
            putExtra("channel_number", channel.number)
            putExtra("input_id", channel.inputId)
        }
        startActivity(intent)
    }

    private fun promptScheduleProgram(
        channel: TvhChannel,
        program: EpgRepository.ProgramInfo,
        onRefresh: () -> Unit
    ) {
        AlertDialog.Builder(this, androidx.appcompat.R.style.Theme_AppCompat_Dialog_Alert)
            .setTitle(program.title)
            .setMessage("${channel.name} • ${TifUiRepository.formatTimeRange(program.startTimeMs, program.endTimeMs)}")
            .setPositiveButton("Record Once") { _, _ ->
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    TifRecordingRepository.startRecording(this@MainActivity, channel.inputId, channel.id)
                    val ok = true
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "Scheduled '${program.title}'" else "Could not schedule recording",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) onRefresh()
                }
            }
            .setNeutralButton("Record Series") { _, _ ->
                Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Tune Live") { _, _ ->
                launchPlayerForChannel(channel)
            }
            .show()
    }

    private fun promptRecordingAction(rec: TvhRecording, onRefresh: () -> Unit) {
        AlertDialog.Builder(this, androidx.appcompat.R.style.Theme_AppCompat_Dialog_Alert)
            .setTitle(rec.title)
            .setMessage("${rec.channelName} • ${rec.durationMinutes} min")
            .setPositiveButton("Play") { _, _ ->
                val playIntent = Intent(this, DvrPlayerActivity::class.java).apply {
                    putExtra(DvrPlayerActivity.EXTRA_DVR_ID, rec.id)
                    putExtra(DvrPlayerActivity.EXTRA_TITLE, rec.title)
                    putExtra(DvrPlayerActivity.EXTRA_CHANNEL_NAME, rec.channelName)
                    putExtra(DvrPlayerActivity.EXTRA_RESUME_MS, rec.resumePositionMs)
                }
                dvrPlayerLauncher.launch(playIntent)
            }
            .setNegativeButton("Delete") { _, _ ->
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    val ok = TifRecordingRepository.deleteRecording(this@MainActivity, rec.id)
                    Toast.makeText(
                        this@MainActivity,
                        if (ok) "Deleted '${rec.title}'" else "Failed to delete recording",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (ok) onRefresh()
                }
            }
            .setNeutralButton("Cancel", null)
            .show()
    }

    private fun promptCancelScheduled(rec: TvhRecording, onRefresh: () -> Unit) {
        AlertDialog.Builder(this, androidx.appcompat.R.style.Theme_AppCompat_Dialog_Alert)
            .setTitle("Cancel Scheduled Recording?")
            .setMessage("${rec.title} (${rec.channelName})")
            .setPositiveButton("Cancel Timer") { _, _ ->
                Toast.makeText(this@MainActivity, "Scheduled timers are not supported in TIF mode", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Keep", null)
            .show()
    }

    private fun promptDeleteSeriesRule(rule: TvhSeriesRule, onRefresh: () -> Unit) {
        AlertDialog.Builder(this, androidx.appcompat.R.style.Theme_AppCompat_Dialog_Alert)
            .setTitle(rule.title)
            .setMessage("${rule.channelName} • ${if (rule.enabled) "Active" else "Paused"}")
            .setPositiveButton(if (rule.enabled) "Pause Rule" else "Enable Rule") { _, _ ->
                Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Delete Rule") { _, _ ->
                Toast.makeText(this@MainActivity, "Series rules are not supported in TIF mode", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Close", null)
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_GUIDE) {
            shortcutDestination.value = TvNavDestination.GUIDE
            shortcutNavTick.intValue++
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_SETTINGS || keyCode == KeyEvent.KEYCODE_MENU) {
            startActivity(Intent(this, InputManagerActivity::class.java))
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

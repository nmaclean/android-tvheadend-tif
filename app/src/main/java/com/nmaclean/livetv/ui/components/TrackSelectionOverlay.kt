package com.nmaclean.livetv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.nmaclean.livetv.ui.theme.MidnightCyanTokens
import com.nmaclean.livetv.ui.theme.TvPillButton
import com.nmaclean.livetv.ui.theme.focusCyanBorder
import kotlinx.coroutines.delay

data class TrackOption(
    val id: String?,
    val label: String,
    val detail: String = ""
)

/**
 * Midnight-Cyan 10-foot overlay for selecting Audio and Subtitle tracks without AppCompat dialog conflicts.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalTvMaterial3Api::class)
@Composable
fun TrackSelectionOverlay(
    audioTracks: List<TrackOption>,
    selectedAudioId: String?,
    subtitleTracks: List<TrackOption>,
    selectedSubtitleId: String?,
    videoTracks: List<TrackOption> = emptyList(),
    liveStats: com.nmaclean.tvheadend.TvheadendInputService.LiveStreamStats? = null,
    onSelectAudio: (String) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onOpenSubtitleStyle: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firstItemFocusRequester = remember { FocusRequester() }
    var showStreamInfo by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(50L)
        try {
            firstItemFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xD9060A12)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(720.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MidnightCyanTokens.BgGradientTop)
                .padding(28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Audio & Subtitles",
                        color = MidnightCyanTokens.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Select audio language or toggle DVB/closed captions",
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillButton(
                        label = if (showStreamInfo) "Tracks" else "Stream Info",
                        selected = showStreamInfo,
                        onClick = { showStreamInfo = !showStreamInfo }
                    )
                    TvPillButton(
                        label = "Close",
                        selected = false,
                        onClick = onDismiss
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (showStreamInfo) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MidnightCyanTokens.CardBg)
                        .padding(16.dp)
                ) {
                    StreamInfoSection(
                        title = "VIDEO",
                        items = videoTracks.map { "${it.label}${if (it.detail.isNotBlank()) " (${it.detail})" else ""}" },
                        emptyText = "No video stream reported"
                    )
                    StreamInfoSection(
                        title = "AUDIO",
                        items = audioTracks.map {
                            val active = if (it.id != null && it.id == selectedAudioId) " [Selected]" else ""
                            "${it.label}${if (it.detail.isNotBlank()) " (${it.detail})" else ""}$active"
                        },
                        emptyText = "No audio streams reported"
                    )
                    StreamInfoSection(
                        title = "SUBTITLES",
                        items = subtitleTracks.filter { it.id != null }.map {
                            val active = if (it.id == selectedSubtitleId) " [Selected]" else ""
                            "${it.label}${if (it.detail.isNotBlank()) " (${it.detail})" else ""}$active"
                        },
                        emptyText = "No subtitle streams reported"
                    )
                    if (liveStats != null) {
                        val vRate = if (liveStats.videoBitrateKbps > 0) "${liveStats.videoBitrateKbps} kbps" else "N/A"
                        val aRate = if (liveStats.audioBitrateKbps > 0) "${liveStats.audioBitrateKbps} kbps" else "N/A"
                        StreamInfoSection(
                            title = "LIVE STATS",
                            items = listOf(
                                "Video Bitrate: $vRate • Audio Bitrate: $aRate",
                                "Buffer: ${liveStats.bufferedDurationMs} ms • Dropped Frames: ${liveStats.droppedFrames}"
                            ),
                            emptyText = ""
                        )
                    }
                }
            } else {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Audio Column
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AUDIO TRACK",
                        color = MidnightCyanTokens.CyanAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (audioTracks.isEmpty()) {
                        Text(
                            text = "No audio tracks reported",
                            color = MidnightCyanTokens.TextMuted,
                            fontSize = 14.sp
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .heightIn(max = 320.dp)
                                .focusRestorer()
                        ) {
                            itemsIndexed(audioTracks) { index, track ->
                                val isSelected = track.id != null && track.id == selectedAudioId
                                val mod = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier
                                TrackOptionRow(
                                    option = track,
                                    selected = isSelected,
                                    onClick = {
                                        track.id?.let(onSelectAudio)
                                        onDismiss()
                                    },
                                    modifier = mod
                                )
                            }
                        }
                    }
                }

                // Subtitles Column
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SUBTITLES",
                            color = MidnightCyanTokens.CyanAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        if (onOpenSubtitleStyle != null) {
                            TvPillButton(
                                label = "Style ⚙️",
                                selected = false,
                                onClick = onOpenSubtitleStyle
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .heightIn(max = 320.dp)
                            .focusRestorer()
                    ) {
                        itemsIndexed(subtitleTracks) { index, track ->
                            val isSelected = track.id == selectedSubtitleId
                            val mod = if (audioTracks.isEmpty() && index == 0) {
                                Modifier.focusRequester(firstItemFocusRequester)
                            } else {
                                Modifier
                            }
                            TrackOptionRow(
                                option = track,
                                selected = isSelected,
                                onClick = {
                                    onSelectSubtitle(track.id)
                                    onDismiss()
                                },
                                modifier = mod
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
private fun StreamInfoSection(
    title: String,
    items: List<String>,
    emptyText: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = MidnightCyanTokens.CyanAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        if (items.isEmpty()) {
            Text(
                text = emptyText,
                color = MidnightCyanTokens.TextMuted,
                fontSize = 13.sp
            )
        } else {
            items.forEach { line ->
                Text(
                    text = line,
                    color = MidnightCyanTokens.TextPrimary,
                    fontSize = 13.sp
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TrackOptionRow(
    option: TrackOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isFocused) MidnightCyanTokens.CardBgElevated else MidnightCyanTokens.CardBg)
            .focusCyanBorder(isFocused = isFocused, cornerRadius = 10.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.label,
                color = MidnightCyanTokens.TextPrimary,
                fontSize = 15.sp,
                fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (option.detail.isNotBlank()) {
                Text(
                    text = option.detail,
                    color = MidnightCyanTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (selected) MidnightCyanTokens.CyanAccent else Color.Transparent)
        )
    }
}

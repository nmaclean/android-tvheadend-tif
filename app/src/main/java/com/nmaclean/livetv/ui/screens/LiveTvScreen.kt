package com.nmaclean.livetv.ui.screens

import android.media.tv.TvContract
import android.media.tv.TvView
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.nmaclean.livetv.model.TvhChannel
import com.nmaclean.livetv.sync.EpgRepository
import com.nmaclean.livetv.ui.TifUiRepository
import com.nmaclean.livetv.ui.components.CategoryBadge
import com.nmaclean.livetv.ui.components.resolveCategoryBadgeStyle
import com.nmaclean.livetv.ui.theme.MidnightCyanTokens
import com.nmaclean.livetv.ui.theme.TvPillButton
import com.nmaclean.livetv.ui.theme.TvTopBarWithClock
import com.nmaclean.livetv.ui.theme.focusCyanBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 4-column Live TV browser with an inline live-video hero preview & details panel.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalTvMaterial3Api::class)
@Composable
fun LiveTvScreen(
    channels: List<TvhChannel>,
    currentEpg: Map<Long, EpgRepository.ChannelEpg>,
    isLoading: Boolean,
    onChannelClick: (TvhChannel) -> Unit,
    onScheduleProgram: (TvhChannel, EpgRepository.ProgramInfo) -> Unit = { _, _ -> },
    onPreviewChannelChanged: (TvhChannel?) -> Unit = {},
    onPreviewBoundsChanged: (Rect) -> Unit = {},
    isPreviewVideoPlaying: Boolean = false,
    initialFocusedChannelId: Long? = null,
    modifier: Modifier = Modifier
) {
    val categories = TifUiRepository.CHANNEL_CATEGORIES
    var selectedCategoryIdx by remember { mutableIntStateOf(0) }
    val selectedCategory = categories[selectedCategoryIdx]

    val filteredChannels by produceState(
        initialValue = emptyList<TvhChannel>(),
        channels,
        selectedCategory,
        currentEpg
    ) {
        value = withContext(Dispatchers.Default) {
            TifUiRepository.filterChannelsByCategory(channels, selectedCategory, currentEpg)
        }
    }

    var focusedChannel by remember(filteredChannels, initialFocusedChannelId) {
        mutableStateOf(
            filteredChannels.firstOrNull { it.id == initialFocusedChannelId }
                ?: filteredChannels.firstOrNull()
        )
    }
    val gridFocusRequester = remember { FocusRequester() }
    LaunchedEffect(filteredChannels.isNotEmpty()) {
        if (filteredChannels.isNotEmpty()) {
            delay(50L)
            runCatching { gridFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                horizontal = MidnightCyanTokens.OverscanHorizontal,
                vertical = MidnightCyanTokens.OverscanVertical
            )
    ) {
        TvTopBarWithClock(
            pills = categories,
            selectedIndex = selectedCategoryIdx,
            onSelect = { selectedCategoryIdx = it },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        when {
            isLoading && channels.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Loading live channels...",
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            }
            channels.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No inputs configured. Open Settings to configure TVHeadend or IPTV.",
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            }
            filteredChannels.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No channels in $selectedCategory. Check Settings or run a channel scan.",
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 16.sp
                    )
                }
            }
            else -> {
                val activeChannel = focusedChannel ?: filteredChannels.first()
                val activeEpg = currentEpg[activeChannel.id]
                LaunchedEffect(activeChannel.id) {
                    onPreviewChannelChanged(activeChannel)
                }

                LiveTvHeroPanel(
                    channel = activeChannel,
                    epg = activeEpg,
                    fallbackCategory = selectedCategory,
                    onWatchLive = { onChannelClick(activeChannel) },
                    onRecord = {
                        activeEpg?.currentProgram?.let { prog ->
                            onScheduleProgram(activeChannel, prog)
                        }
                    },
                    onSeriesLink = {
                        activeEpg?.currentProgram?.let { prog ->
                            onScheduleProgram(activeChannel, prog)
                        }
                    },
                    onPreviewBoundsChanged = onPreviewBoundsChanged,
                    isPreviewVideoPlaying = isPreviewVideoPlaying
                )

                Spacer(modifier = Modifier.height(12.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .focusRestorer()
                ) {
                    items(
                        items = filteredChannels,
                        key = { it.id }
                    ) { channel ->
                        val epg = currentEpg[channel.id]
                        LiveChannelCard(
                            channel = channel,
                            epg = epg,
                            fallbackCategory = selectedCategory,
                            onFocused = { focusedChannel = channel },
                            onClick = { onChannelClick(channel) },
                            modifier = if (channel.id == activeChannel.id) {
                                Modifier.focusRequester(gridFocusRequester)
                            } else {
                                Modifier
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LiveTvHeroPanel(
    channel: TvhChannel,
    epg: EpgRepository.ChannelEpg?,
    fallbackCategory: String,
    onWatchLive: () -> Unit,
    onRecord: () -> Unit,
    onSeriesLink: () -> Unit,
    onPreviewBoundsChanged: (Rect) -> Unit = {},
    isPreviewVideoPlaying: Boolean = false
) {
    val current = epg?.currentProgram
    val badgeStyle = resolveCategoryBadgeStyle(current?.genre, fallbackCategory)
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(152.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MidnightCyanTokens.CardBg.copy(alpha = 0.72f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
    // 16:9 Inline Live Video Preview (focusable & clickable to go full-screen)
        var previewFocused by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Transparent)
                .drawWithContent {
                    drawRect(Color.Transparent, blendMode = BlendMode.Clear)
                    drawContent()
                }
                .onGloballyPositioned { onPreviewBoundsChanged(it.boundsInRoot()) }
                .focusCyanBorder(previewFocused, cornerRadius = 8.dp)
                .onFocusChanged { previewFocused = it.isFocused }
                .focusable()
                .clickable(onClick = onWatchLive),
            contentAlignment = Alignment.Center
        ) {
            if (channel.icon.isNotBlank()) {
                AsyncImage(
                    model = channel.icon,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .alpha(if (isPreviewVideoPlaying) 0f else 1f)
                )
            } else {
                Text(
                    text = channel.name.take(3).uppercase(),
                    color = MidnightCyanTokens.TextMuted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(if (isPreviewVideoPlaying) 0f else 1f)
                )
            }
        }

        // Programme Details & Quick Actions
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${channel.number} | ${channel.name}",
                    color = MidnightCyanTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = current?.title ?: "Off Air / No Programme Information",
                    color = MidnightCyanTokens.TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (current != null) {
                    val timeWindow = "${timeFormat.format(Date(current.startTimeMs))} - ${timeFormat.format(Date(current.endTimeMs))} (${current.progressPercent}% elapsed)"
                    Text(
                        text = timeWindow,
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                    // Thin cyan progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((current.progressPercent / 100f).coerceIn(0f, 1f))
                                .background(MidnightCyanTokens.CyanAccent)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (badgeStyle != null) {
                        CategoryBadge(
                            label = badgeStyle.label,
                            background = badgeStyle.background,
                            textColor = badgeStyle.textColor
                        )
                    }
                    if (!current?.summary.isNullOrBlank()) {
                        Text(
                            text = current?.summary ?: "",
                            color = MidnightCyanTokens.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvPillButton(
                    label = "Watch Live",
                    selected = true,
                    onClick = onWatchLive
                )
                if (current != null) {
                    TvPillButton(
                        label = "Record",
                        selected = false,
                        onClick = onRecord
                    )
                    TvPillButton(
                        label = "Series Link",
                        selected = false,
                        onClick = onSeriesLink
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineLiveTvPreview(
    channel: TvhChannel,
    modifier: Modifier = Modifier
) {
    val inputId = channel.inputId
    val channelUri = remember(channel.id) {
        runCatching { TvContract.buildChannelUri(channel.id) }.getOrNull()
    }
    if (inputId.isBlank() || channelUri == null) return

    val lifecycleOwner = LocalLifecycleOwner.current
    var isPaused by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isPaused = true
                Lifecycle.Event.ON_RESUME -> {
                    isPaused = false
                    resumeTick++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!isPaused) {
        key(channel.id, resumeTick) {
            var tvViewRef by remember { mutableStateOf<TvView?>(null) }

            LaunchedEffect(channel.id, tvViewRef) {
                val view = tvViewRef ?: return@LaunchedEffect
                delay(300L)
                runCatching {
                    view.tune(inputId, channelUri)
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    runCatching { tvViewRef?.reset() }
                }
            }

            AndroidView(
                factory = { context ->
                    TvView(context).also { tvViewRef = it }
                },
                modifier = modifier
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveChannelCard(
    channel: TvhChannel,
    epg: EpgRepository.ChannelEpg?,
    fallbackCategory: String,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val current = epg?.currentProgram
    val next = epg?.nextProgram
    val badgeStyle = if (current == null) {
        resolveCategoryBadgeStyle("OFF AIR")
    } else {
        resolveCategoryBadgeStyle(current.genre, fallbackCategory)
    }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (isFocused) MidnightCyanTokens.CardBgElevated
                else MidnightCyanTokens.CardBg.copy(alpha = 0.85f)
            )
            .focusCyanBorder(isFocused, cornerRadius = 10.dp)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Row: Logo + Channel Number + Category Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (channel.icon.isNotBlank()) {
                    AsyncImage(
                        model = channel.icon,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
                Text(
                    text = channel.number.toString(),
                    color = MidnightCyanTokens.TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            if (badgeStyle != null) {
                CategoryBadge(
                    label = if (current == null) "OFF AIR" else badgeStyle.label,
                    background = if (current == null) Color(0xFF475569) else badgeStyle.background,
                    textColor = badgeStyle.textColor,
                    fontSize = 8.sp
                )
            }
        }

        // Middle: Current Programme Title + Time Range
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = current?.title ?: channel.name,
                color = MidnightCyanTokens.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (current != null) {
                    "${timeFormat.format(Date(current.startTimeMs))} - ${timeFormat.format(Date(current.endTimeMs))}"
                } else {
                    next?.let { "Programmes start at ${timeFormat.format(Date(it.startTimeMs))}" }
                        ?: "No programme info"
                },
                color = MidnightCyanTokens.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Bottom: Progress Bar + Up Next
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                if (current != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((current.progressPercent / 100f).coerceIn(0f, 1f))
                            .background(MidnightCyanTokens.CyanAccent)
                    )
                }
            }

            Text(
                text = next?.let { "Next: ${it.title}" } ?: "",
                color = MidnightCyanTokens.TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

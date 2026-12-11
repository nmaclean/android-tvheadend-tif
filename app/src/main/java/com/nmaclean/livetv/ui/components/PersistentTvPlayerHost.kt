package com.nmaclean.livetv.ui.components

import android.media.tv.TvContract
import android.media.tv.TvView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nmaclean.livetv.model.TvhChannel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Single persistent TvView host shared between the inline hero preview and full-screen playback.
 * Switching between preview and full-screen for the same channel resizes the surface without
 * resetting or re-tuning the stream.
 */
@Composable
fun PersistentTvPlayerHost(
    channel: TvhChannel?,
    isFullscreen: Boolean,
    previewBounds: Rect?,
    onTvViewReady: (TvView?) -> Unit = {},
    onVideoAvailableChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var tvViewRef by remember { mutableStateOf<TvView?>(null) }
    var isStopped by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    var tunedChannelId by remember { mutableStateOf<Long?>(null) }
    var tunedInputId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    isStopped = true
                    tunedChannelId = null
                    runCatching { tvViewRef?.reset() }
                }
                Lifecycle.Event.ON_START -> {
                    isStopped = false
                    resumeTick++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { tvViewRef?.reset() }
        }
    }

    LaunchedEffect(channel?.id, tvViewRef, isStopped, resumeTick, isFullscreen) {
        if (isStopped) return@LaunchedEffect
        val view = tvViewRef ?: return@LaunchedEffect
        val target = channel
        if (target == null) {
            if (tunedChannelId != null) {
                tunedChannelId = null
                tunedInputId = null
                runCatching { view.reset() }
            }
            return@LaunchedEffect
        }
        if (tunedChannelId == target.id) return@LaunchedEffect

        if (!isFullscreen) {
            delay(60L)
        }
        onVideoAvailableChanged(false)
        val uri = runCatching { TvContract.buildChannelUri(target.id) }.getOrNull() ?: return@LaunchedEffect
        if (target.inputId.isBlank()) return@LaunchedEffect
        runCatching {
            if (tunedInputId != null && tunedInputId != target.inputId) {
                view.reset()
            }
            view.tune(target.inputId, uri)
            tunedChannelId = target.id
            tunedInputId = target.inputId
        }
    }

    val boxModifier = when {
        isFullscreen -> modifier.fillMaxSize()
        channel != null && previewBounds != null && previewBounds.width > 0f && previewBounds.height > 0f -> {
            val widthDp = with(density) { previewBounds.width.toDp() }
            val heightDp = with(density) { previewBounds.height.toDp() }
            modifier
                .offset { IntOffset(previewBounds.left.roundToInt(), previewBounds.top.roundToInt()) }
                .size(widthDp, heightDp)
        }
        else -> modifier.size(0.dp)
    }

    Box(modifier = boxModifier) {
        AndroidView(
            factory = { context ->
                TvView(context).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setCallback(object : TvView.TvInputCallback() {
                        override fun onVideoAvailable(inputId: String) {
                            onVideoAvailableChanged(true)
                        }
                        override fun onVideoUnavailable(inputId: String, reason: Int) {
                            onVideoAvailableChanged(false)
                        }
                    })
                }.also {
                    tvViewRef = it
                    onTvViewReady(it)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

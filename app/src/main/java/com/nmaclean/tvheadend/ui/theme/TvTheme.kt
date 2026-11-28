package com.nmaclean.tvheadend.ui.theme

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Immutable
data class TvPalette(
    val id: String,
    val displayName: String,
    val bgTop: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val modalBg: Color,
    val railBg: Color,
    val railSelectedPill: Color,
    val accent: Color,
    val onAccent: Color,
    val liveBadge: Color,
    val badgeBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val pillSelectedBg: Color,
    val pillSelectedText: Color,
    val divider: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val scrim: Color
)

object ThemePresets {
    val MidnightCyan = TvPalette(
        id = "midnight_cyan",
        displayName = "Midnight Cyan",
        bgTop = Color(0xFF0B1221),
        bgBottom = Color(0xFF060A12),
        surface = Color(0xFF162238),
        surfaceElevated = Color(0xFF1D2D49),
        modalBg = Color(0xFF131E33),
        railBg = Color(0xFF080E1A),
        railSelectedPill = Color(0xFF0E2A40),
        accent = Color(0xFF00E5FF),
        onAccent = Color(0xFF060A12),
        liveBadge = Color(0xFFE50914),
        badgeBg = Color(0xCC060A12),
        textPrimary = Color(0xFFF3F6FC),
        textSecondary = Color(0xFF94A3B8),
        textMuted = Color(0xFF64748B),
        pillSelectedBg = Color(0xFFFFFFFF),
        pillSelectedText = Color(0xFF060A12),
        divider = Color(0xFF1E293B),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFF87171),
        scrim = Color(0xCC060A12)
    )

    val ObsidianAmber = TvPalette(
        id = "obsidian_amber",
        displayName = "Obsidian Amber",
        bgTop = Color(0xFF110E0A),
        bgBottom = Color(0xFF090705),
        surface = Color(0xFF1F1912),
        surfaceElevated = Color(0xFF2B2218),
        modalBg = Color(0xFF19140E),
        railBg = Color(0xFF0C0A07),
        railSelectedPill = Color(0xFF3A2910),
        accent = Color(0xFFFFB300),
        onAccent = Color(0xFF110E0A),
        liveBadge = Color(0xFFE50914),
        badgeBg = Color(0xCC090705),
        textPrimary = Color(0xFFFAF6F0),
        textSecondary = Color(0xFFB8A99A),
        textMuted = Color(0xFF7D6F61),
        pillSelectedBg = Color(0xFFFFFFFF),
        pillSelectedText = Color(0xFF110E0A),
        divider = Color(0xFF2F261C),
        success = Color(0xFF22C55E),
        warning = Color(0xFFFFB300),
        error = Color(0xFFF87171),
        scrim = Color(0xCC090705)
    )

    val EmeraldSlate = TvPalette(
        id = "emerald_slate",
        displayName = "Emerald Slate",
        bgTop = Color(0xFF081410),
        bgBottom = Color(0xFF040B08),
        surface = Color(0xFF11241D),
        surfaceElevated = Color(0xFF183329),
        modalBg = Color(0xFF0D1D17),
        railBg = Color(0xFF060F0C),
        railSelectedPill = Color(0xFF0D3829),
        accent = Color(0xFF10B981),
        onAccent = Color(0xFF040B08),
        liveBadge = Color(0xFFE50914),
        badgeBg = Color(0xCC040B08),
        textPrimary = Color(0xFFF0FDF8),
        textSecondary = Color(0xFF94B8AA),
        textMuted = Color(0xFF5D7D71),
        pillSelectedBg = Color(0xFFFFFFFF),
        pillSelectedText = Color(0xFF040B08),
        divider = Color(0xFF1B362C),
        success = Color(0xFF34D399),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFF87171),
        scrim = Color(0xCC040B08)
    )

    val CrimsonNoir = TvPalette(
        id = "crimson_noir",
        displayName = "Crimson Noir",
        bgTop = Color(0xFF120A0E),
        bgBottom = Color(0xFF090507),
        surface = Color(0xFF21131A),
        surfaceElevated = Color(0xFF2E1A24),
        modalBg = Color(0xFF1A0F14),
        railBg = Color(0xFF0D070A),
        railSelectedPill = Color(0xFF421424),
        accent = Color(0xFFFF4D6D),
        onAccent = Color(0xFF090507),
        liveBadge = Color(0xFFE50914),
        badgeBg = Color(0xCC090507),
        textPrimary = Color(0xFFFDF2F5),
        textSecondary = Color(0xFFB89AA4),
        textMuted = Color(0xFF7A6069),
        pillSelectedBg = Color(0xFFFFFFFF),
        pillSelectedText = Color(0xFF090507),
        divider = Color(0xFF331D27),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFFF758F),
        scrim = Color(0xCC090507)
    )

    val NordicSteel = TvPalette(
        id = "nordic_steel",
        displayName = "Nordic Steel",
        bgTop = Color(0xFF0F1419),
        bgBottom = Color(0xFF090C10),
        surface = Color(0xFF1B232C),
        surfaceElevated = Color(0xFF242F3B),
        modalBg = Color(0xFF161D25),
        railBg = Color(0xFF0B0F14),
        railSelectedPill = Color(0xFF1A3142),
        accent = Color(0xFF7DD3FC),
        onAccent = Color(0xFF090C10),
        liveBadge = Color(0xFFE50914),
        badgeBg = Color(0xCC090C10),
        textPrimary = Color(0xFFF1F5F9),
        textSecondary = Color(0xFF94A3B8),
        textMuted = Color(0xFF64748B),
        pillSelectedBg = Color(0xFFFFFFFF),
        pillSelectedText = Color(0xFF090C10),
        divider = Color(0xFF27323F),
        success = Color(0xFF22C55E),
        warning = Color(0xFFF59E0B),
        error = Color(0xFFF87171),
        scrim = Color(0xCC090C10)
    )

    val all: List<TvPalette> = listOf(
        MidnightCyan,
        ObsidianAmber,
        EmeraldSlate,
        CrimsonNoir,
        NordicSteel
    )

    val default: TvPalette = MidnightCyan

    fun findById(id: String?): TvPalette =
        all.firstOrNull { it.id == id } ?: default
}

val LocalTvPalette = staticCompositionLocalOf { ThemePresets.default }

/**
 * Dynamic design token system for the 10-foot Android TV interface, backed by [ThemeRepository].
 */
object MidnightCyanTokens {
    val BgGradientTop: Color get() = ThemeRepository.currentPalette().bgTop
    val BgGradientBottom: Color get() = ThemeRepository.currentPalette().bgBottom
    val CardBg: Color get() = ThemeRepository.currentPalette().surface
    val CardBgElevated: Color get() = ThemeRepository.currentPalette().surfaceElevated
    val RailBg: Color get() = ThemeRepository.currentPalette().railBg
    val CyanAccent: Color get() = ThemeRepository.currentPalette().accent
    val CyanGlow: Color get() = ThemeRepository.currentPalette().accent.copy(alpha = 0.33f)
    val LiveBadgeRed: Color get() = ThemeRepository.currentPalette().liveBadge
    val WatchedBadgeBg: Color get() = ThemeRepository.currentPalette().badgeBg
    val TextPrimary: Color get() = ThemeRepository.currentPalette().textPrimary
    val TextSecondary: Color get() = ThemeRepository.currentPalette().textSecondary
    val TextMuted: Color get() = ThemeRepository.currentPalette().textMuted
    val PillUnselectedBg: Color get() = ThemeRepository.currentPalette().surface
    val PillSelectedBg: Color get() = ThemeRepository.currentPalette().pillSelectedBg
    val PillSelectedText: Color get() = ThemeRepository.currentPalette().pillSelectedText
    val DividerSubtle: Color get() = ThemeRepository.currentPalette().divider

    val OverscanHorizontal: Dp = 48.dp
    val OverscanVertical: Dp = 24.dp
    val RailCollapsedWidth: Dp = 64.dp
    val RailExpandedWidth: Dp = 164.dp
    val FocusBorderWidth: Dp = 2.dp
    val CardCornerRadius: Dp = 12.dp

    val BackgroundBrush: Brush
        get() = Brush.verticalGradient(
            colors = listOf(BgGradientTop, BgGradientBottom)
        )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTheme(
    palette: TvPalette = ThemeRepository.currentPalette(),
    content: @Composable () -> Unit
) {
    val colorScheme = remember(palette) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.surfaceElevated,
            onSecondary = palette.textPrimary,
            background = palette.bgBottom,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary
        )
    }
    CompositionLocalProvider(LocalTvPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

/**
 * Applies a 2dp electric-cyan border and ambient cyan glow when focused on TV D-pad navigation.
 */
fun Modifier.focusCyanBorder(
    isFocused: Boolean,
    cornerRadius: Dp = MidnightCyanTokens.CardCornerRadius
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return if (isFocused) {
        this.border(
            BorderStroke(MidnightCyanTokens.FocusBorderWidth, MidnightCyanTokens.CyanAccent),
            shape = shape
        )
    } else {
        this
    }
}

/**
 * Reusable top-right clock header rendering current 24-hour time ("18:21") above the full date ("Tuesday, 17 November").
 */
@Composable
fun TvClockHeader(modifier: Modifier = Modifier) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()) }
    val currentDate = remember(nowMs) { Date(nowMs) }

    Column(
        modifier = modifier.widthIn(min = 164.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = timeFormat.format(currentDate),
            color = MidnightCyanTokens.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = dateFormat.format(currentDate),
            color = MidnightCyanTokens.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Interactive 10-foot pill button used for channel categories, DVR tabs, and OSD controls.
 */
@Composable
fun TvhPillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val bgColor = when {
        selected -> MidnightCyanTokens.PillSelectedBg
        isFocused -> MidnightCyanTokens.CardBgElevated
        else -> MidnightCyanTokens.PillUnselectedBg
    }
    val textColor = when {
        selected -> MidnightCyanTokens.PillSelectedText
        else -> MidnightCyanTokens.TextPrimary
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .focusCyanBorder(isFocused = isFocused, cornerRadius = 50.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected || isFocused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Standard top header row combining horizontal pill tabs on the left and [TvClockHeader] on the right.
 */
@Composable
fun TvTopBarWithClock(
    pills: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    firstPillFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(end = 16.dp),
            modifier = Modifier
                .weight(1f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (listState.canScrollForward && size.width > 0f) {
                        val fadePx = 32.dp.toPx().coerceAtMost(size.width)
                        val startFade = ((size.width - fadePx) / size.width).coerceIn(0f, 1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Black,
                                    startFade to Color.Black,
                                    1f to Color.Transparent
                                )
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
        ) {
            itemsIndexed(pills) { index, label ->
                var pillModifier: Modifier = Modifier
                if (index == 0 && firstPillFocusRequester != null) {
                    pillModifier = pillModifier.focusRequester(firstPillFocusRequester)
                }
                if (downFocusRequester != null) {
                    pillModifier = pillModifier.focusProperties { down = downFocusRequester }
                }
                TvhPillButton(
                    label = label,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    modifier = pillModifier
                )
            }
        }
        Spacer(modifier = Modifier.width(24.dp))
        TvClockHeader()
    }
}

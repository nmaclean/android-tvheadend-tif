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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.nmaclean.livetv.ui.theme.MidnightCyanTokens
import com.nmaclean.livetv.ui.theme.SubtitleBgOption
import com.nmaclean.livetv.ui.theme.SubtitleColorOption
import com.nmaclean.livetv.ui.theme.SubtitleEdgeOption
import com.nmaclean.livetv.ui.theme.SubtitleFontSize
import com.nmaclean.livetv.ui.theme.SubtitleStylePreferences
import com.nmaclean.livetv.ui.theme.SubtitleStyleState
import com.nmaclean.livetv.ui.theme.TvPillButton
import com.nmaclean.livetv.ui.theme.focusCyanBorder

/**
 * 10-foot Compose TV Modal for customizing Closed Caption & Subtitle styling (Font Size, Text Color, Background Box, Edge Shadow, Vertical Position).
 * Displays a live preview box at the top.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalTvMaterial3Api::class)
@Composable
fun SubtitleStyleModal(
    currentState: SubtitleStyleState,
    onSave: (SubtitleStyleState) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedFontSize by remember { mutableStateOf(currentState.fontSize) }
    var selectedTextColor by remember { mutableStateOf(currentState.textColor) }
    var selectedBgColor by remember { mutableStateOf(currentState.bgColor) }
    var selectedEdge by remember { mutableStateOf(currentState.edge) }
    var selectedRaised by remember { mutableStateOf(currentState.raisedPosition) }

    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try { firstFocusRequester.requestFocus() } catch (_: Exception) {}
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xE6060A12)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(760.dp)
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
                        text = "Subtitle & Caption Styling",
                        color = MidnightCyanTokens.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Customize text size, color, background opacity, and positioning",
                        color = MidnightCyanTokens.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                TvPillButton(
                    label = "Close",
                    selected = false,
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // LIVE PREVIEW BOX
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF101726)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LIVE VIDEO PREVIEW",
                    color = Color.White.copy(alpha = 0.15f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
                )

                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(selectedBgColor.color)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sample Subtitle: Welcome to Live TV",
                        color = selectedTextColor.color,
                        fontSize = selectedFontSize.sp.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.then(
                            if (selectedEdge == SubtitleEdgeOption.DROP_SHADOW) {
                                Modifier.shadow(4.dp)
                            } else Modifier
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .height(340.dp)
                    .focusRestorer()
            ) {
                // Font Size Section
                item {
                    SubtitleSettingRow(
                        title = "FONT SIZE",
                        options = SubtitleFontSize.entries.map { it.label },
                        selectedIndex = selectedFontSize.ordinal,
                        onSelectIndex = { selectedFontSize = SubtitleFontSize.entries[it] },
                        focusRequester = firstFocusRequester
                    )
                }

                // Text Color Section
                item {
                    SubtitleSettingRow(
                        title = "TEXT COLOR",
                        options = SubtitleColorOption.entries.map { it.label },
                        selectedIndex = selectedTextColor.ordinal,
                        onSelectIndex = { selectedTextColor = SubtitleColorOption.entries[it] }
                    )
                }

                // Background Color Section
                item {
                    SubtitleSettingRow(
                        title = "BACKGROUND BOX",
                        options = SubtitleBgOption.entries.map { it.label },
                        selectedIndex = selectedBgColor.ordinal,
                        onSelectIndex = { selectedBgColor = SubtitleBgOption.entries[it] }
                    )
                }

                // Edge / Shadow Section
                item {
                    SubtitleSettingRow(
                        title = "TEXT SHADOW / OUTLINE",
                        options = SubtitleEdgeOption.entries.map { it.label },
                        selectedIndex = selectedEdge.ordinal,
                        onSelectIndex = { selectedEdge = SubtitleEdgeOption.entries[it] }
                    )
                }

                // Position Section
                item {
                    SubtitleSettingRow(
                        title = "VERTICAL POSITION",
                        options = listOf("Standard (Bottom 24dp)", "Raised (Bottom 60dp)"),
                        selectedIndex = if (selectedRaised) 1 else 0,
                        onSelectIndex = { selectedRaised = (it == 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvPillButton(
                    label = "Save & Apply Style",
                    selected = true,
                    onClick = {
                        val newState = SubtitleStyleState(
                            fontSize = selectedFontSize,
                            textColor = selectedTextColor,
                            bgColor = selectedBgColor,
                            edge = selectedEdge,
                            raisedPosition = selectedRaised
                        )
                        SubtitleStylePreferences.update(
                            context = context,
                            fontSize = selectedFontSize,
                            textColor = selectedTextColor,
                            bgColor = selectedBgColor,
                            edge = selectedEdge,
                            raisedPosition = selectedRaised
                        )
                        onSave(newState)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SubtitleSettingRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    focusRequester: FocusRequester? = null
) {
    Column {
        Text(
            text = title,
            color = MidnightCyanTokens.CyanAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                var isFocused by remember { mutableStateOf(false) }
                val isSelected = index == selectedIndex
                val mod = if (index == 0 && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier

                Box(
                    modifier = mod
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSelected) MidnightCyanTokens.CyanAccent else if (isFocused) MidnightCyanTokens.CardBgElevated else MidnightCyanTokens.CardBg)
                        .focusCyanBorder(isFocused = isFocused, cornerRadius = 8.dp)
                        .onFocusChanged { isFocused = it.isFocused }
                        .clickable { onSelectIndex(index) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) Color(0xFF060A12) else MidnightCyanTokens.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

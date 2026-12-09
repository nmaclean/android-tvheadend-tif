package com.nmaclean.livetv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text

data class CategoryBadgeStyle(
    val label: String,
    val background: Color,
    val textColor: Color = Color.White
)

/**
 * Maps canonical EPG genre strings or channel categories to compact coloured badge styles
 * matching the Live TV and Guide reference design.
 */
fun resolveCategoryBadgeStyle(rawGenre: String?, fallbackCategory: String? = null): CategoryBadgeStyle? {
    val source = rawGenre?.takeIf { it.isNotBlank() }
        ?: fallbackCategory?.takeIf { it.isNotBlank() && !it.equals("All Channels", ignoreCase = true) }
        ?: return null

    val normalized = source
        .substringBefore(",")
        .trim()
        .uppercase()
        .replace("_", " ")

    return when {
        normalized.contains("NEWS") || normalized.contains("CURRENT") ->
            CategoryBadgeStyle("NEWS", Color(0xFFDC2626))
        normalized.contains("DOCUMENTARY") || normalized.contains("DOC") ->
            CategoryBadgeStyle("DOCUMENTARY", Color(0xFF0D9488))
        normalized.contains("COMEDY") ->
            CategoryBadgeStyle("COMEDY", Color(0xFF9333EA))
        normalized.contains("KIDS") || normalized.contains("FAMILY") || normalized.contains("CHILDREN") ->
            CategoryBadgeStyle("KIDS", Color(0xFFD97706))
        normalized.contains("SPORT") ->
            CategoryBadgeStyle("SPORT", Color(0xFF16A34A))
        normalized.contains("MOVIE") || normalized.contains("FILM") || normalized.contains("CINEMA") ->
            CategoryBadgeStyle("MOVIES", Color(0xFFE11D48))
        normalized.contains("FACTUAL") || normalized.contains("CRIME") ->
            CategoryBadgeStyle("FACTUAL", Color(0xFF6366F1))
        normalized.contains("ENTERTAINMENT") || normalized.contains("DRAMA") || normalized.contains("SHOW") ->
            CategoryBadgeStyle("ENTERTAINMENT", Color(0xFF0284C7))
        normalized.contains("MUSIC") ->
            CategoryBadgeStyle("MUSIC", Color(0xFFDB2777))
        else ->
            CategoryBadgeStyle(normalized.take(16), Color(0xFF334155))
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CategoryBadge(
    label: String,
    background: Color,
    textColor: Color = Color.White,
    fontSize: TextUnit = 9.sp,
    modifier: Modifier = Modifier
) {
    Text(
        text = label,
        color = textColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

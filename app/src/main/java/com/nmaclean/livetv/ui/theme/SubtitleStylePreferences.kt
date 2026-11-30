package com.nmaclean.livetv.ui.theme

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.Color
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.preference.PreferenceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SubtitleFontSize(val label: String, val sp: Int) {
    SMALL("Small", 14),
    MEDIUM("Medium", 18),
    LARGE("Large", 22),
    EXTRA_LARGE("Extra Large", 26)
}

enum class SubtitleColorOption(val label: String, val color: Color, val argb: Int) {
    WHITE("White", Color(0xFFFFFFFF), 0xFFFFFFFF.toInt()),
    YELLOW("Yellow", Color(0xFFFFEB3B), 0xFFFFEB3B.toInt()),
    CYAN("Cyan", Color(0xFF00E5FF), 0xFF00E5FF.toInt()),
    GREEN("Green", Color(0xFF00E676), 0xFF00E676.toInt())
}

enum class SubtitleBgOption(val label: String, val color: Color, val argb: Int) {
    SEMI_BLACK("80% Black", Color(0xCC000000), 0xCC000000.toInt()),
    SOLID_BLACK("Solid Black", Color(0xFF000000), 0xFF000000.toInt()),
    DARK_BLUE("Dark Blue", Color(0xCC060A12), 0xCC060A12.toInt()),
    TRANSPARENT("Transparent", Color(0x00000000), 0x00000000.toInt())
}

@OptIn(UnstableApi::class)
enum class SubtitleEdgeOption(val label: String, val type: Int) {
    NONE("None", CaptionStyleCompat.EDGE_TYPE_NONE),
    OUTLINE("Outline", CaptionStyleCompat.EDGE_TYPE_OUTLINE),
    DROP_SHADOW("Drop Shadow", CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW)
}

data class SubtitleStyleState(
    val fontSize: SubtitleFontSize = SubtitleFontSize.MEDIUM,
    val textColor: SubtitleColorOption = SubtitleColorOption.WHITE,
    val bgColor: SubtitleBgOption = SubtitleBgOption.SEMI_BLACK,
    val edge: SubtitleEdgeOption = SubtitleEdgeOption.OUTLINE,
    val raisedPosition: Boolean = false
) {
    @OptIn(UnstableApi::class)
    fun toCaptionStyleCompat(): CaptionStyleCompat {
        return CaptionStyleCompat(
            textColor.argb,
            bgColor.argb,
            0x00000000,
            edge.type,
            0xFF000000.toInt(),
            null
        )
    }
}

object SubtitleStylePreferences {
    private const val PREF_FONT_SIZE = "sub_font_size"
    private const val PREF_TEXT_COLOR = "sub_text_color"
    private const val PREF_BG_COLOR = "sub_bg_color"
    private const val PREF_EDGE = "sub_edge"
    private const val PREF_RAISED = "sub_raised"

    private val _styleFlow = MutableStateFlow(SubtitleStyleState())
    val styleFlow: StateFlow<SubtitleStyleState> = _styleFlow.asStateFlow()

    fun init(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val sizeIdx = prefs.getInt(PREF_FONT_SIZE, SubtitleFontSize.MEDIUM.ordinal)
        val colorIdx = prefs.getInt(PREF_TEXT_COLOR, SubtitleColorOption.WHITE.ordinal)
        val bgIdx = prefs.getInt(PREF_BG_COLOR, SubtitleBgOption.SEMI_BLACK.ordinal)
        val edgeIdx = prefs.getInt(PREF_EDGE, SubtitleEdgeOption.OUTLINE.ordinal)
        val raised = prefs.getBoolean(PREF_RAISED, false)

        _styleFlow.value = SubtitleStyleState(
            fontSize = SubtitleFontSize.entries.getOrElse(sizeIdx) { SubtitleFontSize.MEDIUM },
            textColor = SubtitleColorOption.entries.getOrElse(colorIdx) { SubtitleColorOption.WHITE },
            bgColor = SubtitleBgOption.entries.getOrElse(bgIdx) { SubtitleBgOption.SEMI_BLACK },
            edge = SubtitleEdgeOption.entries.getOrElse(edgeIdx) { SubtitleEdgeOption.OUTLINE },
            raisedPosition = raised
        )
    }

    fun update(
        context: Context,
        fontSize: SubtitleFontSize = _styleFlow.value.fontSize,
        textColor: SubtitleColorOption = _styleFlow.value.textColor,
        bgColor: SubtitleBgOption = _styleFlow.value.bgColor,
        edge: SubtitleEdgeOption = _styleFlow.value.edge,
        raisedPosition: Boolean = _styleFlow.value.raisedPosition
    ) {
        val newState = SubtitleStyleState(fontSize, textColor, bgColor, edge, raisedPosition)
        _styleFlow.value = newState

        PreferenceManager.getDefaultSharedPreferences(context).edit().apply {
            putInt(PREF_FONT_SIZE, fontSize.ordinal)
            putInt(PREF_TEXT_COLOR, textColor.ordinal)
            putInt(PREF_BG_COLOR, bgColor.ordinal)
            putInt(PREF_EDGE, edge.ordinal)
            putBoolean(PREF_RAISED, raisedPosition)
            apply()
        }
    }
}

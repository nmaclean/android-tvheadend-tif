package com.nmaclean.tvheadend.ui.theme

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ThemePreferences internal constructor(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun getSelectedThemeId(): String =
        prefs.getString(KEY_THEME_ID, ThemePresets.default.id) ?: ThemePresets.default.id

    fun getSelectedPalette(): TvPalette = ThemePresets.findById(getSelectedThemeId())

    fun saveThemeId(themeId: String): TvPalette {
        val resolved = ThemePresets.findById(themeId)
        prefs.edit().putString(KEY_THEME_ID, resolved.id).apply()
        return resolved
    }

    companion object {
        private const val PREFS_NAME = "tvh_theme_prefs"
        private const val KEY_THEME_ID = "selected_theme_id"
    }
}

/**
 * Process-wide observable theme state so changing themes in Settings updates MainActivity immediately.
 */
object ThemeRepository {
    private val _palette = MutableStateFlow(ThemePresets.default)
    val palette: StateFlow<TvPalette> = _palette.asStateFlow()

    fun init(context: Context) {
        _palette.value = ThemePreferences(context).getSelectedPalette()
    }

    fun selectTheme(context: Context, themeId: String) {
        _palette.value = ThemePreferences(context).saveThemeId(themeId)
    }

    fun currentPalette(): TvPalette = _palette.value
}

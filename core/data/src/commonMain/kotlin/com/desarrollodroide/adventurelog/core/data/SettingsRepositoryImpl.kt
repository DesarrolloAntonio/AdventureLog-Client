package com.desarrollodroide.adventurelog.core.data

import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import com.desarrollodroide.adventurelog.core.domain.repository.SettingsRepository
import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Implementation of SettingsRepository using multiplatform-settings
 */
class SettingsRepositoryImpl(
    private val settings: Settings
) : SettingsRepository {

    // Lazy initialization of StateFlows
    private val _themeMode by lazy { MutableStateFlow(getThemeModeFromSettings()) }
    private val _useDynamicColors by lazy { MutableStateFlow(getUseDynamicColorsFromSettings()) }

    init {
        // A "compact view" setting was stored and exposed for years and never read by any screen.
        // It is gone; this deletes the value an older build left behind.
        settings.remove(KEY_LEGACY_COMPACT_VIEW)
    }

    override suspend fun clearAll() {
        settings.clear()
        resetStateFlows()
    }
    
    private fun resetStateFlows() {
        _themeMode.value = ThemeMode.AUTO
        _useDynamicColors.value = false
    }

    override fun getThemeMode(): StateFlow<ThemeMode> = _themeMode
    
    override suspend fun setThemeMode(themeMode: ThemeMode) {
        settings.putInt(KEY_THEME_MODE, themeMode.ordinal)
        _themeMode.value = themeMode
    }
    
    private fun getThemeModeFromSettings(): ThemeMode {
        val ordinal = settings.getIntOrNull(KEY_THEME_MODE) ?: ThemeMode.AUTO.ordinal
        return ThemeMode.values().getOrElse(ordinal) { ThemeMode.AUTO }
    }

    override fun getUseDynamicColors(): StateFlow<Boolean> = _useDynamicColors
    
    override suspend fun setUseDynamicColors(useDynamicColors: Boolean) {
        settings.putBoolean(KEY_USE_DYNAMIC_COLORS, useDynamicColors)
        _useDynamicColors.value = useDynamicColors
    }
    
    /**
     * Off unless asked for. Material You takes its palette from the phone's wallpaper, which means
     * that with this on the app has no colour of its own: it was showing lavender on a device whose
     * wallpaper was lavender, while #006973 - the colour of its own icon - never appeared. Someone
     * who prefers the app to match their phone can still turn it on; the switch stays.
     */
    private fun getUseDynamicColorsFromSettings(): Boolean {
        return settings.getBoolean(KEY_USE_DYNAMIC_COLORS, false)
    }
    
    /**
     * Extension function to get a String value or null if not present
     */
    private fun Settings.getStringOrNull(key: String): String? {
        return try {
            getString(key, "")
        } catch (e: NoSuchElementException) {
            null
        }
    }
    
    /**
     * Extension function to get an Int value or null if not present
     */
    private fun Settings.getIntOrNull(key: String): Int? {
        return try {
            getInt(key, 0)
        } catch (e: NoSuchElementException) {
            null
        }
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_USE_DYNAMIC_COLORS = "use_dynamic_colors"
        private const val KEY_LEGACY_COMPACT_VIEW = "compact_view"
    }
}
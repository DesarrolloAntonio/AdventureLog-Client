package com.desarrollodroide.adventurelog.core.domain.repository

import com.desarrollodroide.adventurelog.core.constants.ThemeMode
import kotlinx.coroutines.flow.StateFlow

/**
 * Repository for managing application settings and preferences.
 * This repository handles app theme, UI preferences, and other settings.
 */
interface SettingsRepository {

    /**
     * Clears all settings and preferences
     */
    suspend fun clearAll()
    
    /**
     * Gets the current theme mode as an observable StateFlow
     * @return StateFlow of current ThemeMode
     */
    fun getThemeMode(): StateFlow<ThemeMode>
    
    /**
     * Sets the application theme mode
     * @param themeMode The theme mode to apply
     */
    suspend fun setThemeMode(themeMode: ThemeMode)
    
    /**
     * Gets whether dynamic colors are enabled as an observable StateFlow
     * @return StateFlow of the dynamic colors setting
     */
    fun getUseDynamicColors(): StateFlow<Boolean>
    
    /**
     * Sets whether to use dynamic colors
     * @param useDynamicColors True to enable dynamic colors, false otherwise
     */
    suspend fun setUseDynamicColors(useDynamicColors: Boolean)
}
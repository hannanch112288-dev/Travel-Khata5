package com.example.ui.theme

import android.content.Context

enum class AppThemeMode(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode")
}

object ThemePreferences {
    private const val PREFS_NAME = "travel_khata_theme_prefs"
    private const val KEY_THEME_MODE = "app_theme_mode"

    @Volatile
    private var cachedMode: AppThemeMode? = null

    fun getThemeMode(context: Context): AppThemeMode {
        cachedMode?.let { return it }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.name) ?: AppThemeMode.LIGHT.name
        val mode = runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.LIGHT)
        cachedMode = mode
        return mode
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        cachedMode = mode
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, mode.name)
            .commit()
    }
}

package com.tvkids.app.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val dailyLimitMinutes: Int = 45, // 0 = unlimited
    val sessionEpisodeLimit: Int = 3, // 0 = unlimited
    val autoPlayNext: Boolean = true,
    val autoScanOnLaunch: Boolean = true,
    val tmdbEnabled: Boolean = false,
    val tmdbApiKey: String = "",
    val parentPin: String = "" // optional: empty = no PIN gate
)

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("tv_kids_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        dailyLimitMinutes = prefs.getInt(KEY_DAILY_LIMIT_MINUTES, 45),
        sessionEpisodeLimit = prefs.getInt(KEY_SESSION_EPISODE_LIMIT, 3),
        autoPlayNext = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true),
        autoScanOnLaunch = prefs.getBoolean(KEY_AUTO_SCAN_ON_LAUNCH, true),
        tmdbEnabled = prefs.getBoolean(KEY_TMDB_ENABLED, false),
        tmdbApiKey = prefs.getString(KEY_TMDB_API_KEY, "") ?: "",
        parentPin = prefs.getString(KEY_PARENT_PIN, "") ?: ""
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putInt(KEY_DAILY_LIMIT_MINUTES, next.dailyLimitMinutes)
            .putInt(KEY_SESSION_EPISODE_LIMIT, next.sessionEpisodeLimit)
            .putBoolean(KEY_AUTO_PLAY_NEXT, next.autoPlayNext)
            .putBoolean(KEY_AUTO_SCAN_ON_LAUNCH, next.autoScanOnLaunch)
            .putBoolean(KEY_TMDB_ENABLED, next.tmdbEnabled)
            .putString(KEY_TMDB_API_KEY, next.tmdbApiKey.trim())
            .putString(KEY_PARENT_PIN, next.parentPin.trim())
            .apply()
        _settings.value = next
    }

    companion object {
        private const val KEY_DAILY_LIMIT_MINUTES = "daily_limit_minutes"
        private const val KEY_SESSION_EPISODE_LIMIT = "session_episode_limit"
        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_AUTO_SCAN_ON_LAUNCH = "auto_scan_on_launch"
        private const val KEY_TMDB_ENABLED = "tmdb_enabled"
        private const val KEY_TMDB_API_KEY = "tmdb_api_key"
        private const val KEY_PARENT_PIN = "parent_pin"
    }
}

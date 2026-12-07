package com.tvkids.app.data

import com.tvkids.app.data.db.WatchStatsDao
import com.tvkids.app.data.db.WatchStatsEntity
import com.tvkids.app.data.prefs.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LimitReachedReason {
    DAILY_TIME,
    SESSION_EPISODES
}

class WatchLimitManager(private val watchStatsDao: WatchStatsDao) {

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun observeTodayStats(): Flow<WatchStatsEntity> {
        val key = todayKey()
        return watchStatsDao.observeByDate(key).map { it ?: WatchStatsEntity(dateKey = key) }
    }

    suspend fun getTodayStats(): WatchStatsEntity {
        val key = todayKey()
        return watchStatsDao.getByDate(key) ?: WatchStatsEntity(dateKey = key)
    }

    suspend fun addWatchedSeconds(deltaSeconds: Long): WatchStatsEntity {
        val current = getTodayStats()
        val updated = current.copy(watchedSeconds = current.watchedSeconds + deltaSeconds)
        watchStatsDao.upsert(updated)
        return updated
    }

    suspend fun incrementCompletedEpisodes(): WatchStatsEntity {
        val current = getTodayStats()
        val updated = current.copy(completedEpisodes = current.completedEpisodes + 1)
        watchStatsDao.upsert(updated)
        return updated
    }

    suspend fun resetToday() {
        watchStatsDao.clearDate(todayKey())
    }

    suspend fun grantExtraMinutes(extraMinutes: Int) {
        val current = getTodayStats()
        val reducedSeconds = (current.watchedSeconds - extraMinutes * 60L).coerceAtLeast(0L)
        watchStatsDao.upsert(current.copy(watchedSeconds = reducedSeconds))
    }

    fun isDailyTimeExceeded(stats: WatchStatsEntity, settings: AppSettings): Boolean {
        if (settings.dailyLimitMinutes <= 0) return false
        return stats.watchedSeconds >= settings.dailyLimitMinutes * 60L
    }

    fun isSessionEpisodeExceeded(sessionCompletedEpisodes: Int, settings: AppSettings): Boolean {
        if (settings.sessionEpisodeLimit <= 0) return false
        return sessionCompletedEpisodes >= settings.sessionEpisodeLimit
    }

    fun remainingMinutesToday(stats: WatchStatsEntity, settings: AppSettings): Int? {
        if (settings.dailyLimitMinutes <= 0) return null
        val limitSeconds = settings.dailyLimitMinutes * 60L
        val remaining = (limitSeconds - stats.watchedSeconds).coerceAtLeast(0L)
        return ((remaining + 59L) / 60L).toInt()
    }
}

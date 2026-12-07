package com.tvkids.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tvkids.app.TvKidsApplication
import com.tvkids.app.data.LimitReachedReason
import com.tvkids.app.data.db.EpisodeEntity
import com.tvkids.app.data.db.MediaCategory
import com.tvkids.app.data.db.MediaSourceEntity
import com.tvkids.app.data.db.ShowEntity
import com.tvkids.app.data.db.WatchStatsEntity
import com.tvkids.app.data.prefs.AppSettings
import com.tvkids.app.smb.SmbClientManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Home : AppScreen
    data class ShowDetail(val showId: Long) : AppScreen
    data class Player(val showId: Long, val episodeId: Long) : AppScreen
    data object Settings : AppScreen
}

enum class HomeTab(val label: String) {
    HOME("首页"),
    KIDS("少儿"),
    ANIME("动漫"),
    DRAMA("电视剧")
}

data class ScanUiState(
    val isScanning: Boolean = false,
    val statusText: String = ""
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TvKidsApplication
    val database = app.database
    val preferences = app.preferences
    val watchLimitManager = app.watchLimitManager

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedTab = MutableStateFlow(HomeTab.HOME)
    val selectedTab: StateFlow<HomeTab> = _selectedTab.asStateFlow()

    private val _scanState = MutableStateFlow(ScanUiState())
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _sessionEpisodesWatched = MutableStateFlow(0)
    val sessionEpisodesWatched: StateFlow<Int> = _sessionEpisodesWatched.asStateFlow()

    private val _restLimitReason = MutableStateFlow<LimitReachedReason?>(null)
    val restLimitReason: StateFlow<LimitReachedReason?> = _restLimitReason.asStateFlow()

    val settings: StateFlow<AppSettings> = preferences.settings

    val sources: StateFlow<List<MediaSourceEntity>> = database.mediaSourceDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allShows: StateFlow<List<ShowEntity>> = database.showDao()
        .observeAll()
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyWatchedShows: StateFlow<List<ShowEntity>> = database.showDao()
        .observeRecentlyWatched()
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val kidsShows: StateFlow<List<ShowEntity>> = database.showDao()
        .observeByCategory(MediaCategory.KIDS.name)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val animeShows: StateFlow<List<ShowEntity>> = database.showDao()
        .observeByCategory(MediaCategory.ANIME.name)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dramaShows: StateFlow<List<ShowEntity>> = database.showDao()
        .observeByCategory(MediaCategory.DRAMA.name)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todayStats: StateFlow<WatchStatsEntity> = watchLimitManager
        .observeTodayStats()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            WatchStatsEntity(dateKey = watchLimitManager.todayKey())
        )

    init {
        viewModelScope.launch {
            delay(800L)
            if (settings.value.autoScanOnLaunch) {
                val existingSources = withContext(Dispatchers.IO) {
                    database.mediaSourceDao().getAll()
                }
                if (existingSources.isNotEmpty()) {
                    scanAllSources()
                }
            }
        }
    }

    fun selectTab(tab: HomeTab) {
        _selectedTab.value = tab
    }

    fun openHome() {
        _currentScreen.value = AppScreen.Home
    }

    fun openShowDetail(showId: Long) {
        _currentScreen.value = AppScreen.ShowDetail(showId)
    }

    fun openSettings() {
        _currentScreen.value = AppScreen.Settings
    }

    fun openPlayer(showId: Long, episodeId: Long) {
        val stats = todayStats.value
        val cfg = settings.value
        if (watchLimitManager.isDailyTimeExceeded(stats, cfg)) {
            _restLimitReason.value = LimitReachedReason.DAILY_TIME
            return
        }
        if (watchLimitManager.isSessionEpisodeExceeded(_sessionEpisodesWatched.value, cfg)) {
            _restLimitReason.value = LimitReachedReason.SESSION_EPISODES
            return
        }
        _currentScreen.value = AppScreen.Player(showId = showId, episodeId = episodeId)
    }

    fun observeShow(showId: Long): Flow<ShowEntity?> = database.showDao().observeById(showId)

    fun observeEpisodes(showId: Long): Flow<List<EpisodeEntity>> = database.episodeDao().observeByShow(showId)

    fun saveEpisodeProgress(
        showId: Long,
        episodeId: Long,
        positionMs: Long,
        durationMs: Long,
        markCompleted: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val completed = markCompleted || (durationMs > 0L && positionMs >= (durationMs * 0.92f).toLong())
            database.episodeDao().updateProgress(
                episodeId = episodeId,
                positionMs = if (completed) 0L else positionMs,
                durationMs = durationMs,
                isCompleted = completed,
                timestamp = now
            )
            database.showDao().updateWatchState(
                showId = showId,
                timestamp = now,
                episodeId = episodeId
            )
        }
    }

    fun recordPlaybackTick(deltaSeconds: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = watchLimitManager.addWatchedSeconds(deltaSeconds)
            if (watchLimitManager.isDailyTimeExceeded(updated, settings.value)) {
                _restLimitReason.value = LimitReachedReason.DAILY_TIME
            }
        }
    }

    fun onEpisodeCompleted(): Boolean {
        val nextCount = _sessionEpisodesWatched.value + 1
        _sessionEpisodesWatched.value = nextCount
        viewModelScope.launch(Dispatchers.IO) {
            watchLimitManager.incrementCompletedEpisodes()
        }
        val cfg = settings.value
        if (watchLimitManager.isDailyTimeExceeded(todayStats.value, cfg)) {
            _restLimitReason.value = LimitReachedReason.DAILY_TIME
            return true
        }
        if (watchLimitManager.isSessionEpisodeExceeded(nextCount, cfg)) {
            _restLimitReason.value = LimitReachedReason.SESSION_EPISODES
            return true
        }
        return false
    }

    fun dismissRestLimitAndGrantMore(extraMinutes: Int = 15) {
        viewModelScope.launch(Dispatchers.IO) {
            watchLimitManager.grantExtraMinutes(extraMinutes)
        }
        _sessionEpisodesWatched.value = 0
        _restLimitReason.value = null
    }

    fun closeRestOverlayAndReturnHome() {
        _restLimitReason.value = null
        _currentScreen.value = AppScreen.Home
    }

    fun resetTodayWatchStats() {
        viewModelScope.launch(Dispatchers.IO) {
            watchLimitManager.resetToday()
        }
        _sessionEpisodesWatched.value = 0
        _restLimitReason.value = null
    }

    fun addSourceAndScan(source: MediaSourceEntity) {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val existing = database.mediaSourceDao().getAll().firstOrNull {
                    it.type == source.type &&
                        it.localPath == source.localPath &&
                        it.smbHost == source.smbHost &&
                        it.smbShare == source.smbShare &&
                        it.smbPath == source.smbPath
                }
                if (existing != null) {
                    val updated = source.copy(id = existing.id)
                    database.mediaSourceDao().update(updated)
                    updated
                } else {
                    val insertedId = database.mediaSourceDao().insert(source)
                    source.copy(id = insertedId)
                }
            }
            scanSingleSource(saved)
        }
    }

    fun deleteSource(source: MediaSourceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            database.mediaSourceDao().delete(source)
        }
    }

    fun testSmbConnection(source: MediaSourceEntity, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SmbClientManager.testConnection(source)
            }
            result.fold(
                onSuccess = { count -> onResult(true, "连接成功！目录下共有 $count 个项目") },
                onFailure = { err -> onResult(false, "连接失败：${err.message ?: err.javaClass.simpleName}") }
            )
        }
    }

    fun scanAllSources() {
        if (_scanState.value.isScanning) return
        viewModelScope.launch {
            _scanState.value = ScanUiState(isScanning = true, statusText = "准备扫描全部视频源...")
            val summary = app.mediaScanner.scanAll(settings.value) { msg ->
                _scanState.value = ScanUiState(isScanning = true, statusText = msg)
            }
            val message = buildString {
                append("扫描完成：${summary.showsFound} 部剧集，${summary.episodesFound} 集视频")
                if (summary.errors.isNotEmpty()) {
                    append("（${summary.errors.joinToString("; ")}）")
                }
            }
            _scanState.value = ScanUiState(isScanning = false, statusText = message)
        }
    }

    fun scanSingleSource(source: MediaSourceEntity) {
        if (_scanState.value.isScanning) return
        viewModelScope.launch {
            _scanState.value = ScanUiState(isScanning = true, statusText = "正在扫描：${source.name}...")
            val summary = app.mediaScanner.scanSource(source, settings.value) { msg ->
                _scanState.value = ScanUiState(isScanning = true, statusText = msg)
            }
            val message = if (summary.errors.isNotEmpty()) {
                summary.errors.joinToString("; ")
            } else {
                "「${source.name}」扫描完成：${summary.showsFound} 部剧集，${summary.episodesFound} 集"
            }
            _scanState.value = ScanUiState(isScanning = false, statusText = message)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        preferences.update(transform)
    }
}

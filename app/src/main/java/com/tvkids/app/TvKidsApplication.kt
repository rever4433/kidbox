package com.tvkids.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tvkids.app.data.WatchLimitManager
import com.tvkids.app.data.db.AppDatabase
import com.tvkids.app.data.prefs.AppPreferences
import com.tvkids.app.scanner.MediaScanner

class TvKidsApplication : Application(), ImageLoaderFactory {
    lateinit var database: AppDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var mediaScanner: MediaScanner
        private set
    lateinit var watchLimitManager: WatchLimitManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        preferences = AppPreferences(this)
        mediaScanner = MediaScanner(this, database)
        watchLimitManager = WatchLimitManager(database.watchStatsDao())
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_posters"))
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }
}

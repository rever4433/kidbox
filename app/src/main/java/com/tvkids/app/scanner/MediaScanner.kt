package com.tvkids.app.scanner

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.tvkids.app.data.db.AppDatabase
import com.tvkids.app.data.db.EpisodeEntity
import com.tvkids.app.data.db.MediaSourceEntity
import com.tvkids.app.data.db.ShowEntity
import com.tvkids.app.data.db.SourceType
import com.tvkids.app.data.prefs.AppSettings
import com.tvkids.app.smb.SmbClientManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

data class ScanSummary(
    val sourcesScanned: Int,
    val showsFound: Int,
    val episodesFound: Int,
    val errors: List<String> = emptyList()
)

class MediaScanner(
    private val context: Context,
    private val database: AppDatabase
) {
    private val posterCacheDir: File = File(context.filesDir, "posters").apply { mkdirs() }

    suspend fun scanAll(
        settings: AppSettings,
        onProgress: (String) -> Unit = {}
    ): ScanSummary = withContext(Dispatchers.IO) {
        val sources = database.mediaSourceDao().getAll()
        var totalShows = 0
        var totalEpisodes = 0
        val errors = mutableListOf<String>()

        for (source in sources) {
            onProgress("正在扫描：${source.name}...")
            val result = scanSourceInternal(source, settings, onProgress)
            totalShows += result.showsFound
            totalEpisodes += result.episodesFound
            errors += result.errors
        }

        ScanSummary(
            sourcesScanned = sources.size,
            showsFound = totalShows,
            episodesFound = totalEpisodes,
            errors = errors
        )
    }

    suspend fun scanSource(
        source: MediaSourceEntity,
        settings: AppSettings,
        onProgress: (String) -> Unit = {}
    ): ScanSummary = withContext(Dispatchers.IO) {
        scanSourceInternal(source, settings, onProgress)
    }

    private suspend fun scanSourceInternal(
        source: MediaSourceEntity,
        settings: AppSettings,
        onProgress: (String) -> Unit
    ): ScanSummary {
        return try {
            val discoveredShows = when (source.sourceType) {
                SourceType.LOCAL -> discoverLocalShows(source)
                SourceType.SMB -> discoverSmbShows(source)
            }

            val showDao = database.showDao()
            val episodeDao = database.episodeDao()
            val seenShowFolderPaths = mutableSetOf<String>()
            var totalEpisodes = 0

            for (candidate in discoveredShows) {
                if (candidate.videos.isEmpty()) continue
                seenShowFolderPaths.add(candidate.folderPath)
                onProgress("整理剧集：${candidate.title}")

                val existingShow = showDao.findBySourceAndFolder(source.id, candidate.folderPath)
                var posterLocalPath = existingShow?.posterLocalPath.orEmpty()
                var posterUrl = existingShow?.posterUrl.orEmpty()
                var overview = existingShow?.overview.orEmpty()

                // 1. Offline poster discovery
                if (candidate.posterSourcePath != null) {
                    if (source.sourceType == SourceType.LOCAL) {
                        posterLocalPath = candidate.posterSourcePath
                    } else {
                        val cachedPoster = File(
                            posterCacheDir,
                            "smb_${source.id}_${abs(candidate.folderPath.hashCode())}.jpg"
                        )
                        if (!cachedPoster.exists() || cachedPoster.length() == 0L) {
                            SmbClientManager.downloadSmallFile(source, candidate.posterSourcePath, cachedPoster)
                        }
                        if (cachedPoster.exists() && cachedPoster.length() > 0L) {
                            posterLocalPath = cachedPoster.absolutePath
                        }
                    }
                }

                // 2. Local video frame thumbnail fallback if no poster image found
                if (posterLocalPath.isBlank() && source.sourceType == SourceType.LOCAL) {
                    val firstVideo = candidate.videos.first()
                    val thumbFile = File(
                        posterCacheDir,
                        "thumb_${source.id}_${abs(candidate.folderPath.hashCode())}.jpg"
                    )
                    if (!thumbFile.exists() || thumbFile.length() == 0L) {
                        extractLocalThumbnail(firstVideo.filePath, thumbFile)
                    }
                    if (thumbFile.exists() && thumbFile.length() > 0L) {
                        posterLocalPath = thumbFile.absolutePath
                    }
                }

                // 3. Optional online TMDB scraping (when enabled and API key/token provided)
                var resolvedTitle = candidate.title
                if (settings.tmdbEnabled && settings.tmdbApiKey.isNotBlank() &&
                    (posterUrl.isBlank() || overview.isBlank())
                ) {
                    val tmdb = TmdbScraper.fetchMetadata(candidate.title, settings.tmdbApiKey)
                    if (tmdb != null) {
                        if (tmdb.localizedTitle.isNotBlank()) {
                            resolvedTitle = tmdb.localizedTitle
                        }
                        if (overview.isBlank() && tmdb.overview.isNotBlank()) {
                            overview = tmdb.overview
                        }
                        if (posterUrl.isBlank() && tmdb.posterUrl.isNotBlank()) {
                            posterUrl = tmdb.posterUrl
                        }
                    }
                }

                val showId = if (existingShow != null) {
                    showDao.update(
                        existingShow.copy(
                            category = source.category,
                            title = if (resolvedTitle != candidate.title) resolvedTitle else existingShow.title,
                            overview = overview,
                            posterLocalPath = posterLocalPath,
                            posterUrl = posterUrl,
                            episodeCount = candidate.videos.size
                        )
                    )
                    existingShow.id
                } else {
                    showDao.insert(
                        ShowEntity(
                            sourceId = source.id,
                            category = source.category,
                            title = resolvedTitle,
                            folderPath = candidate.folderPath,
                            overview = overview,
                            posterLocalPath = posterLocalPath,
                            posterUrl = posterUrl,
                            episodeCount = candidate.videos.size,
                            accentColorSeed = abs(resolvedTitle.hashCode())
                        )
                    )
                }

                // Sync episodes while preserving watch progress
                val sortedVideos = candidate.videos.sortedWith(
                    compareBy<DiscoveredVideo> { it.episodeNumber }.thenBy { it.fileName.lowercase() }
                )
                val seenEpisodePaths = mutableSetOf<String>()
                for ((index, video) in sortedVideos.withIndex()) {
                    seenEpisodePaths.add(video.filePath)
                    val epNum = if (video.episodeNumber in 1..9999) video.episodeNumber else index + 1
                    val existingEp = episodeDao.findByShowAndPath(showId, video.filePath)
                    if (existingEp != null) {
                        episodeDao.update(
                            existingEp.copy(
                                title = video.displayTitle(epNum),
                                episodeNumber = epNum,
                                fileName = video.fileName
                            )
                        )
                    } else {
                        episodeDao.insert(
                            EpisodeEntity(
                                showId = showId,
                                sourceId = source.id,
                                sourceType = source.type,
                                title = video.displayTitle(epNum),
                                episodeNumber = epNum,
                                fileName = video.fileName,
                                filePath = video.filePath
                            )
                        )
                    }
                    totalEpisodes++
                }

                // Remove episodes whose files were deleted
                val existingEpisodes = episodeDao.getByShow(showId)
                for (oldEp in existingEpisodes) {
                    if (oldEp.filePath !in seenEpisodePaths) {
                        episodeDao.delete(oldEp)
                    }
                }
            }

            // Remove shows that no longer exist in this source
            val existingShows = showDao.getBySourceId(source.id)
            for (oldShow in existingShows) {
                if (oldShow.folderPath !in seenShowFolderPaths) {
                    showDao.delete(oldShow)
                }
            }

            database.mediaSourceDao().updateLastScanned(source.id, System.currentTimeMillis())
            ScanSummary(
                sourcesScanned = 1,
                showsFound = seenShowFolderPaths.size,
                episodesFound = totalEpisodes
            )
        } catch (e: Exception) {
            android.util.Log.e("TvKidsScanner", "Scan failed for ${source.name}", e)
            ScanSummary(
                sourcesScanned = 1,
                showsFound = 0,
                episodesFound = 0,
                errors = listOf("${source.name}: ${e.message ?: "扫描失败"}")
            )
        }
    }

    private data class DiscoveredVideo(
        val fileName: String,
        val filePath: String,
        val episodeNumber: Int
    ) {
        fun displayTitle(resolvedNumber: Int): String {
            val base = fileName.substringBeforeLast('.')
            return if (base.length <= 24) {
                "第 $resolvedNumber 集 · $base"
            } else {
                "第 $resolvedNumber 集"
            }
        }
    }

    private data class DiscoveredShow(
        val title: String,
        val folderPath: String,
        val posterSourcePath: String?,
        val videos: List<DiscoveredVideo>
    )

    private fun discoverLocalShows(source: MediaSourceEntity): List<DiscoveredShow> {
        val root = File(source.localPath)
        if (!root.exists() || !root.isDirectory) {
            throw IllegalStateException("本地目录不存在或无访问权限：${source.localPath}")
        }

        val children = root.listFiles()?.filter { !it.name.startsWith(".") } ?: emptyList()
        val shows = mutableListOf<DiscoveredShow>()

        // Subfolders -> each subfolder is a show
        val subDirs = children.filter { it.isDirectory }.sortedBy { it.name.lowercase() }
        for (dir in subDirs) {
            val videos = collectLocalVideos(dir, maxDepth = 2)
            if (videos.isNotEmpty()) {
                val poster = findLocalPoster(dir)
                shows.add(
                    DiscoveredShow(
                        title = dir.name,
                        folderPath = dir.absolutePath,
                        posterSourcePath = poster?.absolutePath,
                        videos = videos
                    )
                )
            }
        }

        // Loose video files directly in root folder:
        // If multiple files look like episodes of one series, group them; otherwise treat each as a standalone movie/video.
        val looseVideos = children
            .filter { it.isFile && isVideoFile(it.name) }
            .map { file ->
                DiscoveredVideo(
                    fileName = file.name,
                    filePath = file.absolutePath,
                    episodeNumber = parseEpisodeNumber(file.name)
                )
            }
        if (looseVideos.isNotEmpty()) {
            val looksEpisodic = looseVideos.size > 1 && looseVideos.all { it.episodeNumber in 1..9999 }
            if (looksEpisodic) {
                shows.add(
                    DiscoveredShow(
                        title = source.name,
                        folderPath = root.absolutePath,
                        posterSourcePath = findLocalPoster(root)?.absolutePath,
                        videos = looseVideos
                    )
                )
            } else {
                for (video in looseVideos) {
                    shows.add(
                        DiscoveredShow(
                            title = cleanStandaloneTitle(video.fileName),
                            folderPath = video.filePath,
                            posterSourcePath = null,
                            videos = listOf(video.copy(episodeNumber = 1))
                        )
                    )
                }
            }
        }

        return shows
    }

    private fun collectLocalVideos(dir: File, maxDepth: Int): List<DiscoveredVideo> {
        val result = mutableListOf<DiscoveredVideo>()
        val files = dir.listFiles()?.filter { !it.name.startsWith(".") } ?: return result
        for (item in files) {
            if (item.isFile && isVideoFile(item.name)) {
                result.add(
                    DiscoveredVideo(
                        fileName = item.name,
                        filePath = item.absolutePath,
                        episodeNumber = parseEpisodeNumber(item.name)
                    )
                )
            } else if (item.isDirectory && maxDepth > 0) {
                result.addAll(collectLocalVideos(item, maxDepth - 1))
            }
        }
        return result
    }

    private fun findLocalPoster(dir: File): File? {
        val files = dir.listFiles()?.filter { it.isFile } ?: return null
        val preferred = files.firstOrNull { isPreferredPosterName(it.name) }
        if (preferred != null) return preferred
        return files.firstOrNull { isImageFile(it.name) }
    }

    private fun discoverSmbShows(source: MediaSourceEntity): List<DiscoveredShow> {
        val rootPath = SmbClientManager.normalizeSmbPath(source.smbPath)
        val entries = SmbClientManager.listEntries(source, rootPath)
        val shows = mutableListOf<DiscoveredShow>()

        val subDirs = entries.filter { it.isDirectory }.sortedBy { it.name.lowercase() }
        for (dir in subDirs) {
            val (videos, posterPath) = collectSmbVideosAndPoster(source, dir.relativePath, maxDepth = 1)
            if (videos.isNotEmpty()) {
                shows.add(
                    DiscoveredShow(
                        title = dir.name,
                        folderPath = dir.relativePath,
                        posterSourcePath = posterPath,
                        videos = videos
                    )
                )
            }
        }

        val looseVideos = entries
            .filter { !it.isDirectory && isVideoFile(it.name) }
            .map { entry ->
                DiscoveredVideo(
                    fileName = entry.name,
                    filePath = entry.relativePath,
                    episodeNumber = parseEpisodeNumber(entry.name)
                )
            }
        if (looseVideos.isNotEmpty()) {
            val looksEpisodic = looseVideos.size > 1 && looseVideos.all { it.episodeNumber in 1..9999 }
            if (looksEpisodic) {
                val rootPoster = entries.firstOrNull { !it.isDirectory && isPreferredPosterName(it.name) }?.relativePath
                    ?: entries.firstOrNull { !it.isDirectory && isImageFile(it.name) }?.relativePath
                shows.add(
                    DiscoveredShow(
                        title = source.name,
                        folderPath = rootPath.ifEmpty { "__root__" },
                        posterSourcePath = rootPoster,
                        videos = looseVideos
                    )
                )
            } else {
                for (video in looseVideos) {
                    shows.add(
                        DiscoveredShow(
                            title = cleanStandaloneTitle(video.fileName),
                            folderPath = video.filePath,
                            posterSourcePath = null,
                            videos = listOf(video.copy(episodeNumber = 1))
                        )
                    )
                }
            }
        }

        return shows
    }

    private fun collectSmbVideosAndPoster(
        source: MediaSourceEntity,
        dirPath: String,
        maxDepth: Int
    ): Pair<List<DiscoveredVideo>, String?> {
        val entries = SmbClientManager.listEntries(source, dirPath)
        val videos = mutableListOf<DiscoveredVideo>()
        var posterPath: String? = entries
            .firstOrNull { !it.isDirectory && isPreferredPosterName(it.name) }?.relativePath
            ?: entries.firstOrNull { !it.isDirectory && isImageFile(it.name) }?.relativePath

        for (entry in entries) {
            if (!entry.isDirectory && isVideoFile(entry.name)) {
                videos.add(
                    DiscoveredVideo(
                        fileName = entry.name,
                        filePath = entry.relativePath,
                        episodeNumber = parseEpisodeNumber(entry.name)
                    )
                )
            } else if (entry.isDirectory && maxDepth > 0) {
                val (childVideos, childPoster) = collectSmbVideosAndPoster(source, entry.relativePath, maxDepth - 1)
                videos.addAll(childVideos)
                if (posterPath == null && childPoster != null) {
                    posterPath = childPoster
                }
            }
        }
        return videos to posterPath
    }

    private fun extractLocalThumbnail(videoPath: String, outFile: File) {
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(videoPath)
            val bitmap = retriever.getFrameAtTime(5_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bitmap != null) {
                outFile.parentFile?.mkdirs()
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                }
                bitmap.recycle()
            }
        }
        runCatching { retriever.release() }
    }

    companion object {
        private val VIDEO_EXTENSIONS = setOf(
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "ts", "m4v", "rmvb", "mpg", "mpeg", "3gp"
        )
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private val POSTER_NAMES = setOf("poster", "cover", "folder", "thumb", "thumbnail", "banner")

        fun isVideoFile(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in VIDEO_EXTENSIONS
        }

        fun isImageFile(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in IMAGE_EXTENSIONS
        }

        fun isPreferredPosterName(name: String): Boolean {
            if (!isImageFile(name)) return false
            val base = name.substringBeforeLast('.').lowercase()
            return base in POSTER_NAMES
        }

        fun cleanStandaloneTitle(fileName: String): String {
            val base = fileName.substringBeforeLast('.')
            val cleaned = base
                .replace(Regex("[\\[\\]（）()【】]"), " ")
                .replace(Regex("(?i)\\b(2160p|1080p|720p|4k|uhd|bluray|web-dl|itunes|hdr|x265|x264|h\\.265|h\\.264|10bit|truehd|atmos|ddp|5\\.1|7\\.1|4audios?|cmct|hds|dreamhd)\\b.*"), "")
                .replace('.', ' ')
                .replace('_', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifBlank { base }
        }

        fun parseEpisodeNumber(fileName: String): Int {
            val base = fileName.substringBeforeLast('.')
            val patterns = listOf(
                Regex("(?i)S\\d{1,2}E(\\d{1,4})"),
                Regex("(?i)\\bEP?\\s*(\\d{1,4})\\b"),
                Regex("第\\s*(\\d{1,4})\\s*[集话話回期]"),
                Regex("(?i)[\\s._\\-\\[\\(](\\d{1,3})[\\s._\\-\\]\\)]"),
                Regex("(\\d{1,3})$")
            )
            for (regex in patterns) {
                val match = regex.find(base)
                if (match != null) {
                    val number = match.groupValues[1].toIntOrNull()
                    if (number != null && number in 1..9999) {
                        return number
                    }
                }
            }
            return 99999
        }
    }
}

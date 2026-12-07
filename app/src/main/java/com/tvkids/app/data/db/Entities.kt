package com.tvkids.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MediaCategory(val displayName: String) {
    KIDS("少儿"),
    ANIME("动漫"),
    DRAMA("电视剧");

    companion object {
        fun fromString(value: String): MediaCategory =
            entries.firstOrNull { it.name == value } ?: KIDS
    }
}

enum class SourceType {
    LOCAL,
    SMB;

    companion object {
        fun fromString(value: String): SourceType =
            entries.firstOrNull { it.name == value } ?: LOCAL
    }
}

@Entity(tableName = "media_sources")
data class MediaSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String, // MediaCategory.name
    val type: String, // SourceType.name
    val localPath: String = "",
    val smbHost: String = "",
    val smbPort: Int = 445,
    val smbShare: String = "",
    val smbPath: String = "",
    val smbUsername: String = "",
    val smbPassword: String = "",
    val smbDomain: String = "",
    val lastScannedAt: Long = 0L
) {
    val mediaCategory: MediaCategory get() = MediaCategory.fromString(category)
    val sourceType: SourceType get() = SourceType.fromString(type)

    fun displayLocation(): String = when (sourceType) {
        SourceType.LOCAL -> localPath
        SourceType.SMB -> buildString {
            append("smb://")
            append(smbHost)
            if (smbPort != 445) append(":$smbPort")
            append("/").append(smbShare)
            if (smbPath.isNotBlank()) {
                append("/").append(smbPath.trim('/'))
            }
        }
    }
}

@Entity(
    tableName = "shows",
    foreignKeys = [
        ForeignKey(
            entity = MediaSourceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sourceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["sourceId"]),
        Index(value = ["category"]),
        Index(value = ["sourceId", "folderPath"], unique = true)
    ]
)
data class ShowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val category: String, // MediaCategory.name
    val title: String,
    val folderPath: String,
    val overview: String = "",
    val posterLocalPath: String = "",
    val posterUrl: String = "",
    val episodeCount: Int = 0,
    val accentColorSeed: Int = 0,
    val lastWatchedAt: Long = 0L,
    val lastWatchedEpisodeId: Long = 0L
) {
    val mediaCategory: MediaCategory get() = MediaCategory.fromString(category)

    fun effectivePosterModel(): Any? = when {
        posterLocalPath.isNotBlank() -> java.io.File(posterLocalPath)
        posterUrl.isNotBlank() -> posterUrl
        else -> null
    }
}

@Entity(
    tableName = "episodes",
    foreignKeys = [
        ForeignKey(
            entity = ShowEntity::class,
            parentColumns = ["id"],
            childColumns = ["showId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["showId"]),
        Index(value = ["showId", "filePath"], unique = true)
    ]
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val showId: Long,
    val sourceId: Long,
    val sourceType: String, // SourceType.name
    val title: String,
    val episodeNumber: Int,
    val fileName: String,
    val filePath: String,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastWatchedAt: Long = 0L
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Entity(tableName = "watch_stats")
data class WatchStatsEntity(
    @PrimaryKey val dateKey: String, // yyyy-MM-dd
    val watchedSeconds: Long = 0L,
    val completedEpisodes: Int = 0
)

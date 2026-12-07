package com.tvkids.app.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.tvkids.app.data.db.EpisodeEntity
import com.tvkids.app.data.db.MediaSourceDao
import com.tvkids.app.data.db.SourceType
import com.tvkids.app.smb.SmbDataSource
import java.io.File

@OptIn(UnstableApi::class)
class RoutingDataSource(
    private val defaultDataSource: DataSource,
    private val smbDataSource: DataSource
) : DataSource {

    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        defaultDataSource.addTransferListener(transferListener)
        smbDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == SmbDataSource.SCHEME) {
            smbDataSource
        } else {
            defaultDataSource
        }
        active = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return active?.read(buffer, offset, length) ?: -1
    }

    override fun getUri(): Uri? = active?.uri

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }

    class Factory(
        context: Context,
        sourceDao: MediaSourceDao
    ) : DataSource.Factory {
        private val defaultFactory = DefaultDataSource.Factory(context.applicationContext)
        private val smbFactory = SmbDataSource.Factory(sourceDao)

        override fun createDataSource(): DataSource {
            return RoutingDataSource(
                defaultDataSource = defaultFactory.createDataSource(),
                smbDataSource = smbFactory.createDataSource()
            )
        }
    }
}

object KidsPlayerFactory {

    @OptIn(UnstableApi::class)
    fun create(context: Context, sourceDao: MediaSourceDao): ExoPlayer {
        val dataSourceFactory = RoutingDataSource.Factory(context, sourceDao)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 40_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_200
            )
            .setTargetBufferBytes(32 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
    }

    fun buildMediaItem(episode: EpisodeEntity, externalSubtitleFile: File? = null): MediaItem {
        val uri = when (SourceType.fromString(episode.sourceType)) {
            SourceType.SMB -> SmbDataSource.buildUri(episode.sourceId, episode.filePath)
            SourceType.LOCAL -> Uri.fromFile(File(episode.filePath))
        }
        val builder = MediaItem.Builder().setUri(uri)
        if (externalSubtitleFile != null && externalSubtitleFile.exists()) {
            val mimeType = when (externalSubtitleFile.extension.lowercase()) {
                "srt" -> MimeTypes.APPLICATION_SUBRIP
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                "vtt" -> MimeTypes.TEXT_VTT
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(externalSubtitleFile))
                .setMimeType(mimeType)
                .setLanguage("zh")
                .setLabel("在线字幕")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }
        return builder.build()
    }
}

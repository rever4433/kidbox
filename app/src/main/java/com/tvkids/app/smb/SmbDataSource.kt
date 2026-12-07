package com.tvkids.app.smb

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.tvkids.app.data.db.MediaSourceDao
import com.tvkids.app.data.db.MediaSourceEntity
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * High-throughput, seek-safe Media3 DataSource for SMB2/3 streaming:
 * 1. Small initial chunk (64 KB) for instant MP4 moov / MKV header probing, then ramps up to
 *    1 MB chunks into a 6 MB background prefetch queue for smooth 4K BluRay playback.
 * 2. NEVER interrupts an active smbj socket read if the handle will be pooled (interrupting smbj
 *    corrupts its transport and causes SOURCE_ERROR on the next MP4 moov seek!).
 * 3. Automatically reconnects once if a reused handle was dropped by the SMB server.
 */
@OptIn(UnstableApi::class)
class SmbDataSource(
    private val sourceDao: MediaSourceDao
) : BaseDataSource(/* isNetwork = */ true) {

    private class PrefetchChunk(
        val data: ByteArray,
        val length: Int,
        val isEof: Boolean = false,
        val error: Throwable? = null
    )

    private var currentUri: Uri? = null
    private var currentKey: String? = null
    private var currentSourceId: Long = -1L
    private var currentRelativePath: String? = null
    private var handle: SmbFileHandle? = null
    private var reusedFromPool: Boolean = false
    private var handleHealthy: Boolean = true
    private var fileOffset: Long = 0L
    private var bytesRemaining: Long = 0L
    private var opened: Boolean = false

    // Async prefetch pipeline
    private var chunkQueue: ArrayBlockingQueue<PrefetchChunk>? = null
    private var prefetchThread: Thread? = null
    @Volatile
    private var prefetchCancelled: Boolean = false

    private var activeChunk: ByteArray? = null
    private var activeChunkOffset: Int = 0
    private var activeChunkLength: Int = 0

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val uri = dataSpec.uri
        currentUri = uri

        val sourceId = uri.host?.toLongOrNull()
            ?: throw IOException("Invalid SMB source URI: $uri")
        val relativePath = uri.getQueryParameter("path")
            ?: throw IOException("Missing SMB file path in URI: $uri")

        val key = "$sourceId:$relativePath"
        val (openedHandle, fromPool) = acquireHandle(key, sourceId, relativePath, allowPool = true)
        handle = openedHandle
        currentKey = key
        currentSourceId = sourceId
        currentRelativePath = relativePath
        reusedFromPool = fromPool
        handleHealthy = true

        val fileLength = openedHandle.fileSize
        if (dataSpec.position > fileLength) {
            throw IOException("Seek position ${dataSpec.position} beyond EOF $fileLength")
        }

        fileOffset = dataSpec.position
        bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            min(dataSpec.length, fileLength - fileOffset)
        } else {
            fileLength - fileOffset
        }

        startPrefetch(openedHandle, fileOffset, bytesRemaining)

        opened = true
        transferStarted(dataSpec)
        Log.d(TAG, "Opened SMB stream pos=$fileOffset len=$bytesRemaining reused=$fromPool file=$relativePath")
        return bytesRemaining
    }

    private fun startPrefetch(smbHandle: SmbFileHandle, startOffset: Long, totalToRead: Long) {
        stopPrefetch(closeHandleIfBusy = false)
        val queue = ArrayBlockingQueue<PrefetchChunk>(PREFETCH_CHUNKS)
        chunkQueue = queue
        prefetchCancelled = false
        activeChunk = null
        activeChunkOffset = 0
        activeChunkLength = 0

        val worker = Thread({
            var offset = startOffset
            var remaining = totalToRead
            var isFirstChunk = true
            try {
                while (!prefetchCancelled && remaining > 0L) {
                    val targetChunkSize = if (isFirstChunk) FIRST_CHUNK_SIZE else CHUNK_SIZE
                    val desired = min(targetChunkSize.toLong(), remaining).toInt()
                    val buf = ByteArray(desired)
                    var filled = 0
                    val minFill = if (isFirstChunk) {
                        min(desired, FIRST_CHUNK_SIZE)
                    } else {
                        min(desired, MIN_FILL_BYTES)
                    }
                    while (!prefetchCancelled && filled < minFill) {
                        val n = smbHandle.file.read(buf, offset + filled, filled, desired - filled)
                        if (n <= 0) break
                        filled += n
                    }
                    isFirstChunk = false
                    if (prefetchCancelled) break
                    if (filled <= 0) {
                        queue.offer(PrefetchChunk(ByteArray(0), 0, isEof = true), 2, TimeUnit.SECONDS)
                        break
                    }
                    offset += filled
                    remaining -= filled
                    val chunk = PrefetchChunk(buf, filled)
                    while (!prefetchCancelled) {
                        if (queue.offer(chunk, 100, TimeUnit.MILLISECONDS)) break
                    }
                }
                if (!prefetchCancelled) {
                    queue.offer(PrefetchChunk(ByteArray(0), 0, isEof = true), 2, TimeUnit.SECONDS)
                }
            } catch (t: Throwable) {
                if (!prefetchCancelled) {
                    handleHealthy = false
                    queue.offer(PrefetchChunk(ByteArray(0), 0, error = t), 2, TimeUnit.SECONDS)
                }
            }
        }, "SmbPrefetch")
        worker.isDaemon = true
        worker.priority = Thread.NORM_PRIORITY + 1
        worker.start()
        prefetchThread = worker
    }

    /**
     * Stops the prefetch worker gracefully WITHOUT interrupting smbj's socket.
     * Returns true if the worker exited cleanly (handle safe to reuse), false if still busy.
     */
    private fun stopPrefetch(closeHandleIfBusy: Boolean): Boolean {
        prefetchCancelled = true
        chunkQueue?.clear()
        val worker = prefetchThread
        prefetchThread = null
        var exitedCleanly = true
        if (worker != null && worker.isAlive) {
            // Do NOT call worker.interrupt() here — interrupting smbj kills its underlying transport!
            runCatching { worker.join(400) }
            if (worker.isAlive) {
                exitedCleanly = false
                if (closeHandleIfBusy) {
                    handleHealthy = false
                }
            }
        }
        chunkQueue = null
        activeChunk = null
        activeChunkOffset = 0
        activeChunkLength = 0
        return exitedCleanly
    }

    private fun acquireHandle(
        key: String,
        sourceId: Long,
        relativePath: String,
        allowPool: Boolean
    ): Pair<SmbFileHandle, Boolean> {
        if (allowPool) {
            synchronized(poolLock) {
                if (pooledKey == key && pooledHandle != null) {
                    val reused = pooledHandle!!
                    pooledHandle = null
                    pooledKey = null
                    return reused to true
                }
                runCatching { pooledHandle?.close() }
                pooledHandle = null
                pooledKey = null
            }
        }

        val source = sourceCache[sourceId] ?: run {
            val loaded = runBlocking { sourceDao.getById(sourceId) }
                ?: throw IOException("SMB media source not found: id=$sourceId")
            sourceCache[sourceId] = loaded
            loaded
        }

        val fresh = try {
            SmbClientManager.openFileForRead(source, relativePath)
        } catch (e: Exception) {
            throw IOException("Failed to open SMB file: $relativePath (${e.message})", e)
        }
        return fresh to false
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val queue = chunkQueue ?: throw IOException("SMB DataSource not opened")

        if (activeChunk == null || activeChunkOffset >= activeChunkLength) {
            var next = takeNextChunk(queue)
            // Self-heal: if a pooled handle failed on read, reopen fresh handle once and retry!
            if (next.error != null && reusedFromPool && currentKey != null && currentRelativePath != null) {
                Log.w(TAG, "Reused SMB handle failed (${next.error.message}), reconnecting fresh handle...")
                reusedFromPool = false
                stopPrefetch(closeHandleIfBusy = true)
                runCatching { handle?.close() }
                val (freshHandle, _) = acquireHandle(
                    key = currentKey!!,
                    sourceId = currentSourceId,
                    relativePath = currentRelativePath!!,
                    allowPool = false
                )
                handle = freshHandle
                handleHealthy = true
                startPrefetch(freshHandle, fileOffset, bytesRemaining)
                next = takeNextChunk(chunkQueue ?: throw IOException("SMB prefetch restart failed"))
            }

            if (next.error != null) {
                handleHealthy = false
                runCatching { handle?.close() }
                handle = null
                throw IOException("Error reading SMB stream: ${next.error.message}", next.error)
            }
            if (next.isEof || next.length <= 0) {
                return C.RESULT_END_OF_INPUT
            }
            activeChunk = next.data
            activeChunkOffset = 0
            activeChunkLength = next.length
        }

        val src = activeChunk!!
        val available = activeChunkLength - activeChunkOffset
        val toCopy = min(min(length.toLong(), bytesRemaining).toInt(), available)
        System.arraycopy(src, activeChunkOffset, buffer, offset, toCopy)
        activeChunkOffset += toCopy
        fileOffset += toCopy
        bytesRemaining -= toCopy
        bytesTransferred(toCopy)
        return toCopy
    }

    private fun takeNextChunk(queue: ArrayBlockingQueue<PrefetchChunk>): PrefetchChunk {
        return try {
            queue.take()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            PrefetchChunk(ByteArray(0), 0, isEof = true)
        }
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        val exitedCleanly = stopPrefetch(closeHandleIfBusy = true)
        currentUri = null
        val h = handle
        val key = currentKey
        handle = null
        currentKey = null
        currentRelativePath = null

        if (h != null) {
            if (exitedCleanly && handleHealthy && key != null) {
                synchronized(poolLock) {
                    runCatching { pooledHandle?.close() }
                    pooledKey = key
                    pooledHandle = h
                }
            } else {
                // Close in background so close() never blocks ExoPlayer's seek thread
                Thread { runCatching { h.close() } }.start()
            }
        }

        if (opened) {
            opened = false
            transferEnded()
        }
    }

    class Factory(private val sourceDao: MediaSourceDao) : DataSource.Factory {
        override fun createDataSource(): DataSource = SmbDataSource(sourceDao)
    }

    companion object {
        private const val TAG = "TvKidsSmbSource"
        const val SCHEME = "smb-source"
        private const val FIRST_CHUNK_SIZE = 64 * 1024 // 64 KB fast initial probe for MP4 moov seek
        private const val CHUNK_SIZE = 1024 * 1024 // 1 MB per prefetched chunk
        private const val MIN_FILL_BYTES = 256 * 1024 // 256 KB fast handoff to ExoPlayer
        private const val PREFETCH_CHUNKS = 6 // 6 MB background read-ahead ring

        private val sourceCache = ConcurrentHashMap<Long, MediaSourceEntity>()
        private val poolLock = Any()
        private var pooledKey: String? = null
        private var pooledHandle: SmbFileHandle? = null

        fun releasePooledHandle() {
            synchronized(poolLock) {
                runCatching { pooledHandle?.close() }
                pooledHandle = null
                pooledKey = null
            }
        }

        fun buildUri(sourceId: Long, relativePath: String): Uri {
            val fileName = relativePath.substringAfterLast('\\').substringAfterLast('/')
            return Uri.Builder()
                .scheme(SCHEME)
                .authority(sourceId.toString())
                .appendPath(fileName)
                .appendQueryParameter("path", relativePath)
                .build()
        }
    }
}

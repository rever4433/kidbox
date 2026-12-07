package com.tvkids.app.player

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

data class OnlineSubtitleCandidate(
    val id: String,
    val displayName: String,
    val ext: String,
    val url: String,
    val languages: List<String>
)

private data class XunleiSubResponse(
    val code: Int = -1,
    val data: List<XunleiSubItem>? = null
)

private data class XunleiSubItem(
    val gcid: String? = null,
    val cid: String? = null,
    val url: String? = null,
    val ext: String? = null,
    val name: String? = null,
    @SerializedName("simple_name") val simpleName: String? = null,
    val languages: List<String>? = null
)

object SubtitleMatcher {
    private const val TAG = "TvKidsSubtitle"
    private val SUPPORTED_EXTS = setOf("srt", "ass", "ssa", "vtt")

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    fun getSavedSubtitleFile(context: Context, episodeId: Long): File? {
        val dir = File(context.filesDir, "subtitles")
        if (!dir.exists()) return null
        return SUPPORTED_EXTS
            .map { File(dir, "ep_${episodeId}.$it") }
            .firstOrNull { it.exists() && it.length() > 10L }
    }

    fun clearSavedSubtitle(context: Context, episodeId: Long) {
        val dir = File(context.filesDir, "subtitles")
        if (!dir.exists()) return
        SUPPORTED_EXTS.forEach { ext ->
            File(dir, "ep_${episodeId}.$ext").delete()
        }
    }

    suspend fun searchSubtitles(
        fileName: String,
        showTitle: String
    ): List<OnlineSubtitleCandidate> = withContext(Dispatchers.IO) {
        val queries = linkedSetOf<String>()
        val baseName = fileName.substringBeforeLast('.').trim()
        if (baseName.isNotBlank()) queries.add(baseName)
        if (showTitle.isNotBlank()) queries.add(showTitle.trim())
        // Also try a short Chinese/English core title without year
        val shortTitle = showTitle
            .replace(Regex("\\b(19|20)\\d{2}\\b"), "")
            .trim()
        if (shortTitle.isNotBlank()) queries.add(shortTitle)

        val seenUrls = hashSetOf<String>()
        val results = mutableListOf<OnlineSubtitleCandidate>()

        for (query in queries) {
            val batch = queryXunleiApi(query)
            for (item in batch) {
                if (seenUrls.add(item.url)) {
                    results.add(item)
                }
            }
            if (results.size >= 12) break
        }

        // Prioritize Simplified Chinese & SRT (most reliable on ExoPlayer)
        results.sortedWith(
            compareByDescending<OnlineSubtitleCandidate> { candidate ->
                var score = 0
                val label = candidate.displayName + candidate.languages.joinToString()
                if (label.contains("简") || label.contains("中")) score += 40
                if (label.contains("双语")) score += 20
                if (candidate.ext == "srt") score += 15
                else if (candidate.ext == "vtt") score += 10
                else if (candidate.ext == "ass" || candidate.ext == "ssa") score += 5
                score
            }
        ).take(15)
    }

    private fun queryXunleiApi(query: String): List<OnlineSubtitleCandidate> {
        return runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api-shoulei-ssl.xunlei.com/oracle/subtitle?name=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val parsed = gson.fromJson(body, XunleiSubResponse::class.java)
                parsed.data.orEmpty().mapNotNull { item ->
                    val subUrl = item.url?.trim().orEmpty()
                    val ext = item.ext?.trim()?.lowercase().orEmpty()
                    if (subUrl.isBlank() || ext !in SUPPORTED_EXTS) return@mapNotNull null
                    val label = item.simpleName?.takeIf { it.isNotBlank() }
                        ?: item.name?.takeIf { it.isNotBlank() }
                        ?: "在线字幕.$ext"
                    OnlineSubtitleCandidate(
                        id = item.cid ?: item.gcid ?: subUrl,
                        displayName = label,
                        ext = ext,
                        url = subUrl,
                        languages = item.languages.orEmpty()
                    )
                }
            }
        }.onFailure {
            Log.w(TAG, "Subtitle query failed for $query: ${it.message}")
        }.getOrDefault(emptyList())
    }

    suspend fun downloadAndSave(
        context: Context,
        episodeId: Long,
        candidate: OnlineSubtitleCandidate
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(candidate.url)
                .header("User-Agent", "Mozilla/5.0")
                .get()
                .build()
            val rawBytes = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("字幕下载失败 (HTTP ${resp.code})")
                }
                resp.body?.bytes() ?: throw IllegalStateException("字幕内容为空")
            }

            val utf8Text = decodeToUtf8String(rawBytes)
            clearSavedSubtitle(context, episodeId)
            val dir = File(context.filesDir, "subtitles").apply { mkdirs() }
            val outFile = File(dir, "ep_${episodeId}.${candidate.ext}")
            outFile.writeText(utf8Text, StandardCharsets.UTF_8)
            outFile
        }
    }

    private fun decodeToUtf8String(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }

        // Strict UTF-8 validation; if invalid, fall back to GB18030 (common for Chinese SRTs)
        val utf8Decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("GB18030"))
        }
    }
}

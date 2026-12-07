package com.tvkids.app.scanner

import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class TmdbMetadata(
    val localizedTitle: String,
    val overview: String,
    val posterUrl: String
)

private data class TmdbSearchResponse(
    val results: List<TmdbResultItem> = emptyList()
)

private data class TmdbResultItem(
    val name: String? = null,
    val title: String? = null,
    val overview: String? = null,
    @SerializedName("poster_path") val posterPath: String? = null
)

object TmdbScraper {

    private const val TAG = "TvKidsTmdb"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    fun fetchMetadata(queryTitle: String, apiKeyOrToken: String): TmdbMetadata? {
        val credential = apiKeyOrToken.trim()
        if (credential.isBlank() || queryTitle.isBlank()) return null

        val yearMatch = Regex("\\b((?:19|20)\\d{2})\\b").find(queryTitle)
        val year = yearMatch?.groupValues?.getOrNull(1)

        val cleaned = queryTitle
            .replace(Regex("[\\[\\(（【].*?[\\]\\)）】]"), " ")
            .replace(Regex("\\b(19|20)\\d{2}\\b"), " ")
            .replace(Regex("第[一二三四五六七八九十0-9]+季"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { queryTitle }

        // Build smart candidate queries for bilingual names like "冰雪奇缘2 Frozen II"
        val candidates = linkedSetOf<String>()
        val chinesePart = Regex("[\\u4e00-\\u9fa5][\\u4e00-\\u9fa50-9\\s:：·\\-]*")
            .find(cleaned)?.value?.trim().orEmpty()
        val englishPart = Regex("[A-Za-z][A-Za-z0-9\\s:'\\-]*")
            .find(cleaned)?.value?.trim().orEmpty()

        if (chinesePart.length >= 2) candidates.add(chinesePart)
        if (englishPart.length >= 2) candidates.add(englishPart)
        candidates.add(cleaned)

        for (q in candidates) {
            val movieHit = searchEndpoint("movie", q, year, credential)
            if (movieHit != null && movieHit.posterUrl.isNotBlank()) return movieHit
            val tvHit = searchEndpoint("tv", q, year, credential)
            if (tvHit != null && tvHit.posterUrl.isNotBlank()) return tvHit
        }
        // Fallback without year constraint
        if (year != null) {
            for (q in candidates) {
                val movieHit = searchEndpoint("movie", q, null, credential)
                if (movieHit != null && movieHit.posterUrl.isNotBlank()) return movieHit
                val tvHit = searchEndpoint("tv", q, null, credential)
                if (tvHit != null && tvHit.posterUrl.isNotBlank()) return tvHit
            }
        }
        return null
    }

    private fun searchEndpoint(
        type: String,
        query: String,
        year: String?,
        credential: String
    ): TmdbMetadata? {
        return runCatching {
            val isBearer = credential.startsWith("eyJ") || credential.count { it == '.' } == 2
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlBuilder = StringBuilder("https://api.tmdb.org/3/search/$type?language=zh-CN&query=$encoded")
            if (!isBearer) {
                urlBuilder.append("&api_key=").append(URLEncoder.encode(credential, "UTF-8"))
            }
            if (!year.isNullOrBlank()) {
                val yearParam = if (type == "movie") "year" else "first_air_date_year"
                urlBuilder.append("&$yearParam=$year")
            }

            val reqBuilder = Request.Builder()
                .url(urlBuilder.toString())
                .header("Accept", "application/json")
                .get()
            if (isBearer) {
                reqBuilder.header("Authorization", "Bearer $credential")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "TMDB HTTP ${response.code} for $type query=$query")
                    return null
                }
                val body = response.body?.string() ?: return null
                val parsed = gson.fromJson(body, TmdbSearchResponse::class.java)
                val first = parsed.results.firstOrNull { !it.posterPath.isNullOrBlank() }
                    ?: parsed.results.firstOrNull()
                    ?: return null
                val poster = first.posterPath?.takeIf { it.isNotBlank() }
                    ?.let { "https://image.tmdb.org/t/p/w500$it" }
                    ?: ""
                val title = (first.title ?: first.name)?.trim().orEmpty()
                TmdbMetadata(
                    localizedTitle = title,
                    overview = first.overview?.trim().orEmpty(),
                    posterUrl = poster
                )
            }
        }.onFailure {
            Log.w(TAG, "TMDB search failed for $query: ${it.message}")
        }.getOrNull()
    }
}

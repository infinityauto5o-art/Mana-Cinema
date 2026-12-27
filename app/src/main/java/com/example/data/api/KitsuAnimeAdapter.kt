package com.example.data.api

import android.util.Log
import com.example.core.UrlValidator
import com.example.data.model.AdapterType
import com.example.data.model.CanonicalIdBuilder
import com.example.data.model.CatalogDetails
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.EpisodeInfo
import com.example.data.model.HomeFeed
import com.example.data.model.HomeSection
import com.example.data.model.SourceDiagnostic
import com.example.data.model.StreamOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "KitsuAnimeAdapter"

/**
 * Live public anime metadata adapter backed by Kitsu (no API key required).
 */
class KitsuAnimeAdapter(
    override val providerId: String = "kitsu_anime",
    override val displayName: String = "Kitsu Anime",
    override val baseUrl: String = DEFAULT_BASE_URL,
    override val adapterType: AdapterType = AdapterType.CUSTOM_REST,
    private val client: OkHttpClient = CineDheuAdapter.defaultHttpClient(),
) : CatalogueProviderAdapter {

    companion object {
        const val DEFAULT_BASE_URL = "https://kitsu.io/api/edge/"
    }

    private suspend fun executeGet(fullUrl: String): Result<String> = withContext(Dispatchers.IO) {
        if (!UrlValidator.isSafeHttpsUrl(fullUrl) || UrlValidator.resolvesToPrivateAddress(fullUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Blocked unsafe URL."))
        }
        try {
            val req = Request.Builder()
                .url(fullUrl)
                .header("Accept", "application/vnd.api+json")
                .header("User-Agent", "ManaCinema-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    Log.w(TAG, "HTTP ${res.code} from ${UrlValidator.sanitizeForLog(fullUrl)}")
                    return@withContext Result.failure(IllegalStateException("Kitsu returned HTTP ${res.code}"))
                }
                Result.success(body)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Request error on ${UrlValidator.sanitizeForLog(fullUrl)}: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun fetchHome(): Result<HomeFeed> {
        val start = System.currentTimeMillis()
        return executeGet("${DEFAULT_BASE_URL}trending/anime").mapCatching { body ->
            val items = parseAnimeList(body)
            HomeFeed(
                sections = if (items.isNotEmpty()) {
                    listOf(HomeSection("${providerId}_trending", "Trending Anime", items))
                } else emptyList(),
                allItems = items,
                genres = listOf("Anime"),
                languages = listOf("Japanese"),
                diagnostics = listOf(
                    SourceDiagnostic(
                        sourceId = providerId,
                        sourceName = displayName,
                        ok = true,
                        latencyMs = System.currentTimeMillis() - start,
                        itemCount = items.size,
                        message = "Connected (${items.size} anime)",
                    )
                ),
            )
        }
    }

    override suspend fun fetchOttCatalog(slug: String): Result<List<CatalogItem>> =
        executeGet("${DEFAULT_BASE_URL}trending/anime").mapCatching { parseAnimeList(it) }

    override suspend fun search(query: String): Result<List<CatalogItem>> {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        return executeGet("${DEFAULT_BASE_URL}anime?filter[text]=$encoded&page[limit]=16")
            .mapCatching { parseAnimeList(it) }
    }

    override suspend fun fetchDetails(contentUrl: String, fallbackItem: CatalogItem?): Result<CatalogDetails> {
        val url = if (contentUrl.startsWith("https://")) contentUrl
        else if (!fallbackItem?.providerContentId.isNullOrBlank()) "${DEFAULT_BASE_URL}anime/${fallbackItem!!.providerContentId}"
        else return Result.failure(IllegalArgumentException("Missing anime ID."))

        return executeGet(url).mapCatching { body ->
            val root = JSONObject(body)
            val data = root.optJSONObject("data") ?: throw IllegalStateException("Empty anime details.")
            val item = parseAnimeObject(data) ?: fallbackItem ?: throw IllegalStateException("Invalid anime entry.")
            val attrs = data.optJSONObject("attributes")
            val ytId = attrs?.optString("youtubeVideoId").orEmpty().takeIf { it != "null" }.orEmpty()
            val trailer = if (ytId.isNotBlank()) "https://www.youtube.com/watch?v=$ytId" else ""
            val streams = if (trailer.isNotBlank()) {
                listOf(StreamOption("Official Trailer (YouTube)", "Japanese", "HD", "Trailer", trailer, downloadable = false))
            } else emptyList()

            CatalogDetails(
                item = item,
                releaseDate = attrs?.optString("startDate").orEmpty(),
                communityVerdict = if (item.rating.isNotBlank()) "Kitsu ${item.rating}/10" else "",
                trailerUrl = trailer,
                streams = streams,
            )
        }
    }

    override suspend fun fetchEpisodes(contentUrl: String, season: String): Result<List<EpisodeInfo>> =
        Result.success(emptyList())

    override suspend fun fetchStreams(contentUrl: String, episodeId: String): Result<List<StreamOption>> =
        fetchDetails(contentUrl, null).map { it.streams }

    override suspend fun healthCheck(): AdapterHealthResult {
        val start = System.currentTimeMillis()
        return withContext(Dispatchers.IO) {
            try {
                val safeClient = client.newBuilder()
                    .followRedirects(false)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url("${DEFAULT_BASE_URL}trending/anime")
                    .header("Accept", "application/vnd.api+json")
                    .get()
                    .build()
                safeClient.newCall(req).execute().use { res ->
                    val latency = System.currentTimeMillis() - start
                    val ok = res.isSuccessful && res.body?.string().orEmpty().trimStart().startsWith("{")
                    AdapterHealthResult(ok, res.code, latency, if (ok) "HTTP ${res.code} • Kitsu ready (${latency}ms)" else "HTTP ${res.code}", ok)
                }
            } catch (e: Exception) {
                AdapterHealthResult(false, 0, System.currentTimeMillis() - start, "Failed: ${e.javaClass.simpleName}", false)
            }
        }
    }

    private fun parseAnimeList(body: String): List<CatalogItem> {
        val arr = JSONObject(body).optJSONArray("data") ?: return emptyList()
        val list = mutableListOf<CatalogItem>()
        for (i in 0 until arr.length()) {
            parseAnimeObject(arr.optJSONObject(i))?.let { list.add(it) }
        }
        return list
    }

    private fun parseAnimeObject(obj: JSONObject?): CatalogItem? {
        if (obj == null) return null
        val id = obj.optString("id").trim()
        val attrs = obj.optJSONObject("attributes") ?: return null
        val title = attrs.optString("canonicalTitle").trim()
        if (title.isBlank()) return null

        val posterRaw = attrs.optJSONObject("posterImage")?.optString("medium").orEmpty()
            .ifBlank { attrs.optJSONObject("posterImage")?.optString("large").orEmpty() }
        val coverRaw = attrs.optJSONObject("coverImage")?.optString("large").orEmpty()
        val poster = if (UrlValidator.isSafeHttpsUrl(posterRaw)) posterRaw else ""
        val backdrop = if (UrlValidator.isSafeHttpsUrl(coverRaw)) coverRaw else poster
        val year = attrs.optString("startDate").take(4).filter { it.isDigit() }
        val avgRaw = attrs.optString("averageRating").toDoubleOrNull()
        val rating = if (avgRaw != null && avgRaw > 0) String.format(Locale.US, "%.1f", avgRaw / 10.0) else ""
        val episodes = attrs.optInt("episodeCount", 0)
        val epTag = if (episodes > 0) "$episodes eps" else ""

        return CatalogItem(
            canonicalId = CanonicalIdBuilder.build(null, title, year, ContentType.ANIME, providerId),
            providerId = providerId,
            providerContentId = id,
            contentUrl = if (id.isNotBlank()) "${DEFAULT_BASE_URL}anime/$id" else "",
            sourceName = displayName,
            title = title,
            type = ContentType.ANIME,
            posterUrl = poster,
            backdropUrl = backdrop,
            year = year,
            genres = listOf("Anime"),
            languages = listOf("Japanese"),
            quality = "HD",
            rating = rating,
            synopsis = attrs.optString("synopsis"),
            episodeTag = epTag,
            downloadable = false,
            provenanceSources = listOf(displayName),
        )
    }
}

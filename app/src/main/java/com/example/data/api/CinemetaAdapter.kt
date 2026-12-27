package com.example.data.api

import android.util.Log
import com.example.core.UrlValidator
import com.example.data.model.AdapterType
import com.example.data.model.CanonicalIdBuilder
import com.example.data.model.CastMember
import com.example.data.model.CatalogDetails
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.EpisodeInfo
import com.example.data.model.HomeFeed
import com.example.data.model.HomeSection
import com.example.data.model.OttPlatform
import com.example.data.model.SeasonInfo
import com.example.data.model.SourceDiagnostic
import com.example.data.model.StreamOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val TAG = "CinemetaAdapter"

/**
 * Live public movie & series metadata adapter backed by Cinemeta (no API key required).
 * Strictly provides catalogue metadata (titles, posters, backdrops, cast, episodes, ratings,
 * and official YouTube trailers) — never unauthorized media streams or DRM bypasses.
 */
class CinemetaAdapter(
    override val providerId: String = "cinemeta_public",
    override val displayName: String = "Cinemeta Catalogue",
    override val baseUrl: String = DEFAULT_CATALOG_BASE,
    override val adapterType: AdapterType = AdapterType.CUSTOM_REST,
    private val client: OkHttpClient = CineDheuAdapter.defaultHttpClient(),
) : CatalogueProviderAdapter {

    companion object {
        const val DEFAULT_CATALOG_BASE = "https://cinemeta-catalogs.strem.io/"
        const val DEFAULT_META_BASE = "https://v3-cinemeta.strem.io/"
    }

    private suspend fun executeGet(fullUrl: String): Result<String> = withContext(Dispatchers.IO) {
        if (!UrlValidator.isSafeHttpsUrl(fullUrl) || UrlValidator.resolvesToPrivateAddress(fullUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Blocked unsafe URL."))
        }
        try {
            val req = Request.Builder()
                .url(fullUrl)
                .header("Accept", "application/json")
                .header("User-Agent", "ManaCinema-Android/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    Log.w(TAG, "HTTP ${res.code} from ${UrlValidator.sanitizeForLog(fullUrl)}")
                    return@withContext Result.failure(IllegalStateException("Catalogue returned HTTP ${res.code}"))
                }
                if (body.length > 5_000_000) {
                    return@withContext Result.failure(IllegalStateException("Catalogue response exceeded safety limit."))
                }
                Result.success(body)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Request error on ${UrlValidator.sanitizeForLog(fullUrl)}: ${e.message}")
            Result.failure(e)
        }
    }

    override suspend fun fetchHome(): Result<HomeFeed> = coroutineScope {
        val start = System.currentTimeMillis()
        val moviesDeferred = async { executeGet("${DEFAULT_CATALOG_BASE}top/catalog/movie/top.json") }
        val seriesDeferred = async { executeGet("${DEFAULT_CATALOG_BASE}top/catalog/series/top.json") }

        val moviesRes = moviesDeferred.await()
        val seriesRes = seriesDeferred.await()

        if (moviesRes.isFailure && seriesRes.isFailure) {
            return@coroutineScope Result.failure(
                moviesRes.exceptionOrNull() ?: IllegalStateException("Unable to load catalogue.")
            )
        }

        val movies = moviesRes.getOrNull()?.let { parseMetas(it, ContentType.MOVIE) }.orEmpty()
        val series = seriesRes.getOrNull()?.let { parseMetas(it, ContentType.SERIES) }.orEmpty()
        val all = (movies + series).distinctBy { it.canonicalId }

        val featured = (movies.filter { it.backdropUrl.isNotBlank() }.take(4) +
            series.filter { it.backdropUrl.isNotBlank() }.take(2))
            .ifEmpty { all.take(6) }

        val sections = buildList {
            if (movies.isNotEmpty()) {
                add(HomeSection("${providerId}_top_movies", "Top 10 Trending Movies", movies.take(10), ranked = true))
            }
            if (series.isNotEmpty()) {
                add(HomeSection("${providerId}_top_series", "Top 10 Series Today", series.take(10), ranked = true))
            }
            val acclaimed = all.filter { (it.rating.toDoubleOrNull() ?: 0.0) >= 7.5 }
            if (acclaimed.size >= 4) {
                add(HomeSection("${providerId}_acclaimed", "Critically Acclaimed", acclaimed.take(20)))
            }
            val action = all.filter { item ->
                item.genres.any { it.equals("Action", true) || it.equals("Thriller", true) }
            }
            if (action.size >= 4) {
                add(HomeSection("${providerId}_action", "Action & Thrillers", action.take(20)))
            }
            if (movies.size > 10) {
                add(HomeSection("${providerId}_more_movies", "Popular Movies", movies.drop(10).take(24)))
            }
            if (series.size > 10) {
                add(HomeSection("${providerId}_more_series", "Popular Series", series.drop(10).take(24)))
            }
        }

        val ottPlatforms = listOf(
            OttPlatform("netflix", "Drama Hits", providerId = providerId),
            OttPlatform("prime-video", "Action", providerId = providerId),
            OttPlatform("hotstar", "Comedy", providerId = providerId),
            OttPlatform("apple-tv", "Sci-Fi", providerId = providerId),
            OttPlatform("hbo-max", "Crime", providerId = providerId),
            OttPlatform("disney-plus", "Animation", providerId = providerId),
        )

        Result.success(
            HomeFeed(
                featured = featured,
                ottPlatforms = ottPlatforms,
                sections = sections,
                allItems = all,
                genres = all.flatMap { it.genres }.distinct().sorted(),
                languages = listOf("English"),
                diagnostics = listOf(
                    SourceDiagnostic(
                        sourceId = providerId,
                        sourceName = displayName,
                        ok = true,
                        latencyMs = System.currentTimeMillis() - start,
                        itemCount = all.size,
                        message = "Connected (${all.size} live titles)",
                    )
                ),
            )
        )
    }

    override suspend fun fetchOttCatalog(slug: String): Result<List<CatalogItem>> {
        val genre = when (slug.lowercase()) {
            "netflix", "drama" -> "Drama"
            "prime-video", "action" -> "Action"
            "hotstar", "comedy" -> "Comedy"
            "apple-tv", "sci-fi" -> "Sci-Fi"
            "hbo-max", "crime" -> "Crime"
            "disney-plus", "animation" -> "Animation"
            else -> "Action"
        }
        val encoded = encode(genre)
        return coroutineScope {
            val m = async { executeGet("${DEFAULT_CATALOG_BASE}top/catalog/movie/top/genre=$encoded.json") }
            val s = async { executeGet("${DEFAULT_CATALOG_BASE}top/catalog/series/top/genre=$encoded.json") }
            val mList = m.await().getOrNull()?.let { parseMetas(it, ContentType.MOVIE) }.orEmpty()
            val sList = s.await().getOrNull()?.let { parseMetas(it, ContentType.SERIES) }.orEmpty()
            val combined = (mList + sList).distinctBy { it.canonicalId }
            if (combined.isEmpty()) Result.failure(IllegalStateException("No titles returned for $genre."))
            else Result.success(combined)
        }
    }

    override suspend fun search(query: String): Result<List<CatalogItem>> = coroutineScope {
        val encoded = encode(query.trim())
        val m = async { executeGet("${DEFAULT_META_BASE}catalog/movie/top/search=$encoded.json") }
        val s = async { executeGet("${DEFAULT_META_BASE}catalog/series/top/search=$encoded.json") }
        val mRes = m.await()
        val sRes = s.await()
        if (mRes.isFailure && sRes.isFailure) {
            return@coroutineScope Result.failure(
                mRes.exceptionOrNull() ?: IllegalStateException("Search failed.")
            )
        }
        val movies = mRes.getOrNull()?.let { parseMetas(it, ContentType.MOVIE) }.orEmpty()
        val series = sRes.getOrNull()?.let { parseMetas(it, ContentType.SERIES) }.orEmpty()
        Result.success((movies + series).distinctBy { it.canonicalId })
    }

    override suspend fun fetchDetails(contentUrl: String, fallbackItem: CatalogItem?): Result<CatalogDetails> {
        val targetUrl = if (contentUrl.startsWith("https://")) {
            contentUrl
        } else {
            val kind = if (fallbackItem?.type == ContentType.SERIES) "series" else "movie"
            val id = fallbackItem?.providerContentId.orEmpty()
            if (id.isBlank()) return Result.failure(IllegalArgumentException("Missing content ID."))
            "${DEFAULT_META_BASE}meta/$kind/$id.json"
        }

        return executeGet(targetUrl).mapCatching { body ->
            val root = JSONObject(body)
            val meta = root.optJSONObject("meta") ?: root
            val type = ContentType.fromRaw(meta.optString("type").ifBlank { fallbackItem?.type?.name })
            val item = parseMetaObject(meta, type) ?: fallbackItem
                ?: throw IllegalStateException("Empty metadata returned.")

            val cast = readStringArray(meta.optJSONArray("cast")).map { CastMember(name = it) }
            val director = readStringArray(meta.optJSONArray("director")).joinToString(", ")
            val trailers = meta.optJSONArray("trailers")
            val firstTrailerId = trailers?.optJSONObject(0)?.optString("source").orEmpty()
            val trailerUrl = if (firstTrailerId.isNotBlank()) "https://www.youtube.com/watch?v=$firstTrailerId" else ""

            val streams = buildList {
                if (trailerUrl.isNotBlank()) {
                    add(
                        StreamOption(
                            server = "Official Trailer (YouTube)",
                            language = "Original",
                            quality = "HD",
                            type = "Trailer",
                            url = trailerUrl,
                            downloadable = false,
                        )
                    )
                }
            }

            val seasons = parseSeasons(meta.optJSONArray("videos"))
            CatalogDetails(
                item = item,
                releaseDate = meta.optString("released").take(10).ifBlank { item.year },
                director = director,
                studios = readStringArray(meta.optJSONArray("writer")).take(3),
                communityVerdict = if (item.rating.isNotBlank()) "IMDb ${item.rating}/10" else "",
                cast = cast,
                seasons = seasons,
                trailerUrl = trailerUrl,
                streams = streams,
            )
        }
    }

    override suspend fun fetchEpisodes(contentUrl: String, season: String): Result<List<EpisodeInfo>> {
        return fetchDetails(contentUrl, null).map { details ->
            details.seasons.firstOrNull { it.seasonNumber == season }?.episodes
                ?: details.seasons.firstOrNull()?.episodes.orEmpty()
        }
    }

    override suspend fun fetchStreams(contentUrl: String, episodeId: String): Result<List<StreamOption>> {
        return fetchDetails(contentUrl, null).map { it.streams }
    }

    override suspend fun healthCheck(): AdapterHealthResult {
        val start = System.currentTimeMillis()
        val testUrl = "${DEFAULT_CATALOG_BASE}top/catalog/movie/top.json"
        return withContext(Dispatchers.IO) {
            try {
                val safeClient = client.newBuilder()
                    .followRedirects(false)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(testUrl)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                safeClient.newCall(req).execute().use { res ->
                    val latency = System.currentTimeMillis() - start
                    val body = res.body?.string().orEmpty()
                    val ok = res.isSuccessful && body.trimStart().startsWith("{")
                    AdapterHealthResult(
                        ok = ok,
                        httpCode = res.code,
                        latencyMs = latency,
                        summary = if (ok) "HTTP ${res.code} • Live catalogue ready (${latency}ms)" else "HTTP ${res.code} • Error",
                        schemaVerified = ok,
                    )
                }
            } catch (e: Exception) {
                AdapterHealthResult(false, 0, System.currentTimeMillis() - start, "Failed: ${e.javaClass.simpleName}", false)
            }
        }
    }

    private fun parseMetas(body: String, fallbackType: ContentType): List<CatalogItem> {
        val root = JSONObject(body)
        val arr = root.optJSONArray("metas") ?: return emptyList()
        val list = mutableListOf<CatalogItem>()
        for (i in 0 until arr.length()) {
            parseMetaObject(arr.optJSONObject(i), fallbackType)?.let { list.add(it) }
        }
        return list
    }

    private fun parseMetaObject(obj: JSONObject?, fallbackType: ContentType): CatalogItem? {
        if (obj == null) return null
        val title = obj.optString("name").ifBlank { obj.optString("title") }.trim()
        if (title.isBlank()) return null
        val imdbId = obj.optString("imdb_id").ifBlank { obj.optString("id") }.trim()
        val type = ContentType.fromRaw(obj.optString("type").ifBlank { fallbackType.name })
        val moviedbId = obj.optString("moviedb_id").takeIf { it.isNotBlank() && it != "null" }
        val rawPoster = obj.optString("poster").replace("/poster/small/", "/poster/medium/")
        val poster = if (UrlValidator.isSafeHttpsUrl(rawPoster)) rawPoster else ""
        val rawBg = obj.optString("background")
        val backdrop = if (UrlValidator.isSafeHttpsUrl(rawBg)) rawBg else poster
        val year = obj.optString("releaseInfo").ifBlank {
            obj.optString("year").ifBlank { obj.optString("released") }
        }.take(4).filter { it.isDigit() }
        val genres = readStringArray(obj.optJSONArray("genres") ?: obj.optJSONArray("genre"))
        val rating = obj.optString("imdbRating").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val detailUrl = if (imdbId.startsWith("tt")) {
            "${DEFAULT_META_BASE}meta/${if (type == ContentType.SERIES) "series" else "movie"}/$imdbId.json"
        } else ""
        val canonicalId = CanonicalIdBuilder.build(moviedbId, title, year, type, providerId)

        return CatalogItem(
            canonicalId = canonicalId,
            providerId = providerId,
            providerContentId = imdbId,
            contentUrl = detailUrl,
            sourceName = displayName,
            title = title,
            type = type,
            posterUrl = poster,
            backdropUrl = backdrop,
            year = year,
            genres = genres,
            languages = listOf("English"),
            quality = "HD",
            rating = rating,
            synopsis = obj.optString("description"),
            runtime = obj.optString("runtime"),
            tmdbId = moviedbId,
            downloadable = false,
            provenanceSources = listOf(displayName),
        )
    }

    private fun parseSeasons(videos: JSONArray?): List<SeasonInfo> {
        if (videos == null) return emptyList()
        val grouped = linkedMapOf<String, MutableList<EpisodeInfo>>()
        for (i in 0 until videos.length()) {
            val v = videos.optJSONObject(i) ?: continue
            val seasonNum = v.optInt("season", 1)
            if (seasonNum <= 0) continue
            val key = seasonNum.toString()
            val epNum = v.optInt("number", v.optInt("episode", i + 1)).toString()
            val epTitle = v.optString("name").ifBlank { v.optString("title").ifBlank { "Episode $epNum" } }
            val thumb = v.optString("thumbnail").takeIf { UrlValidator.isSafeHttpsUrl(it) }.orEmpty()
            grouped.getOrPut(key) { mutableListOf() }.add(
                EpisodeInfo(
                    episodeId = v.optString("id").ifBlank { "${key}_$epNum" },
                    title = epTitle,
                    episodeNumber = epNum,
                    seasonNumber = key,
                    thumbnailUrl = thumb,
                    duration = v.optString("released").take(10),
                    downloadable = false,
                )
            )
        }
        return grouped.entries.sortedBy { it.key.toIntOrNull() ?: 999 }.map { (season, eps) ->
            SeasonInfo(seasonNumber = season, label = "Season $season", episodes = eps)
        }
    }

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optString(i).trim().takeIf { it.isNotEmpty() && it != "null" }
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}

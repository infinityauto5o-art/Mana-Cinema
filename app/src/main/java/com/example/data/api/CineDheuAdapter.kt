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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

private const val TAG = "CineDheuAdapter"

class CineDheuAdapter(
    override val providerId: String,
    override val displayName: String,
    override val baseUrl: String,
    override val adapterType: AdapterType = AdapterType.CINEDHEU,
    private val client: OkHttpClient = defaultHttpClient(),
) : CatalogueProviderAdapter {

    private val normalizedBase = UrlValidator.ensureTrailingSlash(baseUrl)

    private suspend fun executeGet(relativePathWithQuery: String): Result<String> = withContext(Dispatchers.IO) {
        val fullUrl = "$normalizedBase$relativePathWithQuery"
        if (!UrlValidator.isSafeHttpsUrl(fullUrl) || UrlValidator.resolvesToPrivateAddress(fullUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Blocked unsafe or non-HTTPS endpoint."))
        }
        var lastError: Exception? = null
        repeat(2) { attempt ->
            try {
                val request = Request.Builder()
                    .url(fullUrl)
                    .header("Accept", "application/json")
                    .header("User-Agent", "ManaCinema-Android/1.0")
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val safeLog = UrlValidator.sanitizeForLog(fullUrl)
                        Log.w(TAG, "HTTP ${response.code} from $safeLog")
                        lastError = if (response.code == 404) {
                            IllegalStateException("Provider returned HTTP 404 (endpoint offline or moved). Update the active URL in Admin Console → APIs.")
                        } else {
                            IllegalStateException("Provider returned HTTP ${response.code}")
                        }
                        if (response.code in listOf(429, 502, 503, 504) && attempt == 0) {
                            delay(450L)
                            return@use
                        }
                        return@withContext Result.failure(lastError!!)
                    }
                    if (body.length > 4_000_000) {
                        return@withContext Result.failure(IllegalStateException("Provider response exceeded safety limit."))
                    }
                    return@withContext Result.success(body)
                }
            } catch (e: Exception) {
                lastError = e
                val safeLog = UrlValidator.sanitizeForLog(fullUrl)
                Log.w(TAG, "Network error on $safeLog (attempt ${attempt + 1}): ${e.message}")
                if (attempt == 0) delay(350L)
            }
        }
        Result.failure(lastError ?: IllegalStateException("Unable to reach $displayName"))
    }

    override suspend fun fetchHome(): Result<HomeFeed> {
        val startMs = System.currentTimeMillis()
        return executeGet("home").mapCatching { body ->
            val root = JSONObject(body)
            val dataObj = root.optJSONObject("data") ?: root
            val sections = mutableListOf<HomeSection>()
            val allItems = mutableListOf<CatalogItem>()
            val ottList = mutableListOf<OttPlatform>()
            val genresSet = linkedSetOf<String>()
            val langsSet = linkedSetOf<String>()

            // OTT Platforms
            val ottArray = dataObj.optJSONArray("ottPlatforms")
                ?: dataObj.optJSONArray("ott")
                ?: dataObj.optJSONArray("platforms")
                ?: root.optJSONArray("ott")
            if (ottArray != null) {
                for (i in 0 until ottArray.length()) {
                    val obj = ottArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name").ifBlank { obj.optString("title") }
                    val slug = obj.optString("slug").ifBlank {
                        obj.optString("id").ifBlank { name.lowercase().replace(" ", "-") }
                    }
                    val img = safeImageUrl(obj.optString("image").ifBlank { obj.optString("logo") })
                    if (name.isNotBlank() && slug.isNotBlank()) {
                        ottList.add(OttPlatform(slug = slug, name = name, imageUrl = img, providerId = providerId))
                    }
                }
            }

            // Genres / Languages arrays
            dataObj.optJSONArray("genres")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val g = arr.optString(i).ifBlank { arr.optJSONObject(i)?.optString("name").orEmpty() }
                    if (g.isNotBlank()) genresSet.add(g)
                }
            }
            dataObj.optJSONArray("languages")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val l = arr.optString(i).ifBlank { arr.optJSONObject(i)?.optString("name").orEmpty() }
                    if (l.isNotBlank()) langsSet.add(l)
                }
            }

            // Featured carousel
            val featured = mutableListOf<CatalogItem>()
            val featuredArr = dataObj.optJSONArray("featured")
                ?: dataObj.optJSONArray("slider")
                ?: dataObj.optJSONArray("banners")
                ?: dataObj.optJSONArray("pinned")
            if (featuredArr != null) {
                for (i in 0 until featuredArr.length()) {
                    parseItem(featuredArr.optJSONObject(i))?.let { featured.add(it) }
                }
            }

            // Named sections
            val sectionsArr = dataObj.optJSONArray("sections")
                ?: root.optJSONArray("sections")
            if (sectionsArr != null) {
                for (i in 0 until sectionsArr.length()) {
                    val sObj = sectionsArr.optJSONObject(i) ?: continue
                    val title = sObj.optString("title").ifBlank { sObj.optString("name").ifBlank { "Featured" } }
                    val itemsArr = sObj.optJSONArray("items")
                        ?: sObj.optJSONArray("results")
                        ?: sObj.optJSONArray("content")
                        ?: continue
                    val items = parseItemArray(itemsArr)
                    if (items.isNotEmpty()) {
                        val isRanked = title.contains("top 10", ignoreCase = true) ||
                            title.contains("trending", ignoreCase = true)
                        sections.add(
                            HomeSection(
                                id = "${providerId}_sec_$i",
                                title = title,
                                items = items,
                                ranked = isRanked,
                            )
                        )
                        allItems.addAll(items)
                    }
                }
            } else {
                // Handle flat map-of-sections shape or flat items array
                val flatKeys = listOf("trending", "latest", "movies", "series", "anime", "items", "results")
                flatKeys.forEach { key ->
                    val arr = dataObj.optJSONArray(key)
                    if (arr != null && arr.length() > 0) {
                        val items = parseItemArray(arr)
                        if (items.isNotEmpty()) {
                            val title = when (key) {
                                "trending" -> "Trending Now"
                                "latest" -> "Recently Added"
                                "movies" -> "Movies"
                                "series" -> "Series & Shows"
                                "anime" -> "Anime"
                                else -> "Catalogue"
                            }
                            sections.add(
                                HomeSection(
                                    id = "${providerId}_$key",
                                    title = title,
                                    items = items,
                                    ranked = key == "trending",
                                )
                            )
                            allItems.addAll(items)
                        }
                    }
                }
            }

            if (featured.isEmpty() && allItems.isNotEmpty()) {
                val pinned = allItems.filter { it.pinned }
                featured.addAll((if (pinned.isNotEmpty()) pinned else allItems).take(6))
            }
            allItems.addAll(featured)

            val distinctItems = allItems.distinctBy { it.canonicalId }
            distinctItems.forEach { item ->
                genresSet.addAll(item.genres)
                langsSet.addAll(item.languages)
            }

            HomeFeed(
                featured = featured.distinctBy { it.canonicalId },
                ottPlatforms = ottList.distinctBy { it.slug },
                sections = sections,
                allItems = distinctItems,
                genres = genresSet.toList(),
                languages = langsSet.toList(),
                diagnostics = listOf(
                    SourceDiagnostic(
                        sourceId = providerId,
                        sourceName = displayName,
                        ok = true,
                        latencyMs = System.currentTimeMillis() - startMs,
                        itemCount = distinctItems.size,
                        message = "Connected (${distinctItems.size} items)",
                    )
                ),
            )
        }
    }

    override suspend fun fetchOttCatalog(slug: String): Result<List<CatalogItem>> {
        val encoded = encode(slug)
        return executeGet("home?ott=$encoded").mapCatching { body ->
            extractItemsFromAnyShape(body)
        }
    }

    override suspend fun search(query: String): Result<List<CatalogItem>> {
        val encoded = encode(query.trim())
        return executeGet("search?q=$encoded").mapCatching { body ->
            extractItemsFromAnyShape(body)
        }
    }

    override suspend fun fetchDetails(contentUrl: String, fallbackItem: CatalogItem?): Result<CatalogDetails> {
        val encoded = encode(contentUrl)
        return executeGet("details?url=$encoded").mapCatching { body ->
            val root = JSONObject(body)
            val d = root.optJSONObject("data") ?: root.optJSONObject("details") ?: root

            val title = d.optString("title").ifBlank { fallbackItem?.title.orEmpty() }
            val typeRaw = d.optString("type").ifBlank { fallbackItem?.type?.name.orEmpty() }
            val type = ContentType.fromRaw(typeRaw)
            val poster = safeImageUrl(
                d.optString("image").ifBlank {
                    d.optString("poster").ifBlank { fallbackItem?.posterUrl.orEmpty() }
                }
            )
            val backdrop = safeImageUrl(
                d.optString("backdrop").ifBlank {
                    d.optString("banner").ifBlank {
                        d.optJSONArray("screenshots")?.optString(0).orEmpty().ifBlank { poster }
                    }
                }
            )
            val releaseDate = d.optString("releaseDate").ifBlank { d.optString("release_date") }
            val year = releaseDate.take(4).ifBlank {
                d.optString("year").ifBlank { fallbackItem?.year.orEmpty() }
            }
            val genres = readStringList(d.opt("genres")).ifEmpty { fallbackItem?.genres.orEmpty() }
            val languages = readStringList(d.opt("languages")).ifEmpty {
                val single = d.optString("language")
                if (single.isNotBlank()) single.split(",", "/").map { it.trim() }
                else fallbackItem?.languages.orEmpty()
            }
            val rating = d.optString("rating").ifBlank {
                d.optJSONObject("ratings")?.optString("imdb").orEmpty()
                    .ifBlank { fallbackItem?.rating.orEmpty() }
            }
            val quality = d.optString("quality").ifBlank { fallbackItem?.quality.orEmpty() }
            val runtime = d.optString("duration").ifBlank { d.optString("runtime").ifBlank { fallbackItem?.runtime.orEmpty() } }
            val certification = d.optString("certification").ifBlank { d.optString("rated").ifBlank { fallbackItem?.certification.orEmpty() } }
            val synopsis = d.optString("synopsis").ifBlank {
                d.optString("description").ifBlank { d.optString("overview").ifBlank { fallbackItem?.synopsis.orEmpty() } }
            }
            val tmdbId = d.optString("tmdbId").ifBlank { d.optString("tmdb_id") }.ifBlank { null }

            val castList = mutableListOf<CastMember>()
            d.optJSONArray("cast")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
                        is JSONObject -> {
                            val name = item.optString("name").ifBlank { item.optString("actor") }
                            if (name.isNotBlank()) {
                                castList.add(
                                    CastMember(
                                        name = name,
                                        role = item.optString("role").ifBlank { item.optString("character") },
                                        imageUrl = safeImageUrl(item.optString("image").ifBlank { item.optString("photo") }),
                                    )
                                )
                            }
                        }
                        is String -> if (item.isNotBlank()) castList.add(CastMember(name = item))
                    }
                }
            }

            val seasonsList = mutableListOf<SeasonInfo>()
            d.optJSONArray("seasons")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val sObj = arr.optJSONObject(i) ?: continue
                    val seasonNum = sObj.optString("season").ifBlank { sObj.optString("number").ifBlank { "${i + 1}" } }
                    val label = sObj.optString("label").ifBlank { sObj.optString("name").ifBlank { "Season $seasonNum" } }
                    val episodes = parseEpisodeArray(sObj.optJSONArray("episodes"), seasonNum)
                    seasonsList.add(SeasonInfo(seasonNumber = seasonNum, label = label, episodes = episodes))
                }
            }
            if (seasonsList.isEmpty()) {
                val flatEpisodes = parseEpisodeArray(d.optJSONArray("episodes"), "1")
                if (flatEpisodes.isNotEmpty()) {
                    seasonsList.add(SeasonInfo(seasonNumber = "1", label = "Season 1", episodes = flatEpisodes))
                }
            }

            val streams = parseStreamArray(d.optJSONArray("streams"))
            val related = parseItemArray(d.optJSONArray("related") ?: d.optJSONArray("recommendations"))
            val screenshots = readStringList(d.opt("screenshots")).filter { UrlValidator.isSafeHttpsUrl(it) }
            val studios = readStringList(d.opt("studios"))
            val trailer = safeImageUrl(d.optString("trailer").ifBlank { d.optString("trailerUrl") })

            val canonicalId = fallbackItem?.canonicalId ?: CanonicalIdBuilder.build(tmdbId, title, year, type, providerId)
            val item = CatalogItem(
                canonicalId = canonicalId,
                providerId = providerId,
                providerContentId = fallbackItem?.providerContentId ?: contentUrl,
                contentUrl = contentUrl,
                sourceName = displayName,
                title = title,
                type = type,
                posterUrl = poster,
                backdropUrl = backdrop,
                year = year,
                genres = genres,
                languages = languages,
                quality = quality,
                rating = rating,
                synopsis = synopsis,
                runtime = runtime,
                certification = certification,
                tmdbId = tmdbId,
                downloadable = streams.any { it.downloadable && it.downloadUrl.isNotBlank() },
                provenanceSources = listOf(displayName),
            )

            CatalogDetails(
                item = item,
                releaseDate = releaseDate,
                director = d.optString("director"),
                studios = studios,
                communityVerdict = d.optString("communityVerdict").ifBlank { d.optString("verdict") },
                cast = castList,
                screenshots = screenshots,
                seasons = seasonsList,
                relatedItems = related,
                trailerUrl = trailer,
                streams = streams,
            )
        }
    }

    override suspend fun fetchEpisodes(contentUrl: String, season: String): Result<List<EpisodeInfo>> {
        val query = "episodes?url=${encode(contentUrl)}&season=${encode(season)}"
        return executeGet(query).mapCatching { body ->
            val root = JSONObject(body)
            val arr = root.optJSONArray("episodes")
                ?: root.optJSONObject("data")?.optJSONArray("episodes")
                ?: root.optJSONArray("data")
            parseEpisodeArray(arr, season)
        }
    }

    override suspend fun fetchStreams(contentUrl: String, episodeId: String): Result<List<StreamOption>> {
        val query = if (episodeId.isNotBlank()) {
            "streams?url=${encode(contentUrl)}&ep=${encode(episodeId)}"
        } else {
            "streams?url=${encode(contentUrl)}"
        }
        return executeGet(query).mapCatching { body ->
            val root = JSONObject(body)
            val arr = root.optJSONArray("streams")
                ?: root.optJSONObject("data")?.optJSONArray("streams")
                ?: root.optJSONArray("data")
            parseStreamArray(arr)
        }
    }

    override suspend fun healthCheck(): AdapterHealthResult {
        val start = System.currentTimeMillis()
        val testUrl = "${normalizedBase}home"
        if (!UrlValidator.isSafeHttpsUrl(testUrl) || UrlValidator.resolvesToPrivateAddress(testUrl)) {
            return AdapterHealthResult(false, 0, 0, "Blocked unsafe URL (SSRF/non-HTTPS)", false)
        }
        return withContext(Dispatchers.IO) {
            try {
                val safeClient = client.newBuilder()
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .connectTimeout(8, TimeUnit.SECONDS)
                    .readTimeout(10, TimeUnit.SECONDS)
                    .build()
                val req = Request.Builder()
                    .url(testUrl)
                    .header("Accept", "application/json")
                    .header("User-Agent", "ManaCinema-HealthCheck/1.0")
                    .get()
                    .build()
                safeClient.newCall(req).execute().use { res ->
                    val latency = System.currentTimeMillis() - start
                    val body = res.body?.string().orEmpty()
                    val isJson = body.trimStart().startsWith("{") || body.trimStart().startsWith("[")
                    val ok = res.isSuccessful && isJson
                    val summary = when {
                        ok -> "HTTP ${res.code} • Valid JSON contract (${latency}ms)"
                        res.isRedirect -> "Blocked redirect HTTP ${res.code} for security"
                        res.isSuccessful && !isJson -> "HTTP ${res.code} • Unexpected non-JSON response"
                        else -> "HTTP ${res.code} • Provider returned error"
                    }
                    AdapterHealthResult(ok, res.code, latency, summary, isJson && res.isSuccessful)
                }
            } catch (e: Exception) {
                AdapterHealthResult(
                    ok = false,
                    httpCode = 0,
                    latencyMs = System.currentTimeMillis() - start,
                    summary = "Connection failed: ${e.javaClass.simpleName}",
                    schemaVerified = false,
                )
            }
        }
    }

    private fun extractItemsFromAnyShape(body: String): List<CatalogItem> {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("[")) {
            return parseItemArray(JSONArray(trimmed))
        }
        val root = JSONObject(body)
        val dataObj = root.optJSONObject("data")
        val arr = root.optJSONArray("results")
            ?: root.optJSONArray("items")
            ?: dataObj?.optJSONArray("results")
            ?: dataObj?.optJSONArray("items")
            ?: root.optJSONArray("data")
        if (arr != null) return parseItemArray(arr)

        val collected = mutableListOf<CatalogItem>()
        val sectionsArr = dataObj?.optJSONArray("sections") ?: root.optJSONArray("sections")
        if (sectionsArr != null) {
            for (i in 0 until sectionsArr.length()) {
                val s = sectionsArr.optJSONObject(i) ?: continue
                collected.addAll(parseItemArray(s.optJSONArray("items") ?: s.optJSONArray("results")))
            }
        }
        return collected.distinctBy { it.canonicalId }
    }

    private fun parseItemArray(arr: JSONArray?): List<CatalogItem> {
        if (arr == null) return emptyList()
        val result = mutableListOf<CatalogItem>()
        for (i in 0 until arr.length()) {
            parseItem(arr.optJSONObject(i))?.let { result.add(it) }
        }
        return result
    }

    private fun parseItem(obj: JSONObject?): CatalogItem? {
        if (obj == null) return null
        val title = obj.optString("title").ifBlank { obj.optString("name") }.trim()
        if (title.isBlank()) return null
        val link = obj.optString("link").ifBlank { obj.optString("url") }.trim()
        val image = safeImageUrl(
            obj.optString("image").ifBlank { obj.optString("poster").ifBlank { obj.optString("posterUrl") } }
        )
        val backdrop = safeImageUrl(
            obj.optString("backdrop").ifBlank { obj.optString("banner").ifBlank { image } }
        )
        val type = ContentType.fromRaw(obj.optString("type").ifBlank { obj.optString("seasonTag") })
        val year = obj.optString("year").ifBlank {
            obj.optString("releaseDate").take(4)
        }
        val langRaw = obj.optString("language")
        val langs = readStringList(obj.opt("languages")).ifEmpty {
            if (langRaw.isNotBlank()) langRaw.split(",", "/").map { it.trim() }.filter { it.isNotEmpty() }
            else emptyList()
        }
        val genres = readStringList(obj.opt("genres"))
        val tmdbId = obj.optString("tmdbId").ifBlank { obj.optString("tmdb_id") }.ifBlank { null }
        val canonicalId = CanonicalIdBuilder.build(tmdbId, title, year, type, providerId)

        return CatalogItem(
            canonicalId = canonicalId,
            providerId = providerId,
            providerContentId = obj.optString("id").ifBlank { link },
            contentUrl = link,
            sourceName = obj.optString("source").ifBlank { displayName },
            title = title,
            type = type,
            posterUrl = image,
            backdropUrl = backdrop,
            year = year,
            genres = genres,
            languages = langs,
            quality = obj.optString("quality"),
            rating = obj.optString("rating"),
            synopsis = obj.optString("synopsis").ifBlank { obj.optString("description") },
            uploadTime = obj.optString("uploadTime"),
            views = obj.optString("views"),
            seasonTag = obj.optString("seasonTag"),
            episodeTag = obj.optString("episodeTag"),
            pinned = obj.optBoolean("isPinned", false),
            tmdbId = tmdbId,
            downloadable = obj.optBoolean("downloadable", false),
            provenanceSources = listOf(obj.optString("source").ifBlank { displayName }),
        )
    }

    private fun parseEpisodeArray(arr: JSONArray?, defaultSeason: String): List<EpisodeInfo> {
        if (arr == null) return emptyList()
        val list = mutableListOf<EpisodeInfo>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val epId = obj.optString("id").ifBlank { obj.optString("ep").ifBlank { "${i + 1}" } }
            val epNum = obj.optString("episode").ifBlank { obj.optString("number").ifBlank { "${i + 1}" } }
            val title = obj.optString("title").ifBlank { obj.optString("name").ifBlank { "Episode $epNum" } }
            list.add(
                EpisodeInfo(
                    episodeId = epId,
                    title = title,
                    episodeNumber = epNum,
                    seasonNumber = obj.optString("season").ifBlank { defaultSeason },
                    thumbnailUrl = safeImageUrl(obj.optString("image").ifBlank { obj.optString("thumbnail") }),
                    duration = obj.optString("duration"),
                    contentUrl = obj.optString("link").ifBlank { obj.optString("url") },
                    downloadable = obj.optBoolean("downloadable", false),
                )
            )
        }
        return list
    }

    private fun parseStreamArray(arr: JSONArray?): List<StreamOption> {
        if (arr == null) return emptyList()
        val list = mutableListOf<StreamOption>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val link = obj.optString("link").ifBlank { obj.optString("url") }
            val dlUrl = obj.optString("download").ifBlank { obj.optString("downloadUrl") }
            val safeLink = if (UrlValidator.isSafeHttpsUrl(link)) link else ""
            val safeDl = if (UrlValidator.isSafeHttpsUrl(dlUrl)) dlUrl else ""
            if (safeLink.isBlank() && safeDl.isBlank()) continue
            list.add(
                StreamOption(
                    server = obj.optString("server").ifBlank { "Server ${i + 1}" },
                    language = obj.optString("language"),
                    quality = obj.optString("quality"),
                    type = obj.optString("type"),
                    url = safeLink,
                    externalAudio = obj.optString("externalAudio"),
                    subtitles = obj.optString("subtitles"),
                    downloadable = safeDl.isNotBlank() && obj.optBoolean("allowDownload", true),
                    downloadUrl = safeDl,
                    fileSizeLabel = obj.optString("size").ifBlank { obj.optString("fileSize") },
                )
            )
        }
        return list
    }

    private fun readStringList(value: Any?): List<String> = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { idx ->
            val v = value.opt(idx)
            when (v) {
                is String -> v.trim().takeIf { it.isNotEmpty() }
                is JSONObject -> v.optString("name").trim().takeIf { it.isNotEmpty() }
                else -> null
            }
        }
        is String -> value.split(",", "/").map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }

    private fun safeImageUrl(raw: String): String {
        val trimmed = raw.trim()
        return if (UrlValidator.isSafeHttpsUrl(trimmed)) trimmed else ""
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .followSslRedirects(true)
            .build()
    }
}

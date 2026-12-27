package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.UrlValidator
import com.example.data.api.CineDheuAdapter
import com.example.data.api.CinemetaAdapter
import com.example.data.api.KitsuAnimeAdapter
import com.example.data.model.AdapterType
import com.example.data.model.CanonicalIdBuilder
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.DownloadPolicyConfig
import com.example.data.model.StreamOption
import com.example.data.repository.DownloadRepository
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ManaCinemaCoreTest {

    @Test
    fun urlValidator_blocksHttpLocalhostPrivateIpsAndMetadata() {
        assertTrue(UrlValidator.isSafeHttpsUrl("https://api.example.com/v1/"))
        assertFalse(UrlValidator.isSafeHttpsUrl("http://api.example.com/v1/"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://localhost/api"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://127.0.0.1/api"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://10.0.0.5/api"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://192.168.1.10/api"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://172.16.0.1/api"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://169.254.169.254/latest/meta-data"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://metadata.google.internal/computeMetadata"))
        assertFalse(UrlValidator.isSafeHttpsUrl("https://[::1]/api"))
    }

    @Test
    fun urlValidator_redactsSensitiveQueryParamsInLogs() {
        val raw = "https://api.example.com/search?q=hero&api_key=SECRET123&token=ABC&page=2"
        val safe = UrlValidator.sanitizeForLog(raw)
        assertFalse(safe.contains("SECRET123"))
        assertFalse(safe.contains("ABC"))
        assertTrue(safe.contains("api_key=[REDACTED]"))
        assertTrue(safe.contains("token=[REDACTED]"))
        assertTrue(safe.contains("q=hero"))
    }

    @Test
    fun urlValidator_sanitizesDocumentIds() {
        val id = UrlValidator.sanitizeDocumentId("tmdb:123 / King!@#", "ov")
        assertTrue(id.matches(Regex("^[a-z0-9_\\-]+$")))
        assertTrue(UrlValidator.sanitizeDocumentId("   ", "fallback").startsWith("fallback_"))
    }

    @Test
    fun canonicalIdBuilder_usesTmdbOrCompositeKeyWithoutMergingTitleOnly() {
        assertEquals("tmdb_550", CanonicalIdBuilder.build("550", "Fight Club", "1999", ContentType.MOVIE, "srcA"))
        val a = CanonicalIdBuilder.build(null, "Dune", "2021", ContentType.MOVIE, "srcA")
        val b = CanonicalIdBuilder.build(null, "Dune", "2024", ContentType.MOVIE, "srcA")
        val c = CanonicalIdBuilder.build(null, "Dune", "2021", ContentType.MOVIE, "srcB")
        assertTrue(a != b)
        assertTrue(a != c)
    }

    @Test
    fun contentAndAdapterTypes_parseSafely() {
        assertEquals(ContentType.ANIME, ContentType.fromRaw("Japanese Anime"))
        assertEquals(ContentType.SERIES, ContentType.fromRaw("TV Show Season 2"))
        assertEquals(ContentType.LIVE_TV, ContentType.fromRaw("Live Channel"))
        assertEquals(ContentType.MOVIE, ContentType.fromRaw("Feature Film"))
        assertEquals(AdapterType.CINEDHEU, AdapterType.fromRaw("cinedheu"))
        assertEquals(AdapterType.MOVIEBOX, AdapterType.fromRaw("MOVIEBOX"))
        assertEquals(AdapterType.CUSTOM_REST, AdapterType.fromRaw("unknown_adapter"))
    }

    @Test
    fun downloadRepository_enforcesGlobalCategorySourceAndHttpsStream() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = DownloadRepository(context)
        val movie = CatalogItem(
            canonicalId = "m1",
            providerId = "src1",
            providerContentId = "p1",
            contentUrl = "https://example.com/m1",
            sourceName = "Test",
            title = "Sample Movie",
            type = ContentType.MOVIE,
            downloadable = true,
        )
        val series = movie.copy(canonicalId = "s1", type = ContentType.SERIES)
        val safeStream = StreamOption(
            server = "CDN",
            quality = "1080p",
            downloadable = true,
            downloadUrl = "https://cdn.example.com/file.mp4",
        )
        val httpStream = safeStream.copy(downloadUrl = "http://cdn.example.com/file.mp4")

        val policy = DownloadPolicyConfig(enabled = true, moviesEnabled = true, seriesEnabled = false)
        assertTrue(repo.isDownloadAllowed(policy, movie, safeStream))
        assertFalse(repo.isDownloadAllowed(policy, movie, httpStream))
        assertFalse(repo.isDownloadAllowed(policy, series, safeStream))
        assertFalse(repo.isDownloadAllowed(policy.copy(enabled = false), movie, safeStream))
        assertFalse(repo.isDownloadAllowed(policy.copy(blockedSourceIds = listOf("src1")), movie, safeStream))
    }

    @Test
    fun cineDheuAdapter_parsesSanitizedHomeAndHandles404Gracefully() = runBlocking {
        val fixtureJson = """
            {
              "data": {
                "ottPlatforms": [{"name": "Netflix", "slug": "netflix"}],
                "sections": [
                  {
                    "title": "Top 10 Trending",
                    "items": [
                      {
                        "title": "Fixture Film",
                        "link": "https://cdn.example.com/fixture",
                        "image": "https://cdn.example.com/poster.jpg",
                        "type": "movie",
                        "year": "2026",
                        "quality": "4K",
                        "rating": "8.4",
                        "genres": ["Action", "Sci-Fi"],
                        "language": "English, Hindi"
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        var statusCode = 200
        val okClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(statusCode)
                    .message(if (statusCode == 200) "OK" else "Not Found")
                    .body((if (statusCode == 200) fixtureJson else "error code: 1042").toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val adapter = CineDheuAdapter(
            providerId = "cinedheu_test",
            displayName = "CineDheu Test",
            baseUrl = "https://api.example.com/api/",
            client = okClient,
        )

        val homeResult = adapter.fetchHome()
        assertTrue("Expected success, got ${homeResult.exceptionOrNull()}", homeResult.isSuccess)
        val feed = homeResult.getOrThrow()
        assertEquals(1, feed.ottPlatforms.size)
        assertEquals(1, feed.sections.size)
        assertTrue(feed.sections.first().ranked)
        assertEquals("Fixture Film", feed.allItems.first().title)
        assertEquals(listOf("Action", "Sci-Fi"), feed.allItems.first().genres)
        assertEquals(listOf("English", "Hindi"), feed.allItems.first().languages)

        statusCode = 404
        val errResult = adapter.fetchHome()
        assertTrue(errResult.isFailure)
        assertTrue(errResult.exceptionOrNull()?.message.orEmpty().contains("404"))
    }

    @Test
    fun cinemetaAdapter_parsesMoviesAndSeriesShapes() = runBlocking {
        val movieJson = """
            {"metas":[{"imdb_id":"tt0468569","name":"The Dark Knight","type":"movie","poster":"https://images.metahub.space/poster/small/tt0468569/img","background":"https://images.metahub.space/background/medium/tt0468569/img","releaseInfo":"2008","imdbRating":"9.1","genre":["Action","Crime"],"runtime":"152 min","moviedb_id":155}]}
        """.trimIndent()
        val seriesJson = """
            {"metas":[{"imdb_id":"tt0944947","name":"Game of Thrones","type":"series","poster":"https://images.metahub.space/poster/small/tt0944947/img","releaseInfo":"2011","imdbRating":"9.2","genre":["Drama"]}]}
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val body = if (url.contains("/series/")) seriesJson else movieJson
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }).build()
        val feed = CinemetaAdapter(client = client).fetchHome().getOrThrow()
        assertEquals(2, feed.allItems.size)
        assertEquals("tmdb_155", feed.allItems.first().canonicalId)
        assertTrue(feed.allItems.first().posterUrl.contains("/poster/medium/"))
        assertTrue(feed.sections.any { it.title.contains("Trending Movies") })
        assertTrue(feed.sections.any { it.title.contains("Series") })
    }

    @Test
    fun kitsuAnimeAdapter_parsesTrendingAnime() = runBlocking {
        val json = """
            {"data":[{"id":"7442","attributes":{"canonicalTitle":"Attack on Titan","startDate":"2013-04-07","averageRating":"84.38","episodeCount":25,"synopsis":"Humanity fights titans.","posterImage":{"medium":"https://media.kitsu.app/anime/poster_images/7442/medium.jpg"},"coverImage":{"large":"https://media.kitsu.app/anime/cover_images/7442/large.jpg"}}}]}
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            }).build()
        val feed = KitsuAnimeAdapter(client = client).fetchHome().getOrThrow()
        assertEquals(1, feed.allItems.size)
        assertEquals("Attack on Titan", feed.allItems.first().title)
        assertEquals("8.4", feed.allItems.first().rating)
        assertEquals("25 eps", feed.allItems.first().episodeTag)
    }
}

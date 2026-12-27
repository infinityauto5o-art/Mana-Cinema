package com.example.data.api

import com.example.data.model.AdapterType
import com.example.data.model.ApiSourceConfig
import com.example.data.model.CatalogDetails
import com.example.data.model.CatalogItem
import com.example.data.model.EpisodeInfo
import com.example.data.model.HomeFeed
import com.example.data.model.HomeSection
import com.example.data.model.OttPlatform
import com.example.data.model.SourceDiagnostic
import com.example.data.model.StreamOption
import com.example.data.model.VisibilityOverride
import com.example.data.model.VisibilityPolicy
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class CatalogueAggregatorRepository {

    companion object {
        const val DEFAULT_CINEDHEU_URL = "https://code9xstudio.foxapp.workers.dev/api/"
    }

    private fun buildAdapter(source: ApiSourceConfig): CatalogueProviderAdapter? {
        if (source.baseUrl.isBlank()) return null
        val type = AdapterType.fromRaw(source.adapterType)
        val id = source.id.ifBlank { type.name.lowercase() }
        val lowerUrl = source.baseUrl.lowercase()
        return when {
            id == "cinemeta_public" || lowerUrl.contains("cinemeta") -> CinemetaAdapter(
                providerId = id,
                displayName = source.name.ifBlank { "Cinemeta Catalogue" },
                baseUrl = source.baseUrl,
                adapterType = type,
            )
            id == "kitsu_anime" || lowerUrl.contains("kitsu.io") -> KitsuAnimeAdapter(
                providerId = id,
                displayName = source.name.ifBlank { "Kitsu Anime" },
                baseUrl = source.baseUrl,
                adapterType = type,
            )
            else -> CineDheuAdapter(
                providerId = id,
                displayName = source.name.ifBlank { type.label },
                baseUrl = source.baseUrl,
                adapterType = type,
            )
        }
    }

    fun effectiveSources(configuredSources: List<ApiSourceConfig>): List<ApiSourceConfig> {
        val sorted = configuredSources.sortedBy { it.priority }
        return if (sorted.isNotEmpty()) {
            sorted
        } else {
            // Live public metadata sources (no API key required) ensure the catalogue works immediately.
            // Admins can override, disable, reorder, or register CineDheu/MovieBox sources in Firestore.
            listOf(
                ApiSourceConfig(
                    id = "cinemeta_public",
                    name = "Cinemeta Catalogue",
                    adapterType = AdapterType.CUSTOM_REST.name,
                    baseUrl = CinemetaAdapter.DEFAULT_CATALOG_BASE,
                    enabled = true,
                    priority = 1L,
                    categories = listOf("MOVIES", "SERIES"),
                ),
                ApiSourceConfig(
                    id = "kitsu_anime",
                    name = "Kitsu Anime",
                    adapterType = AdapterType.CUSTOM_REST.name,
                    baseUrl = KitsuAnimeAdapter.DEFAULT_BASE_URL,
                    enabled = true,
                    priority = 2L,
                    categories = listOf("ANIME"),
                ),
            )
        }
    }

    suspend fun fetchUnifiedHome(
        configuredSources: List<ApiSourceConfig>,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): HomeFeed = coroutineScope {
        val enabledSources = effectiveSources(configuredSources).filter { it.enabled && it.baseUrl.isNotBlank() }
        if (enabledSources.isEmpty()) {
            return@coroutineScope HomeFeed(
                diagnostics = listOf(
                    SourceDiagnostic("none", "No Enabled Sources", false, 0, 0, "Enable an API source in Admin Console.")
                )
            )
        }

        val deferredResults = enabledSources.map { source ->
            async {
                val adapter = buildAdapter(source)
                    ?: return@async source to Result.failure<HomeFeed>(IllegalArgumentException("Invalid base URL"))
                val start = System.currentTimeMillis()
                val res = adapter.fetchHome()
                val elapsed = System.currentTimeMillis() - start
                source to res.map { feed ->
                    if (feed.diagnostics.isEmpty()) {
                        feed.copy(
                            diagnostics = listOf(
                                SourceDiagnostic(source.id, source.name, true, elapsed, feed.allItems.size, "OK")
                            )
                        )
                    } else feed
                }
            }
        }

        val results = deferredResults.awaitAll()
        val featuredPool = mutableListOf<CatalogItem>()
        val ottPool = mutableListOf<OttPlatform>()
        val sectionPool = mutableListOf<HomeSection>()
        val allPool = mutableListOf<CatalogItem>()
        val genresPool = linkedSetOf<String>()
        val langsPool = linkedSetOf<String>()
        val diagnostics = mutableListOf<SourceDiagnostic>()
        var anyFailure = false

        results.forEach { (source, result) ->
            result.onSuccess { feed ->
                featuredPool.addAll(feed.featured)
                ottPool.addAll(feed.ottPlatforms)
                sectionPool.addAll(feed.sections)
                allPool.addAll(feed.allItems)
                genresPool.addAll(feed.genres)
                langsPool.addAll(feed.languages)
                diagnostics.addAll(feed.diagnostics)
            }.onFailure { err ->
                anyFailure = true
                diagnostics.add(
                    SourceDiagnostic(
                        sourceId = source.id,
                        sourceName = source.name,
                        ok = false,
                        latencyMs = 0L,
                        itemCount = 0,
                        message = err.message ?: "Request failed",
                    )
                )
            }
        }

        // Apply centralized visibility policies & admin metadata overrides deterministically
        val visibleAll = applyVisibilityAndMerge(allPool, policy, overrides)
        val visibleMap = visibleAll.associateBy { it.canonicalId }

        val visibleFeatured = deduplicate(featuredPool)
            .mapNotNull { visibleMap[it.canonicalId] ?: applySingleVisibility(it, policy, overrides) }
            .ifEmpty { visibleAll.take(6) }

        val visibleSections = sectionPool.mapNotNull { section ->
            val filteredItems = deduplicate(section.items)
                .mapNotNull { visibleMap[it.canonicalId] ?: applySingleVisibility(it, policy, overrides) }
            if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
        }

        HomeFeed(
            featured = visibleFeatured,
            ottPlatforms = ottPool.distinctBy { it.slug },
            sections = visibleSections,
            allItems = visibleAll,
            genres = genresPool.toList(),
            languages = langsPool.toList(),
            diagnostics = diagnostics,
            isPartialFailure = anyFailure && visibleAll.isNotEmpty(),
        )
    }

    suspend fun searchUnified(
        query: String,
        configuredSources: List<ApiSourceConfig>,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): Pair<List<CatalogItem>, List<SourceDiagnostic>> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList<CatalogItem>() to emptyList()
        val enabledSources = effectiveSources(configuredSources).filter { it.enabled && it.baseUrl.isNotBlank() }
        val results = enabledSources.map { source ->
            async {
                val adapter = buildAdapter(source)
                    ?: return@async Triple(source, 0L, Result.failure<List<CatalogItem>>(IllegalArgumentException("Invalid base URL")))
                val start = System.currentTimeMillis()
                val res = adapter.search(query)
                Triple(source, System.currentTimeMillis() - start, res)
            }
        }.awaitAll()

        val items = mutableListOf<CatalogItem>()
        val diagnostics = mutableListOf<SourceDiagnostic>()
        results.forEach { (source, latency, res) ->
            res.onSuccess { list ->
                items.addAll(list)
                diagnostics.add(SourceDiagnostic(source.id, source.name, true, latency, list.size, "OK"))
            }.onFailure { err ->
                diagnostics.add(SourceDiagnostic(source.id, source.name, false, latency, 0, err.message ?: "Error"))
            }
        }
        applyVisibilityAndMerge(items, policy, overrides) to diagnostics
    }

    suspend fun fetchOttCatalog(
        slug: String,
        configuredSources: List<ApiSourceConfig>,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): Result<List<CatalogItem>> {
        val enabledSources = effectiveSources(configuredSources).filter { it.enabled && it.baseUrl.isNotBlank() }
        val source = enabledSources.firstOrNull {
            AdapterType.fromRaw(it.adapterType) == AdapterType.CINEDHEU || it.id == "cinemeta_public"
        } ?: enabledSources.firstOrNull()
            ?: return Result.failure(IllegalStateException("No enabled API sources."))
        val adapter = buildAdapter(source) ?: return Result.failure(IllegalStateException("Invalid API source URL."))
        return adapter.fetchOttCatalog(slug).map { list ->
            applyVisibilityAndMerge(list, policy, overrides)
        }
    }

    suspend fun fetchDetails(
        item: CatalogItem,
        configuredSources: List<ApiSourceConfig>,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): Result<CatalogDetails> {
        val source = effectiveSources(configuredSources).firstOrNull { it.id == item.providerId }
            ?: effectiveSources(configuredSources).firstOrNull { it.enabled }
            ?: return Result.failure(IllegalStateException("Provider source is unavailable."))
        val adapter = buildAdapter(source) ?: return Result.failure(IllegalStateException("Invalid provider URL."))
        return adapter.fetchDetails(item.contentUrl, item).map { details ->
            val mergedItem = applySingleVisibility(details.item, policy, overrides) ?: details.item
            val filteredRelated = applyVisibilityAndMerge(details.relatedItems, policy, overrides)
            details.copy(item = mergedItem, relatedItems = filteredRelated)
        }
    }

    suspend fun fetchEpisodes(
        item: CatalogItem,
        season: String,
        configuredSources: List<ApiSourceConfig>,
    ): Result<List<EpisodeInfo>> {
        val source = effectiveSources(configuredSources).firstOrNull { it.id == item.providerId }
            ?: effectiveSources(configuredSources).firstOrNull { it.enabled }
            ?: return Result.failure(IllegalStateException("Provider source is unavailable."))
        val adapter = buildAdapter(source) ?: return Result.failure(IllegalStateException("Invalid provider URL."))
        return adapter.fetchEpisodes(item.contentUrl, season)
    }

    suspend fun fetchStreams(
        item: CatalogItem,
        episodeId: String,
        configuredSources: List<ApiSourceConfig>,
    ): Result<List<StreamOption>> {
        val source = effectiveSources(configuredSources).firstOrNull { it.id == item.providerId }
            ?: effectiveSources(configuredSources).firstOrNull { it.enabled }
            ?: return Result.failure(IllegalStateException("Provider source is unavailable."))
        val adapter = buildAdapter(source) ?: return Result.failure(IllegalStateException("Invalid provider URL."))
        return adapter.fetchStreams(item.contentUrl, episodeId)
    }

    suspend fun testSource(source: ApiSourceConfig): AdapterHealthResult {
        val adapter = buildAdapter(source)
            ?: return AdapterHealthResult(false, 0, 0, "Invalid or empty base URL", false)
        return adapter.healthCheck()
    }

    private fun deduplicate(items: List<CatalogItem>): List<CatalogItem> {
        val grouped = linkedMapOf<String, CatalogItem>()
        items.forEach { item ->
            val existing = grouped[item.canonicalId]
            if (existing == null) {
                grouped[item.canonicalId] = item
            } else {
                val mergedSources = (existing.provenanceSources + item.provenanceSources).distinct()
                grouped[item.canonicalId] = existing.copy(
                    posterUrl = existing.posterUrl.ifBlank { item.posterUrl },
                    backdropUrl = existing.backdropUrl.ifBlank { item.backdropUrl },
                    rating = existing.rating.ifBlank { item.rating },
                    quality = existing.quality.ifBlank { item.quality },
                    synopsis = existing.synopsis.ifBlank { item.synopsis },
                    genres = (existing.genres + item.genres).distinct(),
                    languages = (existing.languages + item.languages).distinct(),
                    provenanceSources = mergedSources,
                )
            }
        }
        return grouped.values.toList()
    }

    private fun applyVisibilityAndMerge(
        items: List<CatalogItem>,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): List<CatalogItem> {
        return deduplicate(items).mapNotNull { applySingleVisibility(it, policy, overrides) }
    }

    private fun applySingleVisibility(
        item: CatalogItem,
        policy: VisibilityPolicy,
        overrides: Map<String, VisibilityOverride>,
    ): CatalogItem? {
        val override = overrides[item.canonicalId]
        val hasNewerIndividualOverride = override != null && override.policyGeneration >= policy.generation

        val isVisible = if (hasNewerIndividualOverride) {
            override!!.status == "PUBLISHED"
        } else {
            val categoryBlocked = policy.hiddenCategories.any { it.equals(item.type.name, ignoreCase = true) }
            !policy.globalHidden && !categoryBlocked && (override == null || override.status == "PUBLISHED")
        }
        if (!isVisible) return null

        return if (override != null) {
            item.copy(
                title = override.title.ifBlank { item.title },
                posterUrl = override.customPosterUrl.ifBlank { item.posterUrl },
                backdropUrl = override.customBackdropUrl.ifBlank { item.backdropUrl },
                synopsis = override.customSynopsis.ifBlank { item.synopsis },
                quality = override.customQuality.ifBlank { item.quality },
                languages = if (override.customLanguage.isNotBlank()) listOf(override.customLanguage) else item.languages,
                genres = override.genres.ifEmpty { item.genres },
                visibilityStatus = override.status,
                downloadable = override.downloadable || item.downloadable,
            )
        } else {
            item
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.core.UiState
import com.example.core.UrlValidator
import com.example.data.model.AppConfig
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.HomeFeed
import com.example.data.model.OttPlatform
import com.example.data.model.WatchProgressEntry
import com.example.ui.components.ManaBrandLogo
import com.example.ui.components.ManaErrorState
import com.example.ui.components.ManaLoadingView
import com.example.ui.components.PosterCard
import com.example.ui.components.RankedPosterCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaHighlightCyan
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSuccess
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaSurfaceElevated
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.theme.ManaWarning
import kotlinx.coroutines.delay

@Composable
fun UserHomeScreen(
    feedState: UiState<HomeFeed>,
    appConfig: AppConfig,
    watchProgress: List<WatchProgressEntry>,
    notificationCount: Int,
    photoUrl: String?,
    showProvenance: Boolean,
    isInWatchlist: (String) -> Boolean,
    onRetry: () -> Unit,
    onCategoryClick: (ContentType?) -> Unit,
    onSearchClick: () -> Unit,
    onChatClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    onPlayClick: (CatalogItem) -> Unit,
    onToggleWatchlist: (CatalogItem) -> Unit,
    onOttClick: (OttPlatform) -> Unit,
    onSeeAllSection: (String, List<CatalogItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ManaBackground),
    ) {
        // Top App Bar matching Mana Cinema reference
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ManaBrandLogo(size = 32.dp, showWordmark = true)
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onChatClick,
                modifier = Modifier.testTag("home_ai_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Mana Concierge AI",
                    tint = ManaHighlightCyan,
                )
            }
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.testTag("home_search_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = ManaTextPrimary,
                )
            }
            Box {
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier.testTag("home_notifications_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = "Notifications",
                        tint = ManaTextPrimary,
                    )
                }
                if (notificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ManaPrimary),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onProfileClick)
                    .testTag("home_profile_button"),
                contentAlignment = Alignment.Center,
            ) {
                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "Profile",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, ManaPrimary.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
                    )
                } else {
                    Surface(
                        color = ManaPrimary,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("M", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        // Category pills row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                CategoryPill("TV Shows") { onCategoryClick(ContentType.SERIES) }
            }
            item {
                CategoryPill("Movies") { onCategoryClick(ContentType.MOVIE) }
            }
            item {
                CategoryPill("Anime") { onCategoryClick(ContentType.ANIME) }
            }
            item {
                CategoryPill("Categories") { onCategoryClick(null) }
            }
        }

        when (feedState) {
            is UiState.Loading -> ManaLoadingView("Loading live catalogue...")
            is UiState.Error -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                ManaErrorState(message = feedState.message, onRetry = onRetry)
            }
            is UiState.Success -> {
                val feed = feedState.data
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 104.dp),
                ) {
                    if (appConfig.maintenanceMode) {
                        item {
                            Surface(
                                color = Color(0xFF332308),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ManaWarning.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "Maintenance: ${appConfig.maintenanceMessage}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFDE68A),
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    if (appConfig.forceUpdate && appConfig.latestVersion.isNotBlank() && appConfig.latestVersion != BuildConfig.VERSION_NAME) {
                        item {
                            val hasSafeRepo = UrlValidator.isSafeHttpsUrl(appConfig.releaseRepoUrl)
                            Surface(
                                color = Color(0xFF28080F),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ManaPrimary.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .then(
                                        if (hasSafeRepo) {
                                            Modifier.clickable {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(appConfig.releaseRepoUrl)))
                                                }
                                            }
                                        } else Modifier
                                    ),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Update available: v${appConfig.latestVersion} (installed v${BuildConfig.VERSION_NAME})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                    if (appConfig.updateMessage.isNotBlank()) {
                                        Text(
                                            text = appConfig.updateMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ManaTextSecondary,
                                        )
                                    }
                                    if (hasSafeRepo) {
                                        Text(
                                            text = "Tap to open GitHub Releases →",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ManaHighlightCyan,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (feed.isPartialFailure) {
                        item {
                            Surface(
                                color = ManaSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ManaWarning.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Some providers did not respond. Showing available catalogue.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ManaWarning,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = onRetry) {
                                        Icon(Icons.Rounded.Refresh, "Refresh", tint = ManaWarning, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Featured portrait hero carousel
                    if (feed.featured.isNotEmpty()) {
                        item {
                            FeaturedCarousel(
                                items = feed.featured,
                                isInWatchlist = isInWatchlist,
                                onPlayClick = onPlayClick,
                                onDetailsClick = onItemClick,
                                onToggleWatchlist = onToggleWatchlist,
                            )
                        }
                    } else if (feed.allItems.isEmpty()) {
                        item {
                            ManaErrorState(
                                message = "No visible titles right now. Check enabled API sources or visibility policies in the Admin Console.",
                                onRetry = onRetry,
                            )
                        }
                    }

                    // OTT Platforms row (live from provider + quick access)
                    val platforms = feed.ottPlatforms.ifEmpty {
                        listOf(
                            OttPlatform("netflix", "Netflix"),
                            OttPlatform("prime-video", "Prime Video"),
                            OttPlatform("hotstar", "JioHotstar"),
                            OttPlatform("apple-tv", "Apple TV+"),
                            OttPlatform("hbo-max", "HBO Max"),
                            OttPlatform("disney-plus", "Disney+"),
                        )
                    }
                    item {
                        Spacer(Modifier.height(10.dp))
                        SectionHeader("OTT Platforms")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(platforms) { index, platform ->
                                OttShortcutTile(
                                    platform = platform,
                                    accentIndex = index,
                                    onClick = { onOttClick(platform) },
                                )
                            }
                        }
                    }

                    // Live status / Updates pill bar matching reference
                    item {
                        Surface(
                            color = Color(0xFF0E1420),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color(0xFF1F314D)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .clickable(onClick = onNotificationsClick),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(ManaSuccess),
                                )
                                Text(
                                    text = appConfig.statusMessage.ifBlank { "Live sync active • Tap for latest updates" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ManaTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // Continue Watching row if available
                    if (watchProgress.isNotEmpty()) {
                        item {
                            SectionHeader("Continue Watching")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(watchProgress.take(10), key = { it.canonicalId }) { entry ->
                                    val mapped = CatalogItem(
                                        canonicalId = entry.canonicalId,
                                        providerId = entry.providerId,
                                        providerContentId = entry.canonicalId,
                                        contentUrl = entry.contentUrl,
                                        sourceName = "History",
                                        title = entry.title,
                                        type = ContentType.fromRaw(entry.type),
                                        posterUrl = entry.posterUrl,
                                        episodeTag = "${entry.progressPercent}% watched",
                                    )
                                    PosterCard(
                                        item = mapped,
                                        onClick = { onItemClick(mapped) },
                                        cardWidth = 114.dp,
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                    }

                    // Dynamic provider sections
                    items(feed.sections, key = { it.id }) { section ->
                        Spacer(Modifier.height(6.dp))
                        SectionHeader(
                            title = section.title,
                            onSeeAll = { onSeeAllSection(section.title, section.items) },
                        )
                        if (section.ranked) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(section.items.take(10)) { index, item ->
                                    RankedPosterCard(
                                        rank = index + 1,
                                        item = item,
                                        onClick = { onItemClick(item) },
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(section.items, key = { "${section.id}_${it.canonicalId}" }) { item ->
                                    PosterCard(
                                        item = item,
                                        onClick = { onItemClick(item) },
                                        showProvenance = showProvenance,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        color = ManaSurfaceElevated.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("category_pill_${label.lowercase().replace(" ", "_")}"),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = ManaTextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun FeaturedCarousel(
    items: List<CatalogItem>,
    isInWatchlist: (String) -> Boolean,
    onPlayClick: (CatalogItem) -> Unit,
    onDetailsClick: (CatalogItem) -> Unit,
    onToggleWatchlist: (CatalogItem) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size.coerceAtMost(8) })
    LaunchedEffect(pagerState.pageCount) {
        if (pagerState.pageCount <= 1) return@LaunchedEffect
        while (true) {
            delay(5500L)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % pagerState.pageCount
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) { page ->
            val item = items[page]
            val saved = isInWatchlist(item.canonicalId)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, ManaHighlightCyan.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                    .clickable { onDetailsClick(item) },
            ) {
                if (item.backdropUrl.isNotBlank() || item.posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = item.posterUrl.ifBlank { item.backdropUrl },
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFF3A0E16), ManaBackground))),
                    )
                }

                // Cinematic gradient scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.12f),
                                0.78f to Color.Black.copy(alpha = 0.78f),
                                1.0f to Color(0xF208080A),
                            )
                        ),
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    val statusLabel = item.uploadTime.ifBlank {
                        if (item.quality.isNotBlank()) "Featured • ${item.quality}" else "Featured on Mana Cinema"
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = ManaHighlightCyan,
                        maxLines = 1,
                    )
                    if (item.genres.isNotEmpty() || item.languages.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        val tags = (item.genres.take(4).ifEmpty { item.languages.take(3) })
                        Text(
                            text = tags.joinToString("  •  "),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = { onPlayClick(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("hero_play_button"),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onToggleWatchlist(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xCC2A2A30),
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("hero_mylist_button"),
                        ) {
                            Icon(
                                imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (saved) "In List" else "My List", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Pagination dots
        Row(
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pagerState.pageCount) { idx ->
                val active = idx == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (active) 22.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (active) ManaPrimary else Color.White.copy(alpha = 0.35f)),
                )
            }
        }
    }
}

@Composable
private fun OttShortcutTile(
    platform: OttPlatform,
    accentIndex: Int,
    onClick: () -> Unit,
) {
    val gradients = listOf(
        listOf(Color(0xFF0072FF), Color(0xFFC800FF)),
        listOf(Color(0xFF7B00FF), Color(0xFF2B0070)),
        listOf(Color(0xFF151518), Color(0xFF050507)),
        listOf(Color(0xFF006D9E), Color(0xFF00B4D8)),
        listOf(Color(0xFF0B256B), Color(0xFF07133B)),
        listOf(Color(0xFFB30721), Color(0xFF3A0710)),
    )
    val palette = gradients[accentIndex % gradients.size]
    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, ManaPrimary.copy(alpha = 0.45f)),
        modifier = Modifier
            .size(78.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("ott_tile_${platform.slug}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(palette))
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (platform.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = platform.imageUrl,
                    contentDescription = platform.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.LiveTv,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = platform.name,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

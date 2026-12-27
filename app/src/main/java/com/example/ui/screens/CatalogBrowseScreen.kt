package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.UiState
import com.example.data.model.CatalogItem
import com.example.ui.components.ManaErrorState
import com.example.ui.components.ManaLoadingView
import com.example.ui.components.PosterCard
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSurfaceElevated
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary

@Composable
fun CatalogBrowseScreen(
    title: String,
    itemsState: UiState<List<CatalogItem>>,
    showProvenance: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onItemClick: (CatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (showBack) BackHandler(onBack = onBack)

    var selectedGenre by remember(title) { mutableStateOf("All") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ManaBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ManaTextPrimary)
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = ManaTextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (showBack) 4.dp else 12.dp),
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Rounded.Refresh, "Refresh", tint = ManaTextPrimary)
            }
        }

        when (itemsState) {
            is UiState.Loading -> ManaLoadingView("Loading $title...")
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                ManaErrorState(itemsState.message, onRetry = onRefresh)
            }
            is UiState.Success -> {
                val allItems = itemsState.data
                val genres = remember(allItems) {
                    listOf("All") + allItems.flatMap { it.genres }.distinct().take(12)
                }
                if (genres.size > 1) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(genres) { genre ->
                            FilterChip(
                                selected = selectedGenre == genre,
                                onClick = { selectedGenre = genre },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ManaPrimary,
                                    selectedLabelColor = Color.White,
                                    containerColor = ManaSurfaceElevated,
                                    labelColor = ManaTextSecondary,
                                ),
                            )
                        }
                    }
                }
                val filtered = remember(allItems, selectedGenre) {
                    if (selectedGenre == "All") allItems
                    else allItems.filter { it.genres.any { g -> g.equals(selectedGenre, ignoreCase = true) } }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No titles available in $title right now.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ManaTextSecondary,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(filtered, key = { it.canonicalId }) { item ->
                            PosterCard(
                                item = item,
                                onClick = { onItemClick(item) },
                                showProvenance = showProvenance,
                            )
                        }
                    }
                }
            }
        }
    }
}

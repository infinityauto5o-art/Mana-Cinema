package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.UrlValidator
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.VisibilityOverride
import com.example.data.model.VisibilityPolicy
import com.example.ui.components.StatusPill
import com.example.ui.components.healthColor
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSuccess
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaSurfaceElevated
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.theme.ManaWarning

private data class AdminContentRow(
    val canonicalKey: String,
    val providerId: String,
    val contentUrl: String,
    val title: String,
    val type: ContentType,
    val posterUrl: String,
    val quality: String,
    val language: String,
    val status: String,
    val synopsis: String,
    val downloadable: Boolean,
)

@Composable
fun AdminContentScreen(
    catalogItems: List<CatalogItem>,
    visibilityPolicy: VisibilityPolicy,
    visibilityOverrides: List<VisibilityOverride>,
    onBulkVisibility: (Boolean, List<String>, String) -> Unit,
    onSaveOverride: (VisibilityOverride) -> Unit,
    onRefresh: () -> Unit,
) {
    var filterTab by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var confirmBulkAction by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var editingRow by remember { mutableStateOf<AdminContentRow?>(null) }
    val selectedKeys = remember { mutableStateListOf<String>() }

    val rows = remember(catalogItems, visibilityOverrides) {
        val map = linkedMapOf<String, AdminContentRow>()
        visibilityOverrides.forEach { ov ->
            map[ov.canonicalKey] = AdminContentRow(
                canonicalKey = ov.canonicalKey,
                providerId = ov.providerId,
                contentUrl = ov.contentUrl,
                title = ov.title,
                type = ContentType.fromRaw(ov.type),
                posterUrl = ov.customPosterUrl,
                quality = ov.customQuality,
                language = ov.customLanguage,
                status = ov.status,
                synopsis = ov.customSynopsis,
                downloadable = ov.downloadable,
            )
        }
        catalogItems.forEach { item ->
            val key = UrlValidator.sanitizeDocumentId(item.canonicalId, "ov")
            if (!map.containsKey(key)) {
                map[key] = AdminContentRow(
                    canonicalKey = key,
                    providerId = item.providerId,
                    contentUrl = item.contentUrl,
                    title = item.title,
                    type = item.type,
                    posterUrl = item.posterUrl,
                    quality = item.quality,
                    language = item.languages.joinToString(", "),
                    status = item.visibilityStatus,
                    synopsis = item.synopsis,
                    downloadable = item.downloadable,
                )
            }
        }
        map.values.toList()
    }

    val filtered = remember(rows, filterTab, search) {
        rows.filter { row ->
            val tabMatch = when (filterTab) {
                "MOVIES" -> row.type == ContentType.MOVIE
                "SERIES" -> row.type == ContentType.SERIES
                "ANIME" -> row.type == ContentType.ANIME
                "HIDDEN" -> row.status == "HIDDEN"
                "DRAFT" -> row.status == "DRAFT"
                else -> true
            }
            val searchMatch = search.isBlank() || row.title.contains(search, ignoreCase = true)
            tabMatch && searchMatch
        }
    }

    Scaffold(
        containerColor = ManaBackground,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRow = AdminContentRow(
                        canonicalKey = "manual_${System.currentTimeMillis() % 100000}",
                        providerId = "manual",
                        contentUrl = "",
                        title = "",
                        type = ContentType.MOVIE,
                        posterUrl = "",
                        quality = "1080p",
                        language = "Hindi",
                        status = "PUBLISHED",
                        synopsis = "",
                        downloadable = false,
                    )
                },
                containerColor = ManaPrimary,
                contentColor = Color.White,
            ) {
                Icon(Icons.Rounded.Add, "Add or override content")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Content Management", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
                    Text(
                        "Policy gen v${visibilityPolicy.generation} • Global: ${if (visibilityPolicy.globalHidden) "HIDDEN" else "VISIBLE"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ManaTextSecondary,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, "Refresh", tint = ManaTextPrimary)
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search catalogue items...") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listOf("ALL", "MOVIES", "SERIES", "ANIME", "HIDDEN", "DRAFT")) { tab ->
                    FilterChip(
                        selected = filterTab == tab,
                        onClick = { filterTab = tab },
                        label = { Text(tab) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ManaPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = ManaSurfaceElevated,
                            labelColor = ManaTextSecondary,
                        ),
                    )
                }
            }

            // Bulk actions bar with confirmation
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { confirmBulkAction = false to "ALL" },
                    colors = ButtonDefaults.buttonColors(containerColor = ManaSuccess.copy(alpha = 0.2f)),
                    border = BorderStroke(1.dp, ManaSuccess),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Enable All", color = ManaSuccess, fontSize = 12.spFont())
                }
                OutlinedButton(
                    onClick = { confirmBulkAction = true to "ALL" },
                    border = BorderStroke(1.dp, ManaPrimary),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Disable All", color = ManaPrimary, fontSize = 12.spFont())
                }
            }

            if (selectedKeys.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selectedKeys.size} selected", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                    TextButton(onClick = {
                        selectedKeys.forEach { key ->
                            rows.firstOrNull { it.canonicalKey == key }?.let { r ->
                                onSaveOverride(
                                    VisibilityOverride(
                                        canonicalKey = r.canonicalKey,
                                        providerId = r.providerId,
                                        contentUrl = r.contentUrl,
                                        title = r.title,
                                        type = r.type.name,
                                        status = "PUBLISHED",
                                        customPosterUrl = r.posterUrl,
                                        customQuality = r.quality,
                                        customLanguage = r.language,
                                        customSynopsis = r.synopsis,
                                        downloadable = r.downloadable,
                                    )
                                )
                            }
                        }
                        selectedKeys.clear()
                    }) { Text("Publish", color = ManaSuccess) }
                    TextButton(onClick = {
                        selectedKeys.forEach { key ->
                            rows.firstOrNull { it.canonicalKey == key }?.let { r ->
                                onSaveOverride(
                                    VisibilityOverride(
                                        canonicalKey = r.canonicalKey,
                                        providerId = r.providerId,
                                        contentUrl = r.contentUrl,
                                        title = r.title,
                                        type = r.type.name,
                                        status = "HIDDEN",
                                        customPosterUrl = r.posterUrl,
                                        customQuality = r.quality,
                                        customLanguage = r.language,
                                        customSynopsis = r.synopsis,
                                        downloadable = r.downloadable,
                                    )
                                )
                            }
                        }
                        selectedKeys.clear()
                    }) { Text("Hide", color = ManaWarning) }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.canonicalKey }) { row ->
                    val checked = selectedKeys.contains(row.canonicalKey)
                    Surface(
                        color = ManaSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ManaBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedKeys.add(row.canonicalKey) else selectedKeys.remove(row.canonicalKey)
                                },
                            )
                            if (row.posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = row.posterUrl,
                                    contentDescription = row.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 42.dp, height = 58.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleSmall, color = ManaTextPrimary, maxLines = 1)
                                Text(
                                    "${row.type.label} • ${row.quality.ifBlank { "Auto" }} • ${row.providerId}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ManaTextSecondary,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(4.dp))
                                StatusPill(row.status, healthColor(row.status))
                            }
                            IconButton(onClick = { editingRow = row }) {
                                Icon(Icons.Rounded.Edit, "Edit metadata", tint = ManaTextSecondary)
                            }
                            Switch(
                                checked = row.status == "PUBLISHED",
                                onCheckedChange = { visible ->
                                    onSaveOverride(
                                        VisibilityOverride(
                                            canonicalKey = row.canonicalKey,
                                            providerId = row.providerId,
                                            contentUrl = row.contentUrl,
                                            title = row.title,
                                            type = row.type.name,
                                            status = if (visible) "PUBLISHED" else "HIDDEN",
                                            customPosterUrl = row.posterUrl,
                                            customQuality = row.quality,
                                            customLanguage = row.language,
                                            customSynopsis = row.synopsis,
                                            downloadable = row.downloadable,
                                        )
                                    )
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = ManaPrimary),
                            )
                        }
                    }
                }
            }
        }
    }

    confirmBulkAction?.let { (hideAll, scopeLabel) ->
        AlertDialog(
            onDismissRequest = { confirmBulkAction = null },
            containerColor = ManaSurfaceElevated,
            title = { Text(if (hideAll) "Disable All Content?" else "Enable All Content?", color = ManaTextPrimary) },
            text = {
                Text(
                    "This increments policyGeneration and overrides older per-item visibility states for scope: $scopeLabel across all connected user apps.",
                    color = ManaTextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onBulkVisibility(
                            hideAll,
                            if (hideAll) listOf("MOVIE", "SERIES", "ANIME", "LIVE_TV") else emptyList(),
                            if (hideAll) "BULK_DISABLE_ALL" else "BULK_ENABLE_ALL",
                        )
                        confirmBulkAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = if (hideAll) ManaPrimary else ManaSuccess),
                ) { Text("Confirm", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkAction = null }) { Text("Cancel", color = ManaTextSecondary) }
            },
        )
    }

    editingRow?.let { row ->
        var title by remember(row.canonicalKey) { mutableStateOf(row.title) }
        var poster by remember(row.canonicalKey) { mutableStateOf(row.posterUrl) }
        var quality by remember(row.canonicalKey) { mutableStateOf(row.quality) }
        var lang by remember(row.canonicalKey) { mutableStateOf(row.language) }
        var synopsis by remember(row.canonicalKey) { mutableStateOf(row.synopsis) }
        var status by remember(row.canonicalKey) { mutableStateOf(row.status) }
        var type by remember(row.canonicalKey) { mutableStateOf(row.type) }
        var downloadable by remember(row.canonicalKey) { mutableStateOf(row.downloadable) }
        var validationError by remember(row.canonicalKey) { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingRow = null },
            containerColor = ManaSurfaceElevated,
            title = { Text("Add / Edit Content Metadata", color = ManaTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; validationError = null },
                        label = { Text("Title *") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = poster,
                        onValueChange = { poster = it; validationError = null },
                        label = { Text("Poster HTTPS URL") },
                        singleLine = true,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = quality, onValueChange = { quality = it }, label = { Text("Quality") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = lang, onValueChange = { lang = it }, label = { Text("Language") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = synopsis, onValueChange = { synopsis = it }, label = { Text("Synopsis") }, maxLines = 3)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ContentType.entries) { ct ->
                            FilterChip(selected = type == ct, onClick = { type = ct }, label = { Text(ct.label) })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PUBLISHED", "DRAFT", "HIDDEN")) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow Download (if licensed)", style = MaterialTheme.typography.bodySmall, color = ManaTextPrimary)
                        Switch(checked = downloadable, onCheckedChange = { downloadable = it })
                    }
                    validationError?.let { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFB4AB))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isBlank()) {
                            validationError = "Title is required."
                            return@Button
                        }
                        if (poster.isNotBlank() && !UrlValidator.isSafeHttpsUrl(poster)) {
                            validationError = "Poster URL must be a valid public HTTPS URL."
                            return@Button
                        }
                        onSaveOverride(
                            VisibilityOverride(
                                canonicalKey = row.canonicalKey,
                                providerId = row.providerId,
                                contentUrl = row.contentUrl,
                                title = title.trim(),
                                type = type.name,
                                status = status,
                                customPosterUrl = poster.trim(),
                                customQuality = quality.trim(),
                                customLanguage = lang.trim(),
                                customSynopsis = synopsis.trim(),
                                downloadable = downloadable,
                            )
                        )
                        editingRow = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ManaPrimary),
                ) { Text("Save", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { editingRow = null }) { Text("Cancel", color = ManaTextSecondary) }
            },
        )
    }
}

@Composable
private fun Int.spFont() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

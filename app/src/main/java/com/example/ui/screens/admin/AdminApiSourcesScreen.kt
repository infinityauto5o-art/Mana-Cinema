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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.UrlValidator
import com.example.data.api.CatalogueAggregatorRepository
import com.example.data.model.AdapterType
import com.example.data.model.ApiSourceConfig
import com.example.ui.components.StatusPill
import com.example.ui.components.healthColor
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.theme.MonoFontFamily

@Composable
fun AdminApiSourcesScreen(
    sources: List<ApiSourceConfig>,
    testingSourceIds: Set<String>,
    onSaveSource: (ApiSourceConfig, Boolean) -> Unit,
    onDeleteSource: (ApiSourceConfig) -> Unit,
    onTestSource: (ApiSourceConfig) -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newAdapter by remember { mutableStateOf(AdapterType.CINEDHEU) }
    var newPriority by remember { mutableStateOf("2") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var urlError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("API Sources", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
                    Text("HTTPS-only with SSRF & redirect protection", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                }
            }
        }

        // Bootstrap button for CineDheu if not yet stored in Firestore
        if (sources.none { it.adapterType == AdapterType.CINEDHEU.name }) {
            item {
                OutlinedButton(
                    onClick = {
                        onSaveSource(
                            ApiSourceConfig(
                                id = "cinedheu_primary",
                                name = "CineDheu API",
                                adapterType = AdapterType.CINEDHEU.name,
                                baseUrl = CatalogueAggregatorRepository.DEFAULT_CINEDHEU_URL,
                                enabled = true,
                                priority = 1L,
                                categories = listOf("MOVIES", "SERIES", "ANIME"),
                            ),
                            true,
                        )
                    },
                    border = BorderStroke(1.dp, ManaPrimary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, null, tint = ManaPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Register Default CineDheu API", color = Color.White)
                }
            }
        }

        items(sources, key = { it.id }) { src ->
            val isTesting = testingSourceIds.contains(src.id)
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
                            Text(
                                UrlValidator.sanitizeForLog(src.baseUrl),
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = ManaTextSecondary,
                                maxLines = 1,
                            )
                        }
                        Switch(
                            checked = src.enabled,
                            onCheckedChange = { onSaveSource(src.copy(enabled = it), false) },
                            colors = SwitchDefaults.colors(checkedTrackColor = ManaPrimary),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill(src.healthStatus, healthColor(src.healthStatus))
                        Text("P${src.priority} • ${src.adapterType}", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                        if (src.lastLatencyMs > 0) {
                            Text("${src.lastLatencyMs}ms", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                        }
                    }
                    if (src.lastError.isNotBlank()) {
                        Text(src.lastError, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFFB4AB))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onTestSource(src) },
                            enabled = !isTesting,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ManaPrimary)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test Live")
                            }
                        }
                        IconButton(onClick = { onDeleteSource(src) }) {
                            Icon(Icons.Rounded.DeleteOutline, "Remove source", tint = ManaPrimary)
                        }
                    }
                }
            }
        }

        // Add New API Source Form matching reference
        item {
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ManaPrimary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add New API Source", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it; nameError = null },
                        label = { Text("Source Name") },
                        placeholder = { Text("e.g., MovieBox Proxy") },
                        isError = nameError != null,
                        supportingText = nameError?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it; urlError = null },
                        label = { Text("HTTPS Base URL") },
                        placeholder = { Text("https://api.example.com/") },
                        isError = urlError != null,
                        supportingText = urlError?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = newPriority,
                        onValueChange = { newPriority = it.filter { c -> c.isDigit() } },
                        label = { Text("Priority (lower = first)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AdapterType.entries) { type ->
                            FilterChip(
                                selected = newAdapter == type,
                                onClick = { newAdapter = type },
                                label = { Text(type.label) },
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (newName.trim().length < 2) {
                                nameError = "Enter a source name (min 2 characters)."
                                return@Button
                            }
                            if (!UrlValidator.isSafeHttpsUrl(newUrl)) {
                                urlError = "Enter a valid public HTTPS URL (no localhost/private IPs)."
                                return@Button
                            }
                            onSaveSource(
                                ApiSourceConfig(
                                    name = newName.trim(),
                                    adapterType = newAdapter.name,
                                    baseUrl = UrlValidator.ensureTrailingSlash(newUrl.trim()),
                                    enabled = true,
                                    priority = newPriority.toLongOrNull() ?: 10L,
                                    categories = listOf("MOVIES", "SERIES", "ANIME"),
                                ),
                                true,
                            )
                            newName = ""
                            newUrl = ""
                            nameError = null
                            urlError = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ManaPrimary),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("Add Source", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

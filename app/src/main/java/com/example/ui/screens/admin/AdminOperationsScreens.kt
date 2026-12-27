package com.example.ui.screens.admin

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ApiHealthCheckRecord
import com.example.data.model.ApiSourceConfig
import com.example.data.model.AppConfig
import com.example.data.model.AppNotificationRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.CatalogItem
import com.example.data.model.DownloadPolicyConfig
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityPolicy
import com.example.ui.components.StatusPill
import com.example.ui.components.healthColor
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaHighlightCyan
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSuccess
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.theme.MonoFontFamily

@Composable
fun AdminUsersScreen(
    users: List<UserProfile>,
    onUpdateUserStatus: (String, String, String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(users, query) {
        if (query.isBlank()) users
        else users.filter {
            it.displayName.contains(query, ignoreCase = true) ||
                it.email.contains(query, ignoreCase = true) ||
                it.userId.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Users & Members (${users.size})", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search by name, email or UID...") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        items(filtered, key = { it.id.ifBlank { it.userId } }) { u ->
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(u.displayName.ifBlank { "Mana User" }, style = MaterialTheme.typography.titleSmall, color = ManaTextPrimary)
                            Text(u.email.ifBlank { "Email hidden" }, style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                        }
                        StatusPill(u.status, healthColor(u.status))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(u.membership, if (u.membership == "PREMIUM") ManaHighlightCyan else ManaTextSecondary)
                        StatusPill(u.role, if (u.role == "ADMIN") ManaPrimary else ManaTextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val nextStatus = if (u.status == "ACTIVE") "SUSPENDED" else "ACTIVE"
                        OutlinedButton(
                            enabled = u.userId.isNotBlank(),
                            onClick = { onUpdateUserStatus(u.userId, nextStatus, u.membership) },
                        ) {
                            Text(if (u.status == "ACTIVE") "Suspend" else "Reactivate", color = if (u.status == "ACTIVE") ManaPrimary else ManaSuccess)
                        }
                        val nextTier = if (u.membership == "FREE") "PREMIUM" else "FREE"
                        OutlinedButton(
                            enabled = u.userId.isNotBlank(),
                            onClick = { onUpdateUserStatus(u.userId, u.status, nextTier) },
                        ) {
                            Text("Set $nextTier", color = ManaTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminNotificationsScreen(
    notifications: List<AppNotificationRecord>,
    onPublish: (String, String, String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf("ALL") }
    var scheduledFor by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Notifications", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
            Spacer(Modifier.height(8.dp))
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Message *") }, maxLines = 4, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("ALL", "FREE", "PREMIUM")) { aud ->
                            FilterChip(selected = audience == aud, onClick = { audience = aud }, label = { Text(aud) })
                        }
                    }
                    OutlinedTextField(
                        value = scheduledFor,
                        onValueChange = { scheduledFor = it },
                        label = { Text("Schedule Label (Optional)") },
                        placeholder = { Text("e.g., Tomorrow 18:00 UTC") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            if (title.isNotBlank() && message.isNotBlank()) {
                                onPublish(title, message, audience, scheduledFor)
                                title = ""
                                message = ""
                                scheduledFor = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ManaPrimary),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) {
                        Text(if (scheduledFor.isBlank()) "Send Notification" else "Schedule Notification", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item { Text("Delivery History (${notifications.size})", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary) }
        items(notifications, key = { it.id }) { notif ->
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(notif.title, style = MaterialTheme.typography.titleSmall, color = ManaTextPrimary, modifier = Modifier.weight(1f))
                        StatusPill(notif.status, healthColor(notif.status))
                    }
                    Text(notif.message, style = MaterialTheme.typography.bodySmall, color = ManaTextSecondary)
                    Text("Audience: ${notif.audience}", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                }
            }
        }
    }
}

@Composable
fun AdminDownloadControlScreen(
    policy: DownloadPolicyConfig,
    sources: List<ApiSourceConfig>,
    onSavePolicy: (DownloadPolicyConfig) -> Unit,
) {
    var enabled by remember(policy) { mutableStateOf(policy.enabled) }
    var movies by remember(policy) { mutableStateOf(policy.moviesEnabled) }
    var series by remember(policy) { mutableStateOf(policy.seriesEnabled) }
    var anime by remember(policy) { mutableStateOf(policy.animeEnabled) }
    var maxConcurrent by remember(policy) { mutableStateOf(policy.maxConcurrent.toString()) }
    var maxSize by remember(policy) { mutableStateOf(policy.maxFileSizeGb.toString()) }
    var blockedSources by remember(policy) { mutableStateOf(policy.blockedSourceIds.toSet()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Download Control", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
            Text("Centralized policy synced to every user device", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
        }
        item {
            Surface(color = ManaSurface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ManaBorder)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PolicySwitch("Global Downloads", enabled) { enabled = it }
                    PolicySwitch("Movie Downloads", movies) { movies = it }
                    PolicySwitch("Series Downloads", series) { series = it }
                    PolicySwitch("Anime Downloads", anime) { anime = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = maxConcurrent,
                            onValueChange = { maxConcurrent = it.filter { c -> c.isDigit() } },
                            label = { Text("Max Concurrent") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = maxSize,
                            onValueChange = { maxSize = it.filter { c -> c.isDigit() } },
                            label = { Text("Max Size (GB)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                    }
                }
            }
        }
        if (sources.isNotEmpty()) {
            item { Text("Per-Source Restrictions", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary) }
            items(sources, key = { it.id }) { src ->
                val isBlocked = blockedSources.contains(src.id)
                Surface(color = ManaSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ManaBorder)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(src.name, color = ManaTextPrimary)
                        Switch(
                            checked = !isBlocked,
                            onCheckedChange = { allowed ->
                                blockedSources = if (allowed) blockedSources - src.id else blockedSources + src.id
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = ManaPrimary),
                        )
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    onSavePolicy(
                        policy.copy(
                            enabled = enabled,
                            moviesEnabled = movies,
                            seriesEnabled = series,
                            animeEnabled = anime,
                            maxConcurrent = (maxConcurrent.toLongOrNull() ?: 3L).coerceIn(1L, 10L),
                            maxFileSizeGb = (maxSize.toLongOrNull() ?: 5L).coerceIn(1L, 50L),
                            blockedSourceIds = blockedSources.toList(),
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ManaPrimary),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Save Download Policy", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun AdminAppManagementScreen(
    config: AppConfig,
    onSaveConfig: (AppConfig) -> Unit,
) {
    var latest by remember(config) { mutableStateOf(config.latestVersion) }
    var minSup by remember(config) { mutableStateOf(config.minSupportedVersion) }
    var forceUpdate by remember(config) { mutableStateOf(config.forceUpdate) }
    var updateMsg by remember(config) { mutableStateOf(config.updateMessage) }
    var maintenance by remember(config) { mutableStateOf(config.maintenanceMode) }
    var maintMsg by remember(config) { mutableStateOf(config.maintenanceMessage) }
    var downtime by remember(config) { mutableStateOf(config.scheduledDowntime) }
    var timezone by remember(config) { mutableStateOf(config.timezone) }
    var statusMsg by remember(config) { mutableStateOf(config.statusMessage) }
    var repoUrl by remember(config) { mutableStateOf(config.releaseRepoUrl) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Text("App Management", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary) }
        item {
            Surface(color = ManaSurface, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ManaBorder)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = latest, onValueChange = { latest = it }, label = { Text("Latest Version") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = minSup, onValueChange = { minSup = it }, label = { Text("Min Supported") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    PolicySwitch("Force Update Prompt", forceUpdate) { forceUpdate = it }
                    OutlinedTextField(value = updateMsg, onValueChange = { updateMsg = it }, label = { Text("Update Message") }, modifier = Modifier.fillMaxWidth())
                    PolicySwitch("Maintenance Mode", maintenance) { maintenance = it }
                    OutlinedTextField(value = maintMsg, onValueChange = { maintMsg = it }, label = { Text("Maintenance Banner Message") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = downtime, onValueChange = { downtime = it }, label = { Text("Scheduled Downtime") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = timezone, onValueChange = { timezone = it }, label = { Text("Timezone") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = statusMsg, onValueChange = { statusMsg = it }, label = { Text("Public Status Bar Message") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = repoUrl, onValueChange = { repoUrl = it }, label = { Text("GitHub Releases Repo URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Button(
                        onClick = {
                            onSaveConfig(
                                config.copy(
                                    latestVersion = latest,
                                    minSupportedVersion = minSup,
                                    forceUpdate = forceUpdate,
                                    updateMessage = updateMsg,
                                    maintenanceMode = maintenance,
                                    maintenanceMessage = maintMsg,
                                    scheduledDowntime = downtime,
                                    timezone = timezone,
                                    statusMessage = statusMsg,
                                    releaseRepoUrl = repoUrl,
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ManaPrimary),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text("Save App Config", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
fun AdminAnalyticsScreen(
    users: List<UserProfile>,
    catalogItems: List<CatalogItem>,
    apiSources: List<ApiSourceConfig>,
    healthChecks: List<ApiHealthCheckRecord>,
    downloadsCount: Int,
) {
    val successRate = if (healthChecks.isEmpty()) 0 else {
        (healthChecks.count { it.status != "OFFLINE" } * 100) / healthChecks.size
    }
    val avgLatency = if (healthChecks.isEmpty()) 0L else {
        healthChecks.map { it.latencyMs }.average().toLong()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Analytics", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
            Text("Authentic metrics from Firestore & live provider checks", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatBox("Users", "${users.size}", ManaHighlightCyan, Modifier.weight(1f))
                StatBox("Catalog", "${catalogItems.size}", ManaPrimary, Modifier.weight(1f))
                StatBox("Downloads", "$downloadsCount", ManaSuccess, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatBox("API Uptime", if (healthChecks.isEmpty()) "—" else "$successRate%", ManaSuccess, Modifier.weight(1f))
                StatBox("Avg Latency", if (healthChecks.isEmpty()) "—" else "${avgLatency}ms", ManaHighlightCyan, Modifier.weight(1f))
                StatBox("Providers", "${apiSources.size}", Color(0xFFA855F7), Modifier.weight(1f))
            }
        }
        item {
            Text("Top Genres in Current Feed", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
        }
        val genreCounts = catalogItems.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8)
        items(genreCounts) { (genre, count) ->
            Surface(color = ManaSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ManaBorder)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(genre, color = ManaTextPrimary)
                    Text("$count titles", color = ManaPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun AdminLogsScreen(
    auditLogs: List<AuditLogEntry>,
    healthChecks: List<ApiHealthCheckRecord>,
    apiSources: List<ApiSourceConfig>,
    visibilityPolicy: VisibilityPolicy,
    downloadPolicy: DownloadPolicyConfig,
    appConfig: AppConfig,
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf("AUDIT") }

    val exportConfig: () -> Unit = {
        val summary = buildString {
            appendLine("{")
            appendLine("  \"appVersion\": \"${appConfig.latestVersion}\",")
            appendLine("  \"maintenanceMode\": ${appConfig.maintenanceMode},")
            appendLine("  \"visibilityGeneration\": ${visibilityPolicy.generation},")
            appendLine("  \"downloadsEnabled\": ${downloadPolicy.enabled},")
            appendLine("  \"sourcesCount\": ${apiSources.size}")
            append("}")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Mana Cinema Config Export")
            putExtra(Intent.EXTRA_TEXT, summary)
        }
        context.startActivity(Intent.createChooser(intent, "Export Configuration"))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Logs & Audit Trail", style = MaterialTheme.typography.headlineSmall, color = ManaTextPrimary)
                OutlinedButton(onClick = exportConfig) { Text("Export") }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == "AUDIT", onClick = { tab = "AUDIT" }, label = { Text("Audit (${auditLogs.size})") })
                FilterChip(selected = tab == "API", onClick = { tab = "API" }, label = { Text("API Health (${healthChecks.size})") })
            }
        }
        if (tab == "AUDIT") {
            items(auditLogs, key = { it.id }) { log ->
                Surface(color = ManaSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ManaBorder)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.action, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelLarge, color = ManaTextPrimary)
                            StatusPill(log.outcome, healthColor(log.outcome))
                        }
                        Text("Target: ${log.target}", style = MaterialTheme.typography.labelSmall, color = ManaHighlightCyan)
                        Text(log.details, style = MaterialTheme.typography.bodySmall, color = ManaTextSecondary)
                    }
                }
            }
        } else {
            items(healthChecks, key = { it.id }) { hc ->
                Surface(color = ManaSurface, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ManaBorder)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(hc.sourceName, style = MaterialTheme.typography.titleSmall, color = ManaTextPrimary)
                            StatusPill(hc.status, healthColor(hc.status))
                        }
                        Text(
                            "HTTP ${hc.httpCode} • ${hc.latencyMs}ms",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = ManaHighlightCyan,
                        )
                        Text(hc.summary, style = MaterialTheme.typography.bodySmall, color = ManaTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicySwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ManaTextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedTrackColor = ManaPrimary))
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = ManaSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
        }
    }
}

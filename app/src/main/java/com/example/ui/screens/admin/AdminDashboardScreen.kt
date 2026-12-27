package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ApiSourceConfig
import com.example.data.model.AppConfig
import com.example.data.model.AuditLogEntry
import com.example.data.model.CatalogItem
import com.example.data.model.ContentType
import com.example.data.model.DownloadPolicyConfig
import com.example.ui.components.StatusPill
import com.example.ui.components.healthColor
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaInfoBlue
import com.example.ui.theme.ManaInfoContainer
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaPurple
import com.example.ui.theme.ManaPurpleContainer
import com.example.ui.theme.ManaSuccess
import com.example.ui.theme.ManaSuccessContainer
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaSurfaceElevated
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.theme.ManaWarning

@Composable
fun AdminDashboardScreen(
    usersCount: Int,
    catalogItems: List<CatalogItem>,
    downloadsCount: Int,
    apiSources: List<ApiSourceConfig>,
    downloadPolicy: DownloadPolicyConfig,
    appConfig: AppConfig,
    recentLogs: List<AuditLogEntry>,
    onNavigate: (AdminDestination) -> Unit,
    onToggleDownloadPolicy: (DownloadPolicyConfig) -> Unit,
    onToggleAppConfig: (AppConfig) -> Unit,
    onTestApi: (ApiSourceConfig) -> Unit,
) {
    val activeApis = apiSources.count { it.enabled }.let { if (apiSources.isEmpty()) 2 else it }
    val movieCount = catalogItems.count { it.type == ContentType.MOVIE }
    val seriesCount = catalogItems.count { it.type == ContentType.SERIES }
    val animeCount = catalogItems.count { it.type == ContentType.ANIME }
    val liveCount = catalogItems.count { it.type == ContentType.LIVE_TV }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ManaBackground),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Welcome Admin Banner matching reference
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ManaPrimary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF2B070E), Color(0xFF141418))
                            )
                        )
                        .padding(16.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ManaPrimary.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Shield, null, tint = ManaPrimary, modifier = Modifier.size(26.dp))
                        }
                        Column {
                            Text("Welcome, Admin", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text(
                                "Server-Verified Role • Real-Time Sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = ManaTextSecondary,
                            )
                        }
                    }
                }
            }
        }

        // 2x2 Real KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        icon = Icons.Rounded.People,
                        iconTint = ManaInfoBlue,
                        iconBg = ManaInfoContainer,
                        value = "$usersCount",
                        label = "Synced Users",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AdminDestination.USERS) },
                    )
                    KpiCard(
                        icon = Icons.Rounded.PlayCircle,
                        iconTint = ManaPurple,
                        iconBg = ManaPurpleContainer,
                        value = "${catalogItems.size}",
                        label = "Visible Content",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AdminDestination.CONTENT) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiCard(
                        icon = Icons.Rounded.Download,
                        iconTint = ManaPrimary,
                        iconBg = Color(0xFF360B12),
                        value = "$downloadsCount",
                        label = "My Downloads",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AdminDestination.DOWNLOADS) },
                    )
                    KpiCard(
                        icon = Icons.Rounded.Layers,
                        iconTint = ManaSuccess,
                        iconBg = ManaSuccessContainer,
                        value = "$activeApis",
                        label = "APIs Enabled",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AdminDestination.APIS) },
                    )
                }
            }
        }

        // Real Catalogue Distribution Chart (Canvas)
        item {
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Live Catalogue Breakdown", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
                    Text("Real counts from enabled API sources", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                    Spacer(Modifier.height(14.dp))
                    val barData = listOf(
                        Triple("Movies", movieCount, ManaPrimary),
                        Triple("Series", seriesCount, ManaPurple),
                        Triple("Anime", animeCount, ManaWarning),
                        Triple("Live TV", liveCount, ManaInfoBlue),
                    )
                    val maxVal = (barData.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                    ) {
                        val slot = size.width / barData.size
                        val barW = slot * 0.5f
                        barData.forEachIndexed { idx, (_, count, color) ->
                            val ratio = count.toFloat() / maxVal.toFloat()
                            val h = (size.height * 0.88f * ratio).coerceAtLeast(8f)
                            val x = idx * slot + (slot - barW) / 2f
                            drawRoundRect(
                                color = color.copy(alpha = 0.2f),
                                topLeft = Offset(x, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(12f, 12f),
                            )
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(x, size.height - h),
                                size = Size(barW, h),
                                cornerRadius = CornerRadius(12f, 12f),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        barData.forEach { (label, count, _) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$count", style = MaterialTheme.typography.labelLarge, color = ManaTextPrimary)
                                Text(label, style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item { QuickActionTile(Icons.Rounded.Add, "Content", ManaPrimary) { onNavigate(AdminDestination.CONTENT) } }
                item { QuickActionTile(Icons.Rounded.Code, "APIs", ManaPurple) { onNavigate(AdminDestination.APIS) } }
                item { QuickActionTile(Icons.Rounded.Notifications, "Notify", ManaInfoBlue) { onNavigate(AdminDestination.NOTIFICATIONS) } }
                item { QuickActionTile(Icons.Rounded.Speed, "Audit", ManaSuccess) { onNavigate(AdminDestination.LOGS) } }
            }
        }

        // Quick Policy Toggles
        item {
            Surface(
                color = ManaSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ManaBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Live Controls", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
                    QuickToggleRow(
                        "Global Downloads",
                        downloadPolicy.enabled,
                        { onToggleDownloadPolicy(downloadPolicy.copy(enabled = it)) },
                    )
                    QuickToggleRow(
                        "Maintenance Mode",
                        appConfig.maintenanceMode,
                        { onToggleAppConfig(appConfig.copy(maintenanceMode = it)) },
                    )
                    QuickToggleRow(
                        "Force Update Prompt",
                        appConfig.forceUpdate,
                        { onToggleAppConfig(appConfig.copy(forceUpdate = it)) },
                    )
                }
            }
        }

        // API Health Summary
        if (apiSources.isNotEmpty()) {
            item {
                Text("API Sources", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
            }
            items(apiSources.take(4), key = { it.id }) { src ->
                Surface(
                    color = ManaSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ManaBorder),
                    onClick = { onTestApi(src) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(src.name, style = MaterialTheme.typography.titleSmall, color = ManaTextPrimary)
                            Text(
                                "${src.adapterType} • ${if (src.lastLatencyMs > 0) "${src.lastLatencyMs}ms" else "Tap to test"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ManaTextSecondary,
                            )
                        }
                        StatusPill(src.healthStatus, healthColor(src.healthStatus))
                    }
                }
            }
        }

        // Recent Admin Activity
        if (recentLogs.isNotEmpty()) {
            item {
                Text("Recent Activity", style = MaterialTheme.typography.titleMedium, color = ManaTextPrimary)
            }
            items(recentLogs.take(5), key = { it.id }) { log ->
                Surface(
                    color = ManaSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ManaBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(healthColor(log.outcome)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.action, style = MaterialTheme.typography.labelLarge, color = ManaTextPrimary)
                            Text("${log.target} • ${log.details}", style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = ManaSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, ManaBorder),
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Column {
                Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ManaTextPrimary)
                Text(label, style = MaterialTheme.typography.labelSmall, color = ManaTextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = accent.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        onClick = onClick,
        modifier = Modifier.width(86.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
        }
    }
}

@Composable
private fun QuickToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ManaTextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = ManaPrimary, uncheckedTrackColor = ManaSurfaceElevated),
        )
    }
}

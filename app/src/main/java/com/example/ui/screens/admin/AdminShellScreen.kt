package com.example.ui.screens.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.core.UiState
import com.example.data.model.ApiHealthCheckRecord
import com.example.data.model.ApiSourceConfig
import com.example.data.model.AppConfig
import com.example.data.model.AppNotificationRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.DownloadPolicyConfig
import com.example.data.model.DownloadTaskRecord
import com.example.data.model.HomeFeed
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityOverride
import com.example.data.model.VisibilityPolicy
import com.example.ui.components.ManaBrandLogo
import com.example.ui.theme.ManaBackground
import com.example.ui.theme.ManaBorder
import com.example.ui.theme.ManaPrimary
import com.example.ui.theme.ManaSurface
import com.example.ui.theme.ManaTextPrimary
import com.example.ui.theme.ManaTextSecondary
import com.example.ui.viewmodel.MainAppViewModel
import kotlinx.coroutines.launch

enum class AdminDestination(val label: String, val icon: ImageVector) {
    DASHBOARD("Dashboard", Icons.Rounded.Dashboard),
    CONTENT("Content", Icons.Rounded.Layers),
    APIS("APIs", Icons.Rounded.Code),
    USERS("Users", Icons.Rounded.People),
    NOTIFICATIONS("Notifications", Icons.Rounded.Notifications),
    DOWNLOADS("Download Control", Icons.Rounded.Download),
    APP_MGMT("App Management", Icons.Rounded.PhoneAndroid),
    ANALYTICS("Analytics", Icons.Rounded.Analytics),
    LOGS("Logs & Audit", Icons.Rounded.History),
}

@Composable
fun AdminShellScreen(
    viewModel: MainAppViewModel,
    homeFeedState: UiState<HomeFeed>,
    apiSources: List<ApiSourceConfig>,
    visibilityPolicy: VisibilityPolicy,
    visibilityOverrides: List<VisibilityOverride>,
    downloadPolicy: DownloadPolicyConfig,
    appConfig: AppConfig,
    allUsers: List<UserProfile>,
    notifications: List<AppNotificationRecord>,
    downloads: List<DownloadTaskRecord>,
    auditLogs: List<AuditLogEntry>,
    healthChecks: List<ApiHealthCheckRecord>,
    testingSourceIds: Set<String>,
    onExitToUserApp: () -> Unit,
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var activeDest by remember { mutableStateOf(AdminDestination.DASHBOARD) }
    val feedItems = (homeFeedState as? UiState.Success)?.data?.allItems.orEmpty()

    BackHandler(onBack = {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            onExitToUserApp()
        }
    })

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color(0xFF0C0C10),
                modifier = Modifier.width(280.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    ManaBrandLogo(
                        size = 36.dp,
                        showWordmark = true,
                        subtitle = "Admin Panel v${BuildConfig.VERSION_NAME}",
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                    HorizontalDivider(color = ManaBorder)
                    Spacer(Modifier.height(10.dp))
                    AdminDestination.entries.forEach { dest ->
                        NavigationDrawerItem(
                            icon = { Icon(dest.icon, null) },
                            label = { Text(dest.label, fontWeight = FontWeight.Medium) },
                            selected = activeDest == dest,
                            onClick = {
                                activeDest = dest
                                scope.launch { drawerState.close() }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = ManaPrimary,
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                unselectedIconColor = ManaTextSecondary,
                                unselectedTextColor = ManaTextPrimary,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = ManaBorder)
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = ManaSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ManaPrimary.copy(alpha = 0.6f)),
                        onClick = onExitToUserApp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, tint = ManaPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("View User App", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
    ) {
        Scaffold(
            containerColor = ManaBackground,
            topBar = {
                Surface(color = Color(0xFF0B0B0E)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Rounded.Menu, "Open admin menu", tint = ManaTextPrimary)
                        }
                        ManaBrandLogo(
                            size = 28.dp,
                            showWordmark = true,
                            subtitle = "Admin Panel v${BuildConfig.VERSION_NAME}",
                        )
                        Spacer(Modifier.weight(1f))
                        Surface(
                            color = Color(0xFF28080F),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, ManaPrimary.copy(alpha = 0.6f)),
                            onClick = onExitToUserApp,
                            modifier = Modifier.testTag("admin_view_user_app_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, tint = ManaPrimary, modifier = Modifier.size(14.dp))
                                Text("User App", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            bottomBar = {
                val quickTabs = listOf(
                    AdminDestination.DASHBOARD,
                    AdminDestination.CONTENT,
                    AdminDestination.APIS,
                    AdminDestination.USERS,
                    AdminDestination.ANALYTICS,
                )
                Surface(
                    color = Color(0xFF0B0B0E),
                    tonalElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                    ) {
                        quickTabs.forEach { dest ->
                            val selected = activeDest == dest
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) ManaPrimary else Color.Transparent)
                                    .clickable { activeDest = dest }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    dest.icon,
                                    contentDescription = dest.label,
                                    tint = if (selected) Color.White else ManaTextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = dest.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else ManaTextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                when (activeDest) {
                    AdminDestination.DASHBOARD -> AdminDashboardScreen(
                        usersCount = allUsers.size,
                        catalogItems = feedItems,
                        downloadsCount = downloads.size,
                        apiSources = apiSources,
                        downloadPolicy = downloadPolicy,
                        appConfig = appConfig,
                        recentLogs = auditLogs,
                        onNavigate = { activeDest = it },
                        onToggleDownloadPolicy = { viewModel.saveDownloadPolicy(it) },
                        onToggleAppConfig = { viewModel.saveAppConfig(it) },
                        onTestApi = { viewModel.testApiSource(it) },
                    )
                    AdminDestination.CONTENT -> AdminContentScreen(
                        catalogItems = feedItems,
                        visibilityPolicy = visibilityPolicy,
                        visibilityOverrides = visibilityOverrides,
                        onBulkVisibility = { hidden, cats, label -> viewModel.applyBulkVisibility(hidden, cats, label) },
                        onSaveOverride = { viewModel.saveContentOverride(it) },
                        onRefresh = { viewModel.refreshHomeFeed() },
                    )
                    AdminDestination.APIS -> AdminApiSourcesScreen(
                        sources = apiSources,
                        testingSourceIds = testingSourceIds,
                        onSaveSource = { src, isNew -> viewModel.saveApiSource(src, isNew) },
                        onDeleteSource = { viewModel.deleteApiSource(it) },
                        onTestSource = { viewModel.testApiSource(it) },
                    )
                    AdminDestination.USERS -> AdminUsersScreen(
                        users = allUsers,
                        onUpdateUserStatus = { targetUid, status, tier -> viewModel.updateUserStatus(targetUid, status, tier) },
                    )
                    AdminDestination.NOTIFICATIONS -> AdminNotificationsScreen(
                        notifications = notifications,
                        onPublish = { title, msg, audience, sched -> viewModel.sendNotification(title, msg, audience, sched) },
                    )
                    AdminDestination.DOWNLOADS -> AdminDownloadControlScreen(
                        policy = downloadPolicy,
                        sources = apiSources,
                        onSavePolicy = { viewModel.saveDownloadPolicy(it) },
                    )
                    AdminDestination.APP_MGMT -> AdminAppManagementScreen(
                        config = appConfig,
                        onSaveConfig = { viewModel.saveAppConfig(it) },
                    )
                    AdminDestination.ANALYTICS -> AdminAnalyticsScreen(
                        users = allUsers,
                        catalogItems = feedItems,
                        apiSources = apiSources,
                        healthChecks = healthChecks,
                        downloadsCount = downloads.size,
                    )
                    AdminDestination.LOGS -> AdminLogsScreen(
                        auditLogs = auditLogs,
                        healthChecks = healthChecks,
                        apiSources = apiSources,
                        visibilityPolicy = visibilityPolicy,
                        downloadPolicy = downloadPolicy,
                        appConfig = appConfig,
                    )
                }
            }
        }
    }
}

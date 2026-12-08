package com.cellzing.networktools.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.AppDataSortOption
import com.cellzing.networktools.data.network.AppDataUsageItem
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.DataUsageNetworkFilter
import com.cellzing.networktools.data.network.DataUsagePeriod
import com.cellzing.networktools.data.network.NetworkControlActions
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.AppShareDonutChart
import com.cellzing.networktools.ui.components.DailyUsageTrendChart
import com.cellzing.networktools.ui.components.DataLimitConfigDialog
import com.cellzing.networktools.ui.components.DataLimitQuotaCard
import com.cellzing.networktools.ui.components.TopAppsHorizontalBarChart
import com.cellzing.networktools.ui.components.formatDataSize
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataUsageScreen(
    state: NetworkUiState,
    onSelectPeriod: (DataUsagePeriod) -> Unit,
    onSelectNetworkFilter: (DataUsageNetworkFilter) -> Unit,
    onRefreshDataUsage: () -> Unit,
    onSaveDataLimitConfig: (limitGb: Float, warningPct: Int, billingDay: Int, alertsEnabled: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val context = LocalContext.current
    val snapshot = state.dataUsage
    val prefs = state.preferences
    val telemetryColors = LocalTelemetryColors.current

    var showLimitDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOption by remember { mutableStateOf(AppDataSortOption.TOTAL) }
    var includeSystemApps by remember { mutableStateOf(true) }

    fun dispatchLaunch(outcome: ControlLaunchOutcome) {
        when (outcome) {
            is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
        }
    }

    val displayedApps = remember(snapshot.apps, searchQuery, sortOption, includeSystemApps) {
        val base = snapshot.apps.filter { app ->
            val matchesSystem = includeSystemApps || !app.isSystemGroup
            val matchesSearch = searchQuery.isBlank() ||
                app.appName.contains(searchQuery, ignoreCase = true) ||
                (app.packageName?.contains(searchQuery, ignoreCase = true) == true)
            matchesSystem && matchesSearch
        }
        when (sortOption) {
            AppDataSortOption.TOTAL -> base.sortedByDescending { it.totalBytes }
            AppDataSortOption.DOWNLOAD -> base.sortedByDescending { it.rxBytes }
            AppDataSortOption.UPLOAD -> base.sortedByDescending { it.txBytes }
            AppDataSortOption.BACKGROUND -> base.sortedByDescending { it.backgroundBytes }
        }
    }

    if (showLimitDialog) {
        DataLimitConfigDialog(
            currentLimitGb = prefs.monthlyDataLimitGb,
            currentWarningPercent = prefs.dataWarningThresholdPercent,
            currentBillingStartDay = prefs.billingCycleStartDay,
            currentAlertEnabled = prefs.dataUsageAlertEnabled,
            onDismiss = { showLimitDialog = false },
            onSave = { limitGb, warningPct, billingDay, alertsEnabled ->
                onSaveDataLimitConfig(limitGb, warningPct, billingDay, alertsEnabled)
                showLimitDialog = false
                onShowMessage("${s.usageLimitSavedPrefix} (${limitGb.toInt()} GB)")
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header & Refresh
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.data_usage_monitor_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.data_usage_monitor_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onRefreshDataUsage,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_data_usage_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = s.usageRefreshCd,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (snapshot.isLoading) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        // 2. Usage Access Permission Prompt (if PACKAGE_USAGE_STATS not yet allowed)
        item {
            AnimatedVisibility(visible = !snapshot.hasUsageAccess) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = s.usageAccessBannerTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = s.usageAccessBannerDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { dispatchLaunch(NetworkControlActions.openUsageAccessSettings(context)) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("grant_usage_access_button")
                        ) {
                            Text(s.usageOpenAccessSettingsBtn)
                        }
                    }
                }
            }
        }

        // 3. Monthly Data Limit & Quota Ring
        item {
            DataLimitQuotaCard(
                snapshot = snapshot,
                preferences = prefs,
                onEditLimitClick = { showLimitDialog = true }
            )
        }

        // 4. Period & Transport Filter Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = s.usagePeriodNetworkTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DataUsagePeriod.entries.forEach { period ->
                            FilterChip(
                                selected = snapshot.period == period,
                                onClick = { onSelectPeriod(period) },
                                label = { Text(period.localizedLabel(s)) },
                                modifier = Modifier.testTag("usage_period_${period.name}")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DataUsageNetworkFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = snapshot.networkFilter == filter,
                                onClick = { onSelectNetworkFilter(filter) },
                                label = { Text(filter.localizedLabel(s)) },
                                modifier = Modifier.testTag("usage_network_${filter.name}")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TransportSummaryBadge(
                            icon = Icons.Rounded.CellTower,
                            title = s.usageMobileShort,
                            value = formatDataSize(snapshot.totalMobileBytes),
                            accent = telemetryColors.excellent,
                            modifier = Modifier.weight(1f)
                        )
                        TransportSummaryBadge(
                            icon = Icons.Rounded.Wifi,
                            title = s.dataUsageWifiFilter,
                            value = formatDataSize(snapshot.totalWifiBytes),
                            accent = telemetryColors.download,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 5. Visual Charts (Donut, Daily Trend, Horizontal Stacked Bars)
        item {
            AppShareDonutChart(
                apps = displayedApps.ifEmpty { snapshot.apps },
                networkFilter = snapshot.networkFilter
            )
        }

        item {
            DailyUsageTrendChart(
                points = snapshot.dailyPoints,
                period = snapshot.period,
                networkFilter = snapshot.networkFilter,
                monthlyLimitGb = prefs.monthlyDataLimitGb,
                cycleDaysTotal = snapshot.cycleDaysTotal
            )
        }

        item {
            TopAppsHorizontalBarChart(
                apps = displayedApps.ifEmpty { snapshot.apps }
            )
        }

        // 6. Search, Sort & App-by-App Management List
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${s.usageAppDetailsTitle} (${displayedApps.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(s.dataUsageSearchHint) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = s.clear)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("data_usage_search_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppDataSortOption.entries.forEach { option ->
                            FilterChip(
                                selected = sortOption == option,
                                onClick = { sortOption = option },
                                label = { Text(option.localizedLabel(s)) },
                                modifier = Modifier.testTag("usage_sort_${option.name}")
                            )
                        }
                        FilterChip(
                            selected = includeSystemApps,
                            onClick = { includeSystemApps = !includeSystemApps },
                            label = { Text(if (includeSystemApps) s.usageIncludeSystemChip else s.usageUserAppsChip) },
                            modifier = Modifier.testTag("usage_toggle_system_apps")
                        )
                    }
                }
            }
        }

        if (displayedApps.isEmpty()) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (!snapshot.hasUsageAccess) {
                                s.usageNoAccessListMsg
                            } else {
                                s.usageNoMatchListMsg
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = displayedApps,
                key = { it.uid },
                contentType = { "app_usage_row" }
            ) { app ->
                AppDataUsageRowCard(
                    app = app,
                    onManageAppData = { pkg, label ->
                        dispatchLaunch(NetworkControlActions.openAppNetworkDetails(context, pkg, label))
                    }
                )
            }
        }
    }
}

@Composable
private fun TransportSummaryBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun AppDataUsageRowCard(
    app: AppDataUsageItem,
    onManageAppData: (packageName: String, label: String) -> Unit
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val bgRatio = if (app.totalBytes > 0L) {
        ((app.backgroundBytes.toDouble() / app.totalBytes.toDouble()) * 100.0).toInt()
    } else {
        0
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("app_usage_card_${app.uid}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (app.appIcon != null) {
                    Image(
                        bitmap = app.appIcon,
                        contentDescription = app.appName,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = app.appName,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!app.packageName.isNullOrBlank()) {
                        Text(
                            text = app.packageName,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatDataSize(app.totalBytes),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f%%", app.percentageOfTotal),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (app.percentageOfTotal / 100f).coerceIn(0.01f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "↓ ${formatDataSize(app.rxBytes)}   ↑ ${formatDataSize(app.txBytes)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = telemetryColors.download
                    )
                    Text(
                        text = "${s.usageBackgroundShort}: ${formatDataSize(app.backgroundBytes)} ($bgRatio%) • ${s.usageMobileShort}: ${formatDataSize(app.mobileBytes)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (bgRatio >= 50) telemetryColors.fair else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!app.packageName.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onManageAppData(app.packageName, app.appName) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("manage_app_data_${app.uid}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DataSaverOn,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(s.usageManageBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

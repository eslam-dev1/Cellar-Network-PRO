package com.cellzing.networktools.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cellzing.networktools.R
import com.cellzing.networktools.data.network.ControlLaunchOutcome
import com.cellzing.networktools.data.network.DataSaverState
import com.cellzing.networktools.data.network.NetworkControlActions
import com.cellzing.networktools.data.network.PreferredNetworkTarget
import com.cellzing.networktools.ui.NetworkUiState
import com.cellzing.networktools.ui.components.PreferredNetworkToggleCard
import com.cellzing.networktools.ui.components.formatDataSize
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun QuickSettingsScreen(
    state: NetworkUiState,
    onOpenDataUsageMonitor: () -> Unit,
    onOpenSimComparison: () -> Unit = {},
    onSelectPreferredNetworkMode: (PreferredNetworkTarget) -> Unit,
    onStartQuickNetworkReset: () -> Unit,
    onSetQuickSettingsOrder: (List<String>) -> Unit,
    onToggleFavoriteQuickSetting: (String) -> Unit,
    onToggleHiddenQuickSetting: (String) -> Unit,
    onResetQuickSettingsCustomization: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = appStrings()
    val haptic = LocalHapticFeedback.current
    val snapshot = state.telemetry
    val prefs = state.preferences
    val telemetryColors = LocalTelemetryColors.current
    val simCompTitle = stringResource(R.string.sim_comparison_title)
    val simCompSubtitle = stringResource(R.string.sim_comparison_card_subtitle)

    var isEditMode by remember { mutableStateOf(false) }
    var showFavoritesOnly by remember { mutableStateOf(false) }

    // Local working order during active drag-and-drop so swaps happen instantaneously
    var workingOrder by remember { mutableStateOf(prefs.quickSettingsOrder) }
    var draggedItemId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeightsPx = remember { mutableStateMapOf<String, Int>() }

    LaunchedEffect(prefs.quickSettingsOrder, draggedItemId) {
        if (draggedItemId == null) {
            workingOrder = prefs.quickSettingsOrder
        }
    }

    fun launch(outcome: ControlLaunchOutcome) {
        when (outcome) {
            is ControlLaunchOutcome.Opened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.FallbackOpened -> onShowMessage(outcome.message)
            is ControlLaunchOutcome.Failed -> onShowMessage(outcome.message)
        }
    }

    val catalogMap = remember(
        telemetryColors,
        context,
        onOpenDataUsageMonitor,
        onOpenSimComparison,
        onStartQuickNetworkReset,
        s,
        simCompTitle,
        simCompSubtitle
    ) {
        listOf(
            QuickIntentItem(
                id = "qs_dual_sim_comparison",
                category = s.qsCatMobileNet,
                title = simCompTitle,
                description = simCompSubtitle,
                intentLabel = "In-App • Dual-SIM Benchmark",
                icon = Icons.Rounded.SimCard,
                accent = telemetryColors.good,
                testTag = "qs_dual_sim_comparison",
                onClick = onOpenSimComparison
            ),
            QuickIntentItem(
                id = "qs_quick_reset",
                category = s.qsCatSignalBoost,
                title = s.tileResetTitle,
                description = s.qsItemResetDesc,
                intentLabel = "Quick Reset • ACTION_AIRPLANE_MODE",
                icon = Icons.Rounded.AirplanemodeActive,
                accent = telemetryColors.poor,
                testTag = "qs_quick_network_reset",
                onClick = onStartQuickNetworkReset
            ),
            QuickIntentItem(
                id = "qs_inapp_data_usage",
                category = s.qsCatDataLimits,
                title = s.qsItemDataUsageTitle,
                description = s.qsItemDataUsageDesc,
                intentLabel = "In-App Charts • NetworkStatsManager",
                icon = Icons.Rounded.PieChart,
                accent = telemetryColors.download,
                testTag = "qs_inapp_data_usage_monitor",
                onClick = onOpenDataUsageMonitor
            ),
            QuickIntentItem(
                id = "qs_mobile_network",
                category = s.qsCatMobileNet,
                title = s.tileMobileTitle,
                description = s.qsItemMobileDesc,
                intentLabel = "ACTION_DATA_ROAMING_SETTINGS",
                icon = Icons.Rounded.SimCard,
                accent = telemetryColors.excellent,
                testTag = "qs_mobile_network_settings",
                onClick = { launch(NetworkControlActions.openMobileNetworkSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_internet_panel",
                category = s.qsCatMobileNet,
                title = s.quickInternetPanelBtn,
                description = s.qsItemPanelDesc,
                intentLabel = "Panel.ACTION_INTERNET_CONNECTIVITY",
                icon = Icons.Rounded.Tune,
                accent = telemetryColors.good,
                testTag = "qs_internet_panel",
                onClick = { launch(NetworkControlActions.openInternetPanel(context)) }
            ),
            QuickIntentItem(
                id = "qs_operator",
                category = s.qsCatMobileNet,
                title = s.tileOperatorTitle,
                description = s.qsItemOperatorDesc,
                intentLabel = "ACTION_NETWORK_OPERATOR_SETTINGS",
                icon = Icons.Rounded.CellTower,
                accent = Color(0xFF8B7BFF),
                testTag = "qs_operator_settings",
                onClick = { launch(NetworkControlActions.openOperatorSelection(context)) }
            ),
            QuickIntentItem(
                id = "qs_apn",
                category = s.qsCatMobileNet,
                title = s.tileApnTitle,
                description = s.qsItemApnDesc,
                intentLabel = "ACTION_APN_SETTINGS",
                icon = Icons.Rounded.Router,
                accent = telemetryColors.fair,
                testTag = "qs_apn_settings",
                onClick = { launch(NetworkControlActions.openApnSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_radio_info",
                category = s.qsCatRadioAdv,
                title = s.qsItemRadioTitle,
                description = s.qsItemRadioDesc,
                intentLabel = "RadioInfo",
                icon = Icons.Rounded.SettingsInputAntenna,
                accent = telemetryColors.excellent,
                testTag = "qs_radio_info",
                onClick = { launch(NetworkControlActions.openRadioInfoMenu(context)) }
            ),
            QuickIntentItem(
                id = "qs_dialer_code",
                category = s.qsCatRadioAdv,
                title = s.qsItemDialerTitle,
                description = s.qsItemDialerDesc,
                intentLabel = "*#*#4636#*#*",
                icon = Icons.Rounded.Dialpad,
                accent = telemetryColors.good,
                testTag = "qs_dialer_code",
                onClick = { launch(NetworkControlActions.openTestingDialerCode(context)) }
            ),
            QuickIntentItem(
                id = "qs_data_usage_sys",
                category = s.qsCatDataLimits,
                title = s.qsItemSysDataTitle,
                description = s.qsItemSysDataDesc,
                intentLabel = "ACTION_DATA_USAGE_SETTINGS",
                icon = Icons.Rounded.DataUsage,
                accent = telemetryColors.good,
                testTag = "qs_data_usage_monitoring",
                onClick = { launch(NetworkControlActions.openDataUsageMonitoring(context)) }
            ),
            QuickIntentItem(
                id = "qs_data_saver",
                category = s.qsCatDataLimits,
                title = s.qsItemDataSaverTitle,
                description = s.qsItemDataSaverDesc,
                intentLabel = "ACTION_IGNORE_BACKGROUND_DATA",
                icon = Icons.Rounded.DataSaverOn,
                accent = telemetryColors.excellent,
                testTag = "qs_data_saver",
                onClick = { launch(NetworkControlActions.openDataSaverSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_roaming",
                category = s.qsCatRoamingAirplane,
                title = s.qsItemRoamingTitle,
                description = s.qsItemRoamingDesc,
                intentLabel = "ACTION_DATA_ROAMING_SETTINGS",
                icon = Icons.Rounded.Public,
                accent = telemetryColors.fair,
                testTag = "qs_roaming_settings",
                onClick = { launch(NetworkControlActions.openRoamingSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_airplane",
                category = s.qsCatRoamingAirplane,
                title = s.qsItemAirplaneTitle,
                description = s.qsItemAirplaneDesc,
                intentLabel = "ACTION_AIRPLANE_MODE_SETTINGS",
                icon = Icons.Rounded.AirplanemodeActive,
                accent = telemetryColors.poor,
                testTag = "qs_airplane_mode",
                onClick = { launch(NetworkControlActions.openAirplaneModeSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_wireless",
                category = s.qsCatWirelessVpn,
                title = s.qsItemWirelessTitle,
                description = s.qsItemWirelessDesc,
                intentLabel = "ACTION_WIRELESS_SETTINGS",
                icon = Icons.Rounded.SettingsEthernet,
                accent = Color(0xFF00C8FF),
                testTag = "qs_wireless_settings",
                onClick = { launch(NetworkControlActions.openWirelessSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_wifi",
                category = s.qsCatWirelessVpn,
                title = s.tileWifiTitle,
                description = s.qsItemWifiDesc,
                intentLabel = "ACTION_WIFI_SETTINGS",
                icon = Icons.Rounded.Wifi,
                accent = telemetryColors.good,
                testTag = "qs_wifi_settings",
                onClick = { launch(NetworkControlActions.openWifiSettings(context)) }
            ),
            QuickIntentItem(
                id = "qs_vpn",
                category = s.qsCatWirelessVpn,
                title = s.qsItemVpnTitle,
                description = s.qsItemVpnDesc,
                intentLabel = "ACTION_VPN_SETTINGS",
                icon = Icons.Rounded.VpnLock,
                accent = Color(0xFF38BDF8),
                testTag = "qs_vpn_settings",
                onClick = { launch(NetworkControlActions.openVpnSettings(context)) }
            )
        ).associateBy { it.id }
    }

    val orderedAllItems = remember(workingOrder, catalogMap) {
        val ordered = workingOrder.mapNotNull { catalogMap[it] }
        val orderedIds = workingOrder.toSet()
        val missing = catalogMap.values.filter { it.id !in orderedIds }
        missing + ordered
    }

    val visibleItems = remember(
        orderedAllItems,
        prefs.hiddenQuickSettingIds,
        prefs.favoriteQuickSettingIds,
        showFavoritesOnly
    ) {
        orderedAllItems.filter { item ->
            val isVisible = item.id !in prefs.hiddenQuickSettingIds
            val matchesFav = !showFavoritesOnly || item.id in prefs.favoriteQuickSettingIds
            isVisible && matchesFav
        }
    }

    fun moveItemByOffset(id: String, delta: Int) {
        val current = workingOrder.toMutableList()
        val index = current.indexOf(id)
        val targetIndex = index + delta
        if (index >= 0 && targetIndex in current.indices) {
            val moved = current.removeAt(index)
            current.add(targetIndex, moved)
            workingOrder = current
            onSetQuickSettingsOrder(current)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun promoteFavoritesToTop() {
        val favs = workingOrder.filter { it in prefs.favoriteQuickSettingIds }
        val others = workingOrder.filterNot { it in prefs.favoriteQuickSettingIds }
        val next = favs + others
        workingOrder = next
        onSetQuickSettingsOrder(next)
        onShowMessage(s.qsFavsPromotedMsg)
    }

    val latestWorkingOrder by rememberUpdatedState(workingOrder)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header & Live Status Summary
        item(key = "header_summary") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.quick_settings_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.quick_settings_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusChip(
                            label = s.qsRoamingLabel,
                            value = if (snapshot.isRoaming) s.active else s.stopped,
                            accent = if (snapshot.isRoaming) telemetryColors.fair else telemetryColors.excellent,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            label = s.qsDataSaverLabel,
                            value = when (snapshot.dataSaverState) {
                                DataSaverState.ENABLED -> s.dataSaverEnabled
                                DataSaverState.WHITELISTED -> s.dataSaverWhitelisted
                                DataSaverState.DISABLED -> s.dataSaverDisabled
                                DataSaverState.UNAVAILABLE -> "--"
                            },
                            accent = if (snapshot.dataSaverState == DataSaverState.ENABLED) {
                                telemetryColors.fair
                            } else {
                                telemetryColors.good
                            },
                            modifier = Modifier.weight(1f)
                        )
                        StatusChip(
                            label = s.qsSessionDataLabel,
                            value = formatDataSize(snapshot.sessionMobileRxBytes + snapshot.sessionMobileTxBytes),
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. In-App Preferred Network Type Switcher (5G Only / 4G Only / Auto / 3G / 2G)
        item(key = "preferred_network_toggle") {
            PreferredNetworkToggleCard(
                selectedModeId = prefs.preferredNetworkMode,
                activeCellularTechLabel = snapshot.cellularTechLabel,
                modemLockStatus = state.modemLockStatus,
                onSelectMode = { target ->
                    onSelectPreferredNetworkMode(target)
                },
                onOpenRadioInfo = {
                    launch(NetworkControlActions.openRadioInfoMenu(context))
                }
            )
        }

        // 3. Customization & Reorder Control Bar
        item(key = "customization_toolbar") {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = if (isEditMode) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (isEditMode) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.qsCustomizableTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val activeCount = orderedAllItems.count { it.id !in prefs.hiddenQuickSettingIds }
                            val favCount = prefs.favoriteQuickSettingIds.size
                            Text(
                                text = "$activeCount ${s.qsActiveOfWord} ${orderedAllItems.size} • $favCount ${s.qsFavCountWord}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (isEditMode) {
                            Button(
                                onClick = {
                                    onSetQuickSettingsOrder(workingOrder)
                                    isEditMode = false
                                    onShowMessage(s.qsOrderSavedMsg)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_edit_quick_settings_button")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.save)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { isEditMode = true },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("toggle_edit_quick_settings_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(s.qsCustomizeMode)
                            }
                        }
                    }

                    AnimatedVisibility(visible = !isEditMode) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = !showFavoritesOnly,
                                onClick = { showFavoritesOnly = false },
                                label = { Text(s.qsAllEnabledChip) },
                                modifier = Modifier.testTag("qs_filter_all")
                            )
                            FilterChip(
                                selected = showFavoritesOnly,
                                onClick = { showFavoritesOnly = true },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("${s.qsFavorites} (${prefs.favoriteQuickSettingIds.size})") },
                                modifier = Modifier.testTag("qs_filter_favorites")
                            )
                        }
                    }

                    AnimatedVisibility(visible = isEditMode) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = s.qsEditHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (prefs.favoriteQuickSettingIds.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = ::promoteFavoritesToTop,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("promote_favorites_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(s.qsPromoteFavsBtn, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        onResetQuickSettingsCustomization()
                                        isEditMode = false
                                        showFavoritesOnly = false
                                        onShowMessage(s.qsDefaultRestoredMsg)
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("reset_quick_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(s.qsResetOrder, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Reorderable Edit List OR Responsive View Grid
        if (isEditMode) {
            itemsIndexed(
                items = orderedAllItems,
                key = { _, item -> item.id }
            ) { index, item ->
                val isFavorite = item.id in prefs.favoriteQuickSettingIds
                val isHidden = item.id in prefs.hiddenQuickSettingIds
                val isDragging = draggedItemId == item.id

                ReorderableQuickSettingRow(
                    item = item,
                    index = index,
                    totalCount = orderedAllItems.size,
                    isFavorite = isFavorite,
                    isHidden = isHidden,
                    isDragging = isDragging,
                    dragOffsetY = if (isDragging) dragOffsetY else 0f,
                    onToggleFavorite = { onToggleFavoriteQuickSetting(item.id) },
                    onToggleHidden = { onToggleHiddenQuickSetting(item.id) },
                    onMoveUp = { moveItemByOffset(item.id, -1) },
                    onMoveDown = { moveItemByOffset(item.id, 1) },
                    onMeasuredHeight = { h -> itemHeightsPx[item.id] = h },
                    onDragStart = {
                        draggedItemId = item.id
                        dragOffsetY = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragDelta = { dy ->
                        dragOffsetY += dy
                        val currentList = latestWorkingOrder.toMutableList()
                        val currentIdx = currentList.indexOf(item.id)
                        if (currentIdx >= 0) {
                            val rowH = (itemHeightsPx[item.id] ?: 160).toFloat().coerceAtLeast(80f)
                            if (dragOffsetY > rowH * 0.65f && currentIdx < currentList.lastIndex) {
                                val nextId = currentList[currentIdx + 1]
                                currentList[currentIdx + 1] = item.id
                                currentList[currentIdx] = nextId
                                workingOrder = currentList
                                dragOffsetY -= rowH
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            } else if (dragOffsetY < -rowH * 0.65f && currentIdx > 0) {
                                val prevId = currentList[currentIdx - 1]
                                currentList[currentIdx - 1] = item.id
                                currentList[currentIdx] = prevId
                                workingOrder = currentList
                                dragOffsetY += rowH
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        draggedItemId = null
                        dragOffsetY = 0f
                        onSetQuickSettingsOrder(latestWorkingOrder)
                    },
                    modifier = if (isDragging) {
                        Modifier.zIndex(2f)
                    } else {
                        Modifier.animateItem()
                    }
                )
            }
        } else if (visibleItems.isEmpty()) {
            item(key = "empty_shortcuts_state") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (showFavoritesOnly) {
                                s.qsNoFavorites
                            } else {
                                s.qsAllHiddenEmpty
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(onClick = { isEditMode = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.qsOpenCustomizeBtn)
                        }
                    }
                }
            }
        } else {
            item(key = "customizable_view_grid") {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val twoColumns = maxWidth >= 560.dp
                    if (twoColumns) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            visibleItems.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { item ->
                                        QuickIntentActionCard(
                                            item = item,
                                            isFavorite = item.id in prefs.favoriteQuickSettingIds,
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                isEditMode = true
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            visibleItems.forEach { item ->
                                QuickIntentActionCard(
                                    item = item,
                                    isFavorite = item.id in prefs.favoriteQuickSettingIds,
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isEditMode = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class QuickIntentItem(
    val id: String,
    val category: String,
    val title: String,
    val description: String,
    val intentLabel: String,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
private fun ReorderableQuickSettingRow(
    item: QuickIntentItem,
    index: Int,
    totalCount: Int,
    isFavorite: Boolean,
    isHidden: Boolean,
    isDragging: Boolean,
    dragOffsetY: Float,
    onToggleFavorite: () -> Unit,
    onToggleHidden: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMeasuredHeight: (Int) -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onMeasuredHeight(it.height) }
            .graphicsLayer {
                translationY = dragOffsetY
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .alpha(if (isHidden) 0.5f else 1f),
        shape = MaterialTheme.shapes.medium,
        color = if (isDragging) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (isDragging) 1.5.dp else 1.dp,
            color = if (isDragging) {
                MaterialTheme.colorScheme.primary
            } else if (isFavorite) {
                telemetryColors.fair.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        shadowElevation = if (isDragging) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("drag_handle_${item.id}")
                    .pointerInput(item.id) {
                        detectDragGestures(
                            onDragStart = { onDragStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.y)
                            },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DragHandle,
                    contentDescription = "${s.qsDragCdPrefix} ${item.title}",
                    tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = item.accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${index + 1}. ${item.category}" + if (isHidden) " • ${s.qsHiddenBadge}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Move Up / Down precision buttons
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("move_up_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "${s.qsMoveUpCdPrefix} ${item.title}"
                )
            }

            IconButton(
                onClick = onMoveDown,
                enabled = index < totalCount - 1,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("move_down_${item.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "${s.qsMoveDownCdPrefix} ${item.title}"
                )
            }

            // Favorite Star toggle
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("fav_toggle_${item.id}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isFavorite) s.qsRemoveFavCd else s.qsAddFavCd,
                    tint = if (isFavorite) telemetryColors.fair else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Visibility toggle
            IconButton(
                onClick = onToggleHidden,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("visibility_toggle_${item.id}")
            ) {
                Icon(
                    imageVector = if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (isHidden) s.qsShowShortcutCd else s.qsHideShortcutCd,
                    tint = if (isHidden) telemetryColors.poor else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun StatusChip(
    label: String,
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
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickIntentActionCard(
    item: QuickIntentItem,
    isFavorite: Boolean,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(item.testTag)
            .combinedClickable(
                onClick = item.onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isFavorite) telemetryColors.fair.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = item.accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = item.accent,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = s.qsFavShortcutCd,
                            tint = telemetryColors.fair,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${item.category} • ${item.intentLabel}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = item.accent.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "${s.qsOpenAction} ${item.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

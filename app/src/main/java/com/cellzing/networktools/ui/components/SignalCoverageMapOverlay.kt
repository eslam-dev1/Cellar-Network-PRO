package com.cellzing.networktools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.SignalCellular4Bar
import androidx.compose.material.icons.rounded.SignalCellularOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.GeoCoordinate
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.OsmTileLoader
import com.cellzing.networktools.data.network.SlippyMapMath
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun SignalCoverageMapSection(
    snapshot: NetworkTelemetrySnapshot,
    currentLocation: GeoCoordinate?,
    spots: List<SignalSpotEntity>,
    isRouteTrackingEnabled: Boolean,
    onToggleRouteTracking: (Boolean) -> Unit,
    onCaptureRoutePointNow: (Double, Double) -> Unit,
    onClearRouteSamples: () -> Unit,
    onSaveSpot: (zoneCategory: String, latitude: Double, longitude: Double, note: String) -> Unit,
    onDeleteSpot: (Long) -> Unit,
    onSeedVicinitySurvey: (() -> Unit)? = null,
    onRequestFineLocation: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val tileLoader = remember(context) { OsmTileLoader(context.applicationContext) }

    // Default initial center: live location, latest saved spot, or 24.7136, 46.6753
    val initialLat = currentLocation?.latitude ?: spots.firstOrNull()?.latitude ?: 24.7136
    val initialLon = currentLocation?.longitude ?: spots.firstOrNull()?.longitude ?: 46.6753

    var centerLat by remember { mutableStateOf(initialLat) }
    var centerLon by remember { mutableStateOf(initialLon) }
    var hasAutoCentered by remember { mutableStateOf(currentLocation != null || spots.isNotEmpty()) }
    var zoomLevel by remember { mutableIntStateOf(15) }
    var customPinnedCoord by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var selectedSpot by remember { mutableStateOf<SignalSpotEntity?>(null) }
    var selectedCluster by remember { mutableStateOf<AggregatedHeatCluster?>(null) }
    var isFullScreenOpen by remember { mutableStateOf(false) }
    var pendingSaveZone by remember { mutableStateOf<String?>(null) }
    var spotFilter by remember { mutableStateOf("ALL") } // ALL, DEAD_ZONE, GOOD_COVERAGE, ROUTE_SAMPLE
    var layerMode by remember { mutableStateOf(MapLayerMode.HEATMAP_AND_ROUTE) }
    var vicinityRange by remember { mutableStateOf(VicinityRange.ALL) }

    LaunchedEffect(currentLocation) {
        if (currentLocation != null && !hasAutoCentered) {
            centerLat = currentLocation.latitude
            centerLon = currentLocation.longitude
            hasAutoCentered = true
        }
    }

    val activeCoordinate: Pair<Double, Double>? = customPinnedCoord
        ?: currentLocation?.let { it.latitude to it.longitude }

    fun handleSaveZoneClick(zone: String) {
        if (activeCoordinate == null) {
            onShowMessage(s.mapSelectPointHintMsg)
        } else {
            pendingSaveZone = zone
        }
    }

    val vicinitySpots = remember(spots, currentLocation, vicinityRange) {
        CoverageHeatmapEngine.filterByVicinity(
            spots = spots,
            userLat = currentLocation?.latitude,
            userLon = currentLocation?.longitude,
            range = vicinityRange
        )
    }

    val vicinityStats = remember(vicinitySpots) {
        CoverageHeatmapEngine.calculateVicinityStats(vicinitySpots)
    }

    val analytics = remember(vicinitySpots) {
        CoverageHeatmapEngine.buildCoverageAnalytics(vicinitySpots)
    }

    val manualSpots = remember(vicinitySpots) {
        vicinitySpots.filter { it.zoneCategory == ZONE_DEAD || it.zoneCategory == ZONE_GOOD }
    }

    val filteredManualSpots = remember(manualSpots, spotFilter) {
        when (spotFilter) {
            ZONE_DEAD -> manualSpots.filter { it.zoneCategory == ZONE_DEAD }
            ZONE_GOOD -> manualSpots.filter { it.zoneCategory == ZONE_GOOD }
            ZONE_ROUTE -> emptyList()
            else -> manualSpots
        }
    }

    val heatmapSourceSpots = remember(vicinitySpots, spotFilter) {
        when (spotFilter) {
            ZONE_DEAD -> vicinitySpots.filter { it.zoneCategory == ZONE_DEAD }
            ZONE_GOOD -> vicinitySpots.filter { it.zoneCategory == ZONE_GOOD }
            ZONE_ROUTE -> vicinitySpots.filter { it.zoneCategory == ZONE_ROUTE }
            else -> vicinitySpots
        }
    }

    val listedSpots = remember(vicinitySpots, spotFilter) {
        when (spotFilter) {
            ZONE_DEAD -> vicinitySpots.filter { it.zoneCategory == ZONE_DEAD }
            ZONE_GOOD -> vicinitySpots.filter { it.zoneCategory == ZONE_GOOD }
            ZONE_ROUTE -> vicinitySpots.filter { it.zoneCategory == ZONE_ROUTE }
            else -> vicinitySpots.filter { it.zoneCategory != ZONE_ROUTE }.ifEmpty { vicinitySpots }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("signal_coverage_map_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Map,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = s.mapTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (currentLocation != null) {
                                String.format(
                                    Locale.US,
                                    "${s.mapCurrentLocPrefix} %.4f, %.4f",
                                    currentLocation.latitude,
                                    currentLocation.longitude
                                )
                            } else {
                                s.mapDefaultSubtitle
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { isFullScreenOpen = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("expand_map_overlay_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = s.mapExpandCd,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Layer Mode Switcher + Route Tracking Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MapLayerMode.entries.forEach { mode ->
                    FilterChip(
                        selected = layerMode == mode,
                        onClick = { layerMode = mode },
                        leadingIcon = if (layerMode == mode) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Layers,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = { Text(mode.localizedLabel(s)) },
                        modifier = Modifier.testTag("map_layer_chip_${mode.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Coverage Heatmap Legend & Vicinity Range Filter
            CoverageHeatmapLegendAndVicinityBar(
                vicinityRange = vicinityRange,
                onSelectRange = { vicinityRange = it },
                vicinityStats = vicinityStats,
                onSeedVicinitySurvey = onSeedVicinitySurvey?.let { seedAction ->
                    {
                        seedAction()
                        onShowMessage(s.mapSeedSuccessMsg)
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Route Recording Status & Controls Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Route,
                                contentDescription = null,
                                tint = if (isRouteTrackingEnabled) telemetryColors.excellent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = s.mapRouteAutoTitle,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isRouteTrackingEnabled) {
                                        "${s.mapRouteActiveDescPrefix} (${analytics.routeSamples} ${s.mapRoutePointsWord})"
                                    } else {
                                        s.mapRoutePausedDesc
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isRouteTrackingEnabled,
                            onCheckedChange = onToggleRouteTracking,
                            modifier = Modifier.testTag("route_tracking_switch")
                        )
                    }

                    if (analytics.totalSamples > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CoverageAnalyticsBar(analytics = analytics)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Interactive Lightweight Map Overlay Canvas with Coverage Intensity Heatmap
            SlippySignalMapCanvas(
                tileLoader = tileLoader,
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoomLevel,
                currentLocation = currentLocation,
                customPinnedCoord = customPinnedCoord,
                allSpots = heatmapSourceSpots,
                manualSpots = filteredManualSpots,
                layerMode = layerMode,
                selectedSpotId = selectedSpot?.id,
                onPan = { newLat, newLon ->
                    centerLat = newLat
                    centerLon = newLon
                },
                onZoomChange = { zoomLevel = it.coerceIn(11, 17) },
                onRecenter = {
                    if (!snapshot.hasFineLocationPermission && onRequestFineLocation != null) {
                        onRequestFineLocation()
                    }
                    val target = currentLocation?.let { it.latitude to it.longitude } ?: customPinnedCoord
                    if (target != null) {
                        centerLat = target.first
                        centerLon = target.second
                    } else if (snapshot.hasFineLocationPermission || onRequestFineLocation == null) {
                        onShowMessage(s.mapNoGpsMsg)
                    }
                },
                onTapMap = { lat, lon, tappedSpot, tappedCluster ->
                    when {
                        tappedSpot != null -> {
                            selectedSpot = tappedSpot
                            selectedCluster = null
                            customPinnedCoord = null
                        }
                        tappedCluster != null -> {
                            selectedCluster = tappedCluster
                            selectedSpot = null
                            customPinnedCoord = null
                        }
                        else -> {
                            selectedSpot = null
                            selectedCluster = null
                            customPinnedCoord = lat to lon
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(265.dp)
            )

            // Selected / Custom Pin Coordinates Banner
            customPinnedCoord?.let { (pLat, pLon) ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = String.format(Locale.US, "${s.mapSelectedPointPrefix} %.5f, %.5f", pLat, pLon),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row {
                            TextButton(
                                onClick = {
                                    onCaptureRoutePointNow(pLat, pLon)
                                    customPinnedCoord = null
                                    onShowMessage(s.mapAddedToRouteMsg)
                                },
                                modifier = Modifier.testTag("add_route_sample_here_button")
                            ) {
                                Text(s.mapAddToRouteBtn, style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(onClick = { customPinnedCoord = null }) {
                                Text(s.clear, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            selectedCluster?.let { cluster ->
                Spacer(modifier = Modifier.height(8.dp))
                val isDarkNoc = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val clusterColor = CoverageHeatmapEngine.intensityToHeatColor(cluster.avgIntensity, isDarkNoc = isDarkNoc)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = clusterColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, clusterColor.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${CoverageHeatmapEngine.formatDbmBandLabel(cluster.avgDbm, s)} • ${cluster.avgDbm?.let { "$it dBm" } ?: "--"} (${cluster.sampleCount} ${s.mapSamplesWord})",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = clusterColor
                            )
                            val rangeText = if (cluster.minDbm != null && cluster.maxDbm != null) {
                                "${s.mapRangePrefix} ${cluster.minDbm}..${cluster.maxDbm} dBm • ${cluster.dominantTech}"
                            } else {
                                cluster.dominantTech
                            }
                            Text(
                                text = rangeText,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { selectedCluster = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = s.close)
                        }
                    }
                }
            }

            selectedSpot?.let { spot ->
                Spacer(modifier = Modifier.height(8.dp))
                val isDead = spot.zoneCategory == ZONE_DEAD
                val accent = if (isDead) telemetryColors.poor else telemetryColors.excellent
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (isDead) s.mapDeadZoneLabel else s.mapGoodCoverageLabel} • ${spot.signalDbm?.let { "$it dBm" } ?: spot.signalQualityLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent
                            )
                            Text(
                                text = "${spot.networkType} • ${spot.carrierName}${if (spot.note.isNotBlank()) " • ${spot.note}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { selectedSpot = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = s.close)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Save Dead Zone / Good Coverage Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { handleSaveZoneClick(ZONE_GOOD) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = telemetryColors.excellent,
                        contentColor = Color(0xFF002116)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_good_coverage_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.SignalCellular4Bar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.mapSaveGoodBtn, maxLines = 1)
                }

                OutlinedButton(
                    onClick = { handleSaveZoneClick(ZONE_DEAD) },
                    border = BorderStroke(1.dp, telemetryColors.poor),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = telemetryColors.poor),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_dead_zone_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Rounded.SignalCellularOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(s.mapSaveDeadBtn, maxLines = 1)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Saved Coverage Spots Filter & List
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = spotFilter == "ALL",
                    onClick = { spotFilter = "ALL" },
                    label = { Text("${s.mapFilterAllPrefix} (${spots.size})") },
                    modifier = Modifier.testTag("filter_spots_all")
                )
                FilterChip(
                    selected = spotFilter == ZONE_GOOD,
                    onClick = { spotFilter = ZONE_GOOD },
                    label = { Text("${s.mapFilterGoodPrefix} (${spots.count { it.zoneCategory == ZONE_GOOD }})") },
                    modifier = Modifier.testTag("filter_spots_good")
                )
                FilterChip(
                    selected = spotFilter == ZONE_DEAD,
                    onClick = { spotFilter = ZONE_DEAD },
                    label = { Text("${s.mapFilterDeadPrefix} (${spots.count { it.zoneCategory == ZONE_DEAD }})") },
                    modifier = Modifier.testTag("filter_spots_dead")
                )
                FilterChip(
                    selected = spotFilter == ZONE_ROUTE,
                    onClick = { spotFilter = ZONE_ROUTE },
                    label = { Text("${s.mapFilterRoutePrefix} (${analytics.routeSamples})") },
                    modifier = Modifier.testTag("filter_spots_route")
                )
            }

            if (analytics.routeSamples > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${s.mapDistancePrefix} ${CoverageHeatmapEngine.formatDistance(analytics.traveledDistanceMeters, s)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = {
                            onClearRouteSamples()
                            onShowMessage(s.mapClearedRouteMsg)
                        },
                        modifier = Modifier.testTag("clear_route_samples_button")
                    ) {
                        Text(s.mapClearRouteBtn, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (listedSpots.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listedSpots.take(5).forEach { spot ->
                        SavedSignalSpotRow(
                            spot = spot,
                            onFocusSpot = {
                                centerLat = spot.latitude
                                centerLon = spot.longitude
                                if (spot.zoneCategory == ZONE_ROUTE) {
                                    selectedSpot = null
                                } else {
                                    selectedSpot = spot
                                }
                            },
                            onDelete = { onDeleteSpot(spot.id) }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = s.mapEmptyCategoryMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Save Spot Note Confirmation Dialog
    pendingSaveZone?.let { zone ->
        val coord = activeCoordinate
        if (coord != null) {
            SaveSignalSpotDialog(
                zoneCategory = zone,
                signalDbm = snapshot.signalDbm,
                latitude = coord.first,
                longitude = coord.second,
                onDismiss = { pendingSaveZone = null },
                onConfirm = { note ->
                    onSaveSpot(zone, coord.first, coord.second, note)
                    pendingSaveZone = null
                    customPinnedCoord = null
                }
            )
        }
    }

    // Full-Screen Interactive Heatmap Dialog
    if (isFullScreenOpen) {
        Dialog(
            onDismissRequest = { isFullScreenOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.mapFullscreenTitle,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${s.mapCurrentSignalPrefix} ${snapshot.signalDbm?.let { "$it dBm" } ?: "--"} • ${analytics.totalSamples} ${s.mapSamplesWord}",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { isFullScreenOpen = false },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = s.close)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MapLayerMode.entries.forEach { mode ->
                            FilterChip(
                                selected = layerMode == mode,
                                onClick = { layerMode = mode },
                                label = { Text(mode.localizedLabel(s)) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    CoverageHeatmapLegendAndVicinityBar(
                        vicinityRange = vicinityRange,
                        onSelectRange = { vicinityRange = it },
                        vicinityStats = vicinityStats,
                        onSeedVicinitySurvey = onSeedVicinitySurvey?.let { seedAction ->
                            {
                                seedAction()
                                onShowMessage(s.mapSeedSuccessMsg)
                            }
                        }
                    )

                    if (analytics.totalSamples > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        CoverageAnalyticsBar(analytics = analytics)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    SlippySignalMapCanvas(
                        tileLoader = tileLoader,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        zoom = zoomLevel,
                        currentLocation = currentLocation,
                        customPinnedCoord = customPinnedCoord,
                        allSpots = heatmapSourceSpots,
                        manualSpots = filteredManualSpots,
                        layerMode = layerMode,
                        selectedSpotId = selectedSpot?.id,
                        onPan = { newLat, newLon ->
                            centerLat = newLat
                            centerLon = newLon
                        },
                        onZoomChange = { zoomLevel = it.coerceIn(11, 17) },
                        onRecenter = {
                            val target = currentLocation?.let { it.latitude to it.longitude } ?: customPinnedCoord
                            if (target != null) {
                                centerLat = target.first
                                centerLon = target.second
                            }
                        },
                        onTapMap = { lat, lon, tappedSpot, tappedCluster ->
                            when {
                                tappedSpot != null -> {
                                    selectedSpot = tappedSpot
                                    selectedCluster = null
                                    customPinnedCoord = null
                                }
                                tappedCluster != null -> {
                                    selectedCluster = tappedCluster
                                    selectedSpot = null
                                    customPinnedCoord = null
                                }
                                else -> {
                                    selectedSpot = null
                                    selectedCluster = null
                                    customPinnedCoord = lat to lon
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { handleSaveZoneClick(ZONE_GOOD) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = telemetryColors.excellent,
                                contentColor = Color(0xFF002116)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.SignalCellular4Bar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.mapSaveGoodBtn)
                        }
                        OutlinedButton(
                            onClick = { handleSaveZoneClick(ZONE_DEAD) },
                            border = BorderStroke(1.dp, telemetryColors.poor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = telemetryColors.poor),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.SignalCellularOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(s.mapSaveDeadBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CoverageHeatmapLegendAndVicinityBar(
    vicinityRange: VicinityRange,
    onSelectRange: (VicinityRange) -> Unit,
    vicinityStats: VicinitySignalStats,
    onSeedVicinitySurvey: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = s.mapVicinityTitle,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                VicinityRange.entries.forEach { r ->
                    FilterChip(
                        selected = vicinityRange == r,
                        onClick = { onSelectRange(r) },
                        label = { Text(r.localizedLabel(s), fontSize = 11.sp) },
                        modifier = Modifier.height(32.dp).testTag("vicinity_chip_${r.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val isDarkNoc = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val spectrumColors = CoverageHeatmapEngine.heatSpectrumColors(isDarkNoc = isDarkNoc)

            // Color-coded intensity gradient bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(spectrumColors))
            ) {}

            Spacer(modifier = Modifier.height(6.dp))

            // Legend labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(s.mapLegendWeak, fontSize = 10.sp, color = spectrumColors[0], fontWeight = FontWeight.Medium)
                Text(s.mapLegendFair, fontSize = 10.sp, color = spectrumColors[1], fontWeight = FontWeight.Medium)
                Text(s.mapLegendGood, fontSize = 10.sp, color = spectrumColors[2], fontWeight = FontWeight.Medium)
                Text(s.mapLegendStrong, fontSize = 10.sp, color = spectrumColors[3], fontWeight = FontWeight.Bold)
            }

            if (vicinityStats.totalCount > 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${s.mapVicinitySummaryLabel} ${vicinityStats.strongPercent}% / ${vicinityStats.goodPercent + vicinityStats.fairPercent}% / ${vicinityStats.weakPercent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${s.mapAvgSignalPill}: ${vicinityStats.averageDbm?.let { "$it dBm" } ?: "--"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if ((vicinityStats.averageDbm ?: -100) >= -90) spectrumColors[3] else spectrumColors[1]
                    )
                }
            } else if (onSeedVicinitySurvey != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = s.mapNoPointsInRangeMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onSeedVicinitySurvey,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("seed_vicinity_survey_btn")
                    ) {
                        Text(s.mapSeedSurveyBtn, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CoverageAnalyticsBar(analytics: CoverageAnalytics) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AnalyticsStatPill(
            label = s.mapAvgSignalPill,
            value = analytics.averageDbm?.let { "$it dBm" } ?: "--",
            accent = telemetryColors.good,
            modifier = Modifier.weight(1f)
        )
        AnalyticsStatPill(
            label = s.mapStrongCovPill,
            value = "${analytics.strongPercent}%",
            accent = telemetryColors.excellent,
            modifier = Modifier.weight(1f)
        )
        AnalyticsStatPill(
            label = s.mapCollectedPill,
            value = "${analytics.totalSamples}",
            accent = if (analytics.weakPercent >= 35) telemetryColors.poor else telemetryColors.fair,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AnalyticsStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SlippySignalMapCanvas(
    tileLoader: OsmTileLoader,
    centerLat: Double,
    centerLon: Double,
    zoom: Int,
    currentLocation: GeoCoordinate?,
    customPinnedCoord: Pair<Double, Double>?,
    allSpots: List<SignalSpotEntity>,
    manualSpots: List<SignalSpotEntity>,
    layerMode: MapLayerMode,
    selectedSpotId: Long?,
    onPan: (Double, Double) -> Unit,
    onZoomChange: (Int) -> Unit,
    onRecenter: () -> Unit,
    onTapMap: (Double, Double, SignalSpotEntity?, AggregatedHeatCluster?) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val isDarkNoc = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val spectrumColors = remember(isDarkNoc) { CoverageHeatmapEngine.heatSpectrumColors(isDarkNoc) }
    val gridColor = if (isDarkNoc) {
        Color(0xFF162A42).copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val bgColor = if (isDarkNoc) {
        Color(0xFF060E1A)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val nodeHaloColor = if (isDarkNoc) Color(0xFF060E1A) else Color.White
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTrigger by remember { mutableIntStateOf(0) }

    // Calibrated NOC Dark obsidian-slate tile tint (suppresses road/label glare in low light so thermal plumes stand out)
    val nocDarkTileMatrix = remember {
        ColorMatrix(
            floatArrayOf(
                -0.54f, 0f, 0f, 0f, 145f,
                0f, -0.52f, 0f, 0f, 152f,
                0f, 0f, -0.45f, 0f, 164f,
                0f, 0f, 0f, 0.90f, 0f
            )
        )
    }
    val lightTileMatrix = remember {
        ColorMatrix(
            floatArrayOf(
                0.94f, 0f, 0f, 0f, 0f,
                0f, 0.94f, 0f, 0f, 0f,
                0f, 0f, 0.96f, 0f, 0f,
                0f, 0f, 0f, 0.96f, 0f
            )
        )
    }
    val activeTileMatrix = if (isDarkNoc) nocDarkTileMatrix else lightTileMatrix

    val (centerWorldX, centerWorldY) = SlippyMapMath.latLonToWorldPixel(centerLat, centerLon, zoom)
    val tileSize = SlippyMapMath.TILE_SIZE.toInt()
    val cellSizePx = with(density) { 26.dp.toPx() }

    val viewportHeatmap = remember(
        allSpots,
        centerWorldX,
        centerWorldY,
        canvasSize,
        zoom,
        cellSizePx,
        isDarkNoc
    ) {
        CoverageHeatmapEngine.buildViewportHeatmap(
            spots = allSpots,
            centerWorldX = centerWorldX,
            centerWorldY = centerWorldY,
            canvasWidth = canvasSize.width.toFloat(),
            canvasHeight = canvasSize.height.toFloat(),
            zoom = zoom,
            cellSizePx = cellSizePx,
            isDarkNoc = isDarkNoc
        )
    }

    // Trigger asynchronous tile loading for visible grid
    LaunchedEffect(centerWorldX, centerWorldY, zoom, canvasSize) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        val minTileX = floor((centerWorldX - canvasSize.width / 2.0) / tileSize).toInt() - 1
        val maxTileX = floor((centerWorldX + canvasSize.width / 2.0) / tileSize).toInt() + 1
        val minTileY = floor((centerWorldY - canvasSize.height / 2.0) / tileSize).toInt() - 1
        val maxTileY = floor((centerWorldY + canvasSize.height / 2.0) / tileSize).toInt() + 1
        for (tx in minTileX..maxTileX) {
            for (ty in minTileY..maxTileY) {
                if (tileLoader.getCached(zoom, tx, ty) == null) {
                    launch {
                        val loaded = tileLoader.loadTile(zoom, tx, ty)
                        if (loaded != null) {
                            tileTrigger++
                        }
                    }
                }
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .clip(MaterialTheme.shapes.medium)
                .background(bgColor)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                .clipToBounds()
                .onSizeChanged { canvasSize = it }
                .semantics { contentDescription = s.mapTitle }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("signal_map_canvas")
                    .pointerInput(centerLat, centerLon, zoom) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val (wx, wy) = SlippyMapMath.latLonToWorldPixel(centerLat, centerLon, zoom)
                            val (newLat, newLon) = SlippyMapMath.worldPixelToLatLon(
                                wx - dragAmount.x,
                                wy - dragAmount.y,
                                zoom
                            )
                            onPan(newLat, newLon)
                        }
                    }
                    .pointerInput(centerLat, centerLon, zoom, manualSpots, viewportHeatmap, layerMode) {
                        detectTapGestures { offset ->
                            val (wx, wy) = SlippyMapMath.latLonToWorldPixel(centerLat, centerLon, zoom)
                            val tapWorldX = wx - size.width / 2.0 + offset.x
                            val tapWorldY = wy - size.height / 2.0 + offset.y
                            val (tapLat, tapLon) = SlippyMapMath.worldPixelToLatLon(tapWorldX, tapWorldY, zoom)

                            val nearestSpot = manualSpots.firstOrNull { spot ->
                                val (sx, sy) = SlippyMapMath.latLonToWorldPixel(spot.latitude, spot.longitude, zoom)
                                val screenX = (sx - wx + size.width / 2.0).toFloat()
                                val screenY = (sy - wy + size.height / 2.0).toFloat()
                                hypot(screenX - offset.x, screenY - offset.y) <= 28.dp.toPx()
                            }

                            val nearestCluster = if (nearestSpot == null && layerMode != MapLayerMode.PINS_ONLY) {
                                viewportHeatmap.clusters.minByOrNull { cluster ->
                                    hypot(cluster.screenCenter.x - offset.x, cluster.screenCenter.y - offset.y)
                                }?.takeIf { cluster ->
                                    hypot(cluster.screenCenter.x - offset.x, cluster.screenCenter.y - offset.y) <= 30.dp.toPx()
                                }
                            } else null

                            onTapMap(tapLat, tapLon, nearestSpot, nearestCluster)
                        }
                    }
            ) {
                // Read tileTrigger so Compose redraws when tiles arrive
                val ignoredTrigger = tileTrigger
                if (ignoredTrigger < 0) return@Canvas

                val halfW = size.width / 2.0
                val halfH = size.height / 2.0
                val minTileX = floor((centerWorldX - halfW) / tileSize).toInt()
                val maxTileX = floor((centerWorldX + halfW) / tileSize).toInt()
                val minTileY = floor((centerWorldY - halfH) / tileSize).toInt()
                val maxTileY = floor((centerWorldY + halfH) / tileSize).toInt()

                // 1. Subtle coordinate grid fallback underneath tiles
                val gridStep = 48.dp.toPx()
                var gx = 0f
                while (gx < size.width) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += gridStep
                }
                var gy = 0f
                while (gy < size.height) {
                    drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += gridStep
                }

                // 2. Render cached OSM tiles adapted to current theme (NOC Dark vs Light)
                for (tx in minTileX..maxTileX) {
                    for (ty in minTileY..maxTileY) {
                        val tile = tileLoader.getCached(zoom, tx, ty) ?: continue
                        val screenX = (tx * tileSize - centerWorldX + halfW).roundToInt()
                        val screenY = (ty * tileSize - centerWorldY + halfH).roundToInt()
                        drawImage(
                            image = tile,
                            dstOffset = IntOffset(screenX, screenY),
                            dstSize = IntSize(tileSize + 1, tileSize + 1),
                            colorFilter = ColorFilter.colorMatrix(activeTileMatrix)
                        )
                    }
                }

                // Subtle low-light NOC contrast scrim over tiles so thermal plumes remain crystal clear
                if (isDarkNoc) {
                    drawRect(
                        color = Color(0xFF040A14).copy(alpha = 0.28f),
                        size = size
                    )
                }

                // 3. Visual Coverage Intensity Heatmap Layer (Aggregated Spatial Clusters)
                if (layerMode != MapLayerMode.PINS_ONLY) {
                    val basePlumeRadius = 46.dp.toPx()
                    viewportHeatmap.clusters.forEach { cluster ->
                        val heatColor = CoverageHeatmapEngine.intensityToHeatColor(
                            intensity = cluster.avgIntensity,
                            isDarkNoc = isDarkNoc
                        )
                        val densityBoost = 1f + minOf(cluster.sampleCount - 1, 6) * 0.14f
                        val outerRadius = basePlumeRadius * densityBoost
                        val coreAlpha = if (isDarkNoc) {
                            (0.54f + minOf(cluster.sampleCount - 1, 5) * 0.05f).coerceAtMost(0.80f)
                        } else {
                            (0.42f + minOf(cluster.sampleCount - 1, 5) * 0.045f).coerceAtMost(0.66f)
                        }

                        // 3a. Wide ambient plume (smooth coverage diffusion in vicinity)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to heatColor.copy(alpha = coreAlpha * 0.65f),
                                    0.48f to heatColor.copy(alpha = coreAlpha * 0.30f),
                                    1.0f to heatColor.copy(alpha = 0f)
                                ),
                                center = cluster.screenCenter,
                                radius = outerRadius * 1.38f
                            ),
                            radius = outerRadius * 1.38f,
                            center = cluster.screenCenter
                        )

                        // 3b. Concentrated core intensity disc
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to heatColor.copy(alpha = coreAlpha),
                                    0.65f to heatColor.copy(alpha = coreAlpha * 0.48f),
                                    1.0f to heatColor.copy(alpha = 0f)
                                ),
                                center = cluster.screenCenter,
                                radius = outerRadius * 0.72f
                            ),
                            radius = outerRadius * 0.72f,
                            center = cluster.screenCenter
                        )

                        // 3c. High-contrast contour ring & non-glare focal point
                        drawCircle(
                            color = heatColor.copy(alpha = if (isDarkNoc) 0.55f else 0.40f),
                            radius = outerRadius * 0.44f,
                            center = cluster.screenCenter,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                        drawCircle(
                            color = nodeHaloColor.copy(alpha = 0.92f),
                            radius = 4.2.dp.toPx(),
                            center = cluster.screenCenter
                        )
                        drawCircle(
                            color = heatColor,
                            radius = 2.6.dp.toPx(),
                            center = cluster.screenCenter
                        )
                    }
                }

                // 4. Traveled Route Gradient Corridors (Chronological Signal Ribbons)
                if (layerMode == MapLayerMode.HEATMAP_AND_ROUTE) {
                    val glowWidth = 14.dp.toPx()
                    val coreWidth = 4.5.dp.toPx()
                    viewportHeatmap.routeSegments.forEach { seg ->
                        val glowAlpha = if (isDarkNoc) 0.34f else 0.22f
                        val glowBrush = Brush.linearGradient(
                            colors = listOf(seg.startColor.copy(alpha = glowAlpha), seg.endColor.copy(alpha = glowAlpha)),
                            start = seg.start,
                            end = seg.end
                        )
                        drawLine(
                            brush = glowBrush,
                            start = seg.start,
                            end = seg.end,
                            strokeWidth = glowWidth,
                            cap = StrokeCap.Round
                        )

                        val coreBrush = Brush.linearGradient(
                            colors = listOf(seg.startColor.copy(alpha = 0.96f), seg.endColor.copy(alpha = 0.96f)),
                            start = seg.start,
                            end = seg.end
                        )
                        drawLine(
                            brush = coreBrush,
                            start = seg.start,
                            end = seg.end,
                            strokeWidth = coreWidth,
                            cap = StrokeCap.Round
                        )
                    }

                    // Route breadcrumb dots (dark NOC contrast halo in dark mode avoids harsh white glare)
                    val nodeOuter = 4.5.dp.toPx()
                    val nodeInner = 2.8.dp.toPx()
                    viewportHeatmap.routeNodes.forEach { node ->
                        drawCircle(
                            color = nodeHaloColor.copy(alpha = 0.92f),
                            radius = nodeOuter,
                            center = node.center
                        )
                        drawCircle(
                            color = node.color,
                            radius = nodeInner,
                            center = node.center
                        )
                    }
                }

                // 5. Render Manual Saved Signal Bookmarks (Pins on top of heatmap)
                manualSpots.forEach { spot ->
                    val (sx, sy) = SlippyMapMath.latLonToWorldPixel(spot.latitude, spot.longitude, zoom)
                    val screenX = (sx - centerWorldX + halfW).toFloat()
                    val screenY = (sy - centerWorldY + halfH).toFloat()
                    if (screenX in -60f..(size.width + 60f) && screenY in -60f..(size.height + 60f)) {
                        val isDead = spot.zoneCategory == ZONE_DEAD
                        val color = if (isDead) spectrumColors[0] else spectrumColors[3]
                        val isSelected = spot.id == selectedSpotId

                        if (layerMode == MapLayerMode.PINS_ONLY) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(color.copy(alpha = 0.45f), color.copy(alpha = 0.0f)),
                                    center = Offset(screenX, screenY),
                                    radius = if (isSelected) 36.dp.toPx() else 26.dp.toPx()
                                ),
                                radius = if (isSelected) 36.dp.toPx() else 26.dp.toPx(),
                                center = Offset(screenX, screenY)
                            )
                        }
                        drawCircle(
                            color = nodeHaloColor,
                            radius = if (isSelected) 10.5.dp.toPx() else 8.5.dp.toPx(),
                            center = Offset(screenX, screenY)
                        )
                        drawCircle(
                            color = color,
                            radius = if (isSelected) 7.5.dp.toPx() else 5.5.dp.toPx(),
                            center = Offset(screenX, screenY)
                        )
                    }
                }

                // 6. Render Live Device Location Marker
                currentLocation?.let { loc ->
                    val (lx, ly) = SlippyMapMath.latLonToWorldPixel(loc.latitude, loc.longitude, zoom)
                    val sx = (lx - centerWorldX + halfW).toFloat()
                    val sy = (ly - centerWorldY + halfH).toFloat()
                    if (sx in -40f..(size.width + 40f) && sy in -40f..(size.height + 40f)) {
                        drawCircle(
                            color = telemetryColors.good.copy(alpha = 0.28f),
                            radius = 20.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                        drawCircle(
                            color = nodeHaloColor,
                            radius = 8.5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                        drawCircle(
                            color = telemetryColors.good,
                            radius = 5.5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }

                // 7. Render User-Tapped Custom Pin
                customPinnedCoord?.let { (pLat, pLon) ->
                    val (px, py) = SlippyMapMath.latLonToWorldPixel(pLat, pLon, zoom)
                    val sx = (px - centerWorldX + halfW).toFloat()
                    val sy = (py - centerWorldY + halfH).toFloat()
                    drawCircle(
                        color = telemetryColors.fair,
                        radius = 12.dp.toPx(),
                        center = Offset(sx, sy),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawCircle(
                        color = telemetryColors.fair,
                        radius = 5.dp.toPx(),
                        center = Offset(sx, sy)
                    )
                }
            }

            // Zoom & Recenter Overlay Controls
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapControlOverlayButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = s.mapZoomInCd,
                    onClick = { onZoomChange(zoom + 1) }
                )
                MapControlOverlayButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = s.mapZoomOutCd,
                    onClick = { onZoomChange(zoom - 1) }
                )
                MapControlOverlayButton(
                    icon = Icons.Rounded.MyLocation,
                    contentDescription = s.mapMyLocCd,
                    onClick = onRecenter
                )
            }

            // Continuous Coverage Intensity Gradient Legend Pill Overlay
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "-120",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = spectrumColors[0]
                        )
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Brush.horizontalGradient(spectrumColors))
                        )
                        Text(
                            text = "-65 dBm",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = spectrumColors[3]
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LegendDot(s.qualityExcellent, spectrumColors[3])
                        LegendDot(s.mapLegendDead, spectrumColors[0])
                        LegendDot(s.mapLegendMyLoc, telemetryColors.good)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapControlOverlayButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .size(44.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SavedSignalSpotRow(
    spot: SignalSpotEntity,
    onFocusSpot: () -> Unit,
    onDelete: () -> Unit
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val isDarkNoc = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isDead = spot.zoneCategory == ZONE_DEAD
    val isRoute = spot.zoneCategory == ZONE_ROUTE
    val accent = when {
        isRoute -> CoverageHeatmapEngine.intensityToHeatColor(
            intensity = CoverageHeatmapEngine.normalizeSignalIntensity(spot),
            isDarkNoc = isDarkNoc
        )
        isDead -> telemetryColors.poor
        else -> telemetryColors.excellent
    }
    val titlePrefix = when {
        isRoute -> s.mapRoutePointPrefix
        isDead -> s.mapDeadZoneLabel
        else -> s.mapGoodCoverageLabel
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onFocusSpot)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$titlePrefix • ${spot.signalDbm?.let { "$it dBm" } ?: spot.signalQualityLabel}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "%.4f, %.4f • %s%s",
                        spot.latitude,
                        spot.longitude,
                        spot.networkType,
                        if (spot.note.isNotBlank()) " • ${spot.note}" else ""
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = s.mapDeleteSpotCd,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SaveSignalSpotDialog(
    zoneCategory: String,
    signalDbm: Int?,
    latitude: Double,
    longitude: Double,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val s = appStrings()
    var note by remember { mutableStateOf("") }
    val isDead = zoneCategory == ZONE_DEAD

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isDead) s.mapSaveDeadDialogTitle else s.mapSaveGoodDialogTitle)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = String.format(
                        Locale.US,
                        "${s.mapCoordsLabel} %.5f, %.5f\n${s.mapCurrentSigLabel} %s",
                        latitude,
                        longitude,
                        signalDbm?.let { "$it dBm" } ?: s.unspecified
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(s.mapNoteHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(note.trim()) }) {
                Text(s.mapSaveSpotBtn)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )
}

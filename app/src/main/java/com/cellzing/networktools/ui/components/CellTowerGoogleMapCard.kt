package com.cellzing.networktools.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cellzing.networktools.BuildConfig
import com.cellzing.networktools.R
import com.cellzing.networktools.data.local.SignalSpotEntity
import com.cellzing.networktools.data.network.GeoCoordinate
import com.cellzing.networktools.data.network.NetworkTelemetrySnapshot
import com.cellzing.networktools.data.network.OsmTileLoader
import com.cellzing.networktools.data.network.SlippyMapMath
import com.cellzing.networktools.ui.i18n.appStrings
import com.cellzing.networktools.ui.theme.JetBrainsMonoFontFamily
import com.cellzing.networktools.ui.theme.LocalTelemetryColors
import com.cellzing.networktools.ui.theme.TabularMonoStyle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.Polygon
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val NOC_DARK_MAP_STYLE_JSON = """
[
  {"elementType":"geometry","stylers":[{"color":"#0b1220"}]},
  {"elementType":"labels.text.fill","stylers":[{"color":"#8ca6c9"}]},
  {"elementType":"labels.text.stroke","stylers":[{"color":"#080e1a"}]},
  {"featureType":"administrative","elementType":"geometry.stroke","stylers":[{"color":"#1d314d"}]},
  {"featureType":"landscape.man_made","elementType":"geometry.stroke","stylers":[{"color":"#16243a"}]},
  {"featureType":"poi","elementType":"geometry","stylers":[{"color":"#101a2e"}]},
  {"featureType":"poi","elementType":"labels.icon","stylers":[{"visibility":"off"}]},
  {"featureType":"road","elementType":"geometry","stylers":[{"color":"#17263d"}]},
  {"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#0e192a"}]},
  {"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#1f3654"}]},
  {"featureType":"transit","elementType":"geometry","stylers":[{"color":"#132033"}]},
  {"featureType":"water","elementType":"geometry","stylers":[{"color":"#060c17"}]}
]
"""

data class EstimatedTowerNode(
    val id: String,
    val title: String,
    val technology: String,
    val bandLabel: String,
    val pciOrPsc: String,
    val signalDbm: Int?,
    val isServing: Boolean,
    val estimatedDistanceMeters: Int,
    val bearingFromUserDeg: Double,
    val sectorAzimuthDeg: Double,
    val towerLatLng: LatLng,
    val sectorConePoints: List<LatLng>
)

object CellTowerSpatialEstimator {

    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val SECTOR_BEAMWIDTH_DEG = 64.0

    fun isValidMapsApiKey(rawKey: String?): Boolean {
        val trimmed = rawKey?.trim().orEmpty()
        if (trimmed.length < 16) return false
        if (trimmed.any { it.isWhitespace() }) return false
        val upper = trimmed.uppercase(Locale.US)
        if (upper == "PLACEHOLDER" ||
            upper == "MAPS_API_KEY_DEFAULT_VALUE" ||
            upper == "NULL" ||
            upper == "NONE" ||
            upper.startsWith("YOUR_") ||
            upper.contains("DEFAULT_VALUE") ||
            upper.contains("REPLACE_ME")
        ) {
            return false
        }
        return true
    }

    fun estimateNearbyTowers(
        userLat: Double,
        userLon: Double,
        snapshot: NetworkTelemetrySnapshot
    ): List<EstimatedTowerNode> {
        val cells = buildList {
            snapshot.fieldTest.servingCell?.let { add(it) }
            addAll(snapshot.fieldTest.neighborCells)
        }

        if (cells.isNotEmpty()) {
            val seenIds = HashSet<String>()
            val result = mutableListOf<EstimatedTowerNode>()
            cells.forEachIndexed { index, cell ->
                val dedupKey = "${cell.technology}:${cell.enbOrGnbId}:${cell.sectorId}:${cell.pciOrPsc}:${cell.arfcnNumber}"
                if (!seenIds.add(dedupKey)) return@forEachIndexed

                val distanceM = (cell.estimatedDistanceMeters ?: estimateDistanceFromDbm(cell.rsrpDbm ?: cell.dbm))
                    .coerceIn(160, 2200)
                val seed = abs((cell.enbOrGnbId + ":" + cell.pciOrPsc + ":" + index).hashCode())
                val baseBearing = (seed % 360).toDouble()
                val adjustedBearing = (baseBearing + (index * 47.0)) % 360.0
                val towerCoord = offsetLatLng(userLat, userLon, distanceM.toDouble(), adjustedBearing)

                val towardUserAzimuth = (adjustedBearing + 180.0) % 360.0
                val sectorAzimuth = if (cell.isRegistered) {
                    towardUserAzimuth
                } else {
                    val sectorOffset = (((seed / 7) % 5) - 2) * 26.0
                    (towardUserAzimuth + sectorOffset + 360.0) % 360.0
                }

                val coneRadius = (distanceM * 1.18).coerceIn(280.0, 1500.0)
                val conePoints = buildSectorConePolygon(
                    apex = towerCoord,
                    azimuthDeg = sectorAzimuth,
                    beamwidthDeg = SECTOR_BEAMWIDTH_DEG,
                    radiusMeters = coneRadius
                )

                val shortIdentity = when {
                    cell.enbOrGnbId != "--" -> "${cell.technology} • eNB/gNB ${cell.enbOrGnbId}"
                    cell.pciOrPsc != "--" -> "${cell.technology} • PCI ${cell.pciOrPsc}"
                    else -> "${cell.technology} #${index + 1}"
                }

                result.add(
                    EstimatedTowerNode(
                        id = dedupKey,
                        title = shortIdentity,
                        technology = cell.technology,
                        bandLabel = cell.bandLabel.takeIf { it != "--" } ?: cell.arfcnLabel,
                        pciOrPsc = cell.pciOrPsc,
                        signalDbm = cell.rsrpDbm ?: cell.dbm,
                        isServing = cell.isRegistered,
                        estimatedDistanceMeters = distanceM,
                        bearingFromUserDeg = adjustedBearing,
                        sectorAzimuthDeg = sectorAzimuth,
                        towerLatLng = towerCoord,
                        sectorConePoints = conePoints
                    )
                )
            }
            return result
        }

        return snapshot.cellTowers.mapIndexed { index, summary ->
            val distanceM = estimateDistanceFromDbm(summary.strengthDbm).coerceIn(180, 2200)
            val seed = abs((summary.cellIdentity + ":" + index).hashCode())
            val bearing = ((seed % 360) + index * 53.0) % 360.0
            val towerCoord = offsetLatLng(userLat, userLon, distanceM.toDouble(), bearing)
            val towardUserAzimuth = (bearing + 180.0) % 360.0
            val sectorAzimuth = if (summary.isRegistered) {
                towardUserAzimuth
            } else {
                (towardUserAzimuth + (((seed % 5) - 2) * 25.0) + 360.0) % 360.0
            }
            val conePoints = buildSectorConePolygon(
                apex = towerCoord,
                azimuthDeg = sectorAzimuth,
                beamwidthDeg = SECTOR_BEAMWIDTH_DEG,
                radiusMeters = (distanceM * 1.15).coerceIn(280.0, 1450.0)
            )
            EstimatedTowerNode(
                id = "${summary.technology}:${summary.cellIdentity}:$index",
                title = "${summary.technology} • ${summary.cellIdentity}",
                technology = summary.technology,
                bandLabel = summary.bandOrChannel,
                pciOrPsc = summary.cellIdentity,
                signalDbm = summary.strengthDbm,
                isServing = summary.isRegistered,
                estimatedDistanceMeters = distanceM,
                bearingFromUserDeg = bearing,
                sectorAzimuthDeg = sectorAzimuth,
                towerLatLng = towerCoord,
                sectorConePoints = conePoints
            )
        }
    }

    fun estimateDistanceFromDbm(dbm: Int?): Int {
        val signal = (dbm ?: -95).coerceIn(-128, -50)
        val norm = ((-signal - 50) / 78.0).coerceIn(0.08, 1.0)
        return (160.0 + norm * 1650.0).toInt()
    }

    fun offsetLatLng(
        latDeg: Double,
        lonDeg: Double,
        distanceMeters: Double,
        bearingDeg: Double
    ): LatLng {
        val angularDist = distanceMeters / EARTH_RADIUS_METERS
        val bearingRad = bearingDeg * PI / 180.0
        val lat1 = latDeg * PI / 180.0
        val lon1 = lonDeg * PI / 180.0

        val lat2 = asin(
            sin(lat1) * cos(angularDist) +
                cos(lat1) * sin(angularDist) * cos(bearingRad)
        )
        val lon2 = lon1 + atan2(
            sin(bearingRad) * sin(angularDist) * cos(lat1),
            cos(angularDist) - sin(lat1) * sin(lat2)
        )
        return LatLng(lat2 * 180.0 / PI, lon2 * 180.0 / PI)
    }

    fun buildSectorConePolygon(
        apex: LatLng,
        azimuthDeg: Double,
        beamwidthDeg: Double,
        radiusMeters: Double,
        steps: Int = 10
    ): List<LatLng> {
        val halfBeam = beamwidthDeg / 2.0
        val startAngle = azimuthDeg - halfBeam
        val pts = ArrayList<LatLng>(steps + 2)
        pts.add(apex)
        for (i in 0..steps) {
            val angle = (startAngle + (beamwidthDeg * i / steps.toDouble()) + 360.0) % 360.0
            pts.add(offsetLatLng(apex.latitude, apex.longitude, radiusMeters, angle))
        }
        return pts
    }

    fun formatCompassDirection(deg: Double): String {
        val norm = ((deg % 360.0) + 360.0) % 360.0
        val cardinal = when {
            norm < 22.5 || norm >= 337.5 -> "شمال"
            norm < 67.5 -> "شمال شرق"
            norm < 112.5 -> "شرق"
            norm < 157.5 -> "جنوب شرق"
            norm < 202.5 -> "جنوب"
            norm < 247.5 -> "جنوب غرب"
            norm < 292.5 -> "غرب"
            else -> "شمال غرب"
        }
        return "${norm.toInt()}° ($cardinal)"
    }

    @Composable
    fun localizedCompassDirection(deg: Double): String {
        val norm = ((deg % 360.0) + 360.0) % 360.0
        val cardinalRes = when {
            norm < 22.5 || norm >= 337.5 -> R.string.dir_n
            norm < 67.5 -> R.string.dir_ne
            norm < 112.5 -> R.string.dir_e
            norm < 157.5 -> R.string.dir_se
            norm < 202.5 -> R.string.dir_s
            norm < 247.5 -> R.string.dir_sw
            norm < 292.5 -> R.string.dir_w
            else -> R.string.dir_nw
        }
        return "${norm.toInt()}° (${stringResource(cardinalRes)})"
    }
}

@Composable
fun CellTowerGoogleMapCard(
    snapshot: NetworkTelemetrySnapshot,
    currentLocation: GeoCoordinate?,
    spots: List<SignalSpotEntity> = emptyList(),
    onRequestFineLocation: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.4f

    val anchorLat = currentLocation?.latitude ?: 24.7136
    val anchorLon = currentLocation?.longitude ?: 46.6753
    val userLatLng = remember(anchorLat, anchorLon) { LatLng(anchorLat, anchorLon) }

    val towers = remember(anchorLat, anchorLon, snapshot.fieldTest, snapshot.cellTowers) {
        CellTowerSpatialEstimator.estimateNearbyTowers(anchorLat, anchorLon, snapshot)
    }

    var selectedTowerId by remember { mutableStateOf<String?>(null) }
    val selectedTower = remember(towers, selectedTowerId) {
        towers.firstOrNull { it.id == selectedTowerId } ?: towers.firstOrNull { it.isServing } ?: towers.firstOrNull()
    }

    var useHybridOrTileLayer by rememberSaveable { mutableStateOf(false) }
    var showHeatmapPoints by rememberSaveable { mutableStateOf(true) }
    var isFullScreenOpen by remember { mutableStateOf(false) }

    val hasConfiguredMapsKey = remember {
        CellTowerSpatialEstimator.isValidMapsApiKey(BuildConfig.MAPS_API_KEY)
    }

    if (hasConfiguredMapsKey) {
        GoogleMapsTowerCardBody(
            snapshot = snapshot,
            currentLocation = currentLocation,
            userLatLng = userLatLng,
            towers = towers,
            selectedTower = selectedTower,
            spots = spots,
            isDarkTheme = isDarkTheme,
            useHybridSatellite = useHybridOrTileLayer,
            showHeatmapPoints = showHeatmapPoints,
            isFullScreenOpen = isFullScreenOpen,
            onToggleHeatmap = { showHeatmapPoints = !showHeatmapPoints },
            onToggleLayer = { useHybridOrTileLayer = !useHybridOrTileLayer },
            onSelectTower = { selectedTowerId = it },
            onSetFullScreen = { isFullScreenOpen = it },
            onRequestFineLocation = onRequestFineLocation,
            modifier = modifier
        )
    } else {
        OsmFallbackTowerCardBody(
            snapshot = snapshot,
            currentLocation = currentLocation,
            anchorLat = anchorLat,
            anchorLon = anchorLon,
            userLatLng = userLatLng,
            towers = towers,
            selectedTower = selectedTower,
            spots = spots,
            showTilesLayer = !useHybridOrTileLayer,
            showHeatmapPoints = showHeatmapPoints,
            isFullScreenOpen = isFullScreenOpen,
            onToggleHeatmap = { showHeatmapPoints = !showHeatmapPoints },
            onToggleLayer = { useHybridOrTileLayer = !useHybridOrTileLayer },
            onSelectTower = { selectedTowerId = it },
            onSetFullScreen = { isFullScreenOpen = it },
            onRequestFineLocation = onRequestFineLocation,
            modifier = modifier
        )
    }
}

@Composable
private fun GoogleMapsTowerCardBody(
    snapshot: NetworkTelemetrySnapshot,
    currentLocation: GeoCoordinate?,
    userLatLng: LatLng,
    towers: List<EstimatedTowerNode>,
    selectedTower: EstimatedTowerNode?,
    spots: List<SignalSpotEntity>,
    isDarkTheme: Boolean,
    useHybridSatellite: Boolean,
    showHeatmapPoints: Boolean,
    isFullScreenOpen: Boolean,
    onToggleHeatmap: () -> Unit,
    onToggleLayer: () -> Unit,
    onSelectTower: (String) -> Unit,
    onSetFullScreen: (Boolean) -> Unit,
    onRequestFineLocation: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(userLatLng, 14.2f)
    }

    LaunchedEffect(userLatLng) {
        if (currentLocation != null) {
            try {
                cameraPositionState.animate(
                    CameraUpdateFactory.newLatLngZoom(userLatLng, cameraPositionState.position.zoom.coerceAtLeast(14f))
                )
            } catch (_: Exception) {
            }
        }
    }

    val nocMapStyle = remember(isDarkTheme) {
        if (isDarkTheme) MapStyleOptions(NOC_DARK_MAP_STYLE_JSON) else null
    }
    val hasAnyLocationPermission = snapshot.hasFineLocationPermission || snapshot.hasCoarseLocationPermission

    TowerMapCardChrome(
        towers = towers,
        selectedTower = selectedTower,
        showHeatmapPoints = showHeatmapPoints,
        isLayerHighlighted = useHybridSatellite,
        showNoKeyHint = false,
        onToggleHeatmap = onToggleHeatmap,
        onToggleLayer = onToggleLayer,
        onRecenter = {
            if (!snapshot.hasFineLocationPermission) {
                onRequestFineLocation?.invoke()
            }
            coroutineScope.launch {
                try {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(userLatLng, 14.5f)
                    )
                } catch (_: Exception) {
                }
            }
        },
        onOpenFullScreen = { onSetFullScreen(true) },
        onSelectTowerChip = { tower ->
            onSelectTower(tower.id)
            coroutineScope.launch {
                try {
                    cameraPositionState.animate(
                        CameraUpdateFactory.newLatLngZoom(tower.towerLatLng, 14.5f)
                    )
                } catch (_: Exception) {
                }
            }
        },
        modifier = modifier,
        viewportContent = {
            TowersGoogleMapCanvas(
                userLatLng = userLatLng,
                towers = towers,
                selectedTower = selectedTower,
                spots = spots,
                showHeatmapPoints = showHeatmapPoints,
                useHybridSatellite = useHybridSatellite,
                hasAnyLocationPermission = hasAnyLocationPermission,
                nocMapStyle = nocMapStyle,
                cameraPositionState = cameraPositionState,
                onSelectTower = { tower ->
                    onSelectTower(tower.id)
                    coroutineScope.launch {
                        try {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLng(tower.towerLatLng)
                            )
                        } catch (_: Exception) {
                        }
                    }
                }
            )
        }
    )

    if (isFullScreenOpen) {
        TowerFullScreenDialog(onDismiss = { onSetFullScreen(false) }) {
            TowersGoogleMapCanvas(
                userLatLng = userLatLng,
                towers = towers,
                selectedTower = selectedTower,
                spots = spots,
                showHeatmapPoints = showHeatmapPoints,
                useHybridSatellite = useHybridSatellite,
                hasAnyLocationPermission = hasAnyLocationPermission,
                nocMapStyle = nocMapStyle,
                cameraPositionState = cameraPositionState,
                onSelectTower = { onSelectTower(it.id) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun OsmFallbackTowerCardBody(
    snapshot: NetworkTelemetrySnapshot,
    currentLocation: GeoCoordinate?,
    anchorLat: Double,
    anchorLon: Double,
    userLatLng: LatLng,
    towers: List<EstimatedTowerNode>,
    selectedTower: EstimatedTowerNode?,
    spots: List<SignalSpotEntity>,
    showTilesLayer: Boolean,
    showHeatmapPoints: Boolean,
    isFullScreenOpen: Boolean,
    onToggleHeatmap: () -> Unit,
    onToggleLayer: () -> Unit,
    onSelectTower: (String) -> Unit,
    onSetFullScreen: (Boolean) -> Unit,
    onRequestFineLocation: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tileLoader = remember(context) { OsmTileLoader(context.applicationContext) }
    var centerLat by remember { mutableStateOf(anchorLat) }
    var centerLon by remember { mutableStateOf(anchorLon) }
    var zoom by remember { mutableIntStateOf(14) }
    var hasAutoCentered by remember { mutableStateOf(currentLocation != null) }

    LaunchedEffect(anchorLat, anchorLon, currentLocation) {
        if (currentLocation != null && !hasAutoCentered) {
            centerLat = anchorLat
            centerLon = anchorLon
            hasAutoCentered = true
        }
    }

    TowerMapCardChrome(
        towers = towers,
        selectedTower = selectedTower,
        showHeatmapPoints = showHeatmapPoints,
        isLayerHighlighted = showTilesLayer,
        showNoKeyHint = true,
        onToggleHeatmap = onToggleHeatmap,
        onToggleLayer = onToggleLayer,
        onRecenter = {
            if (!snapshot.hasFineLocationPermission) {
                onRequestFineLocation?.invoke()
            }
            centerLat = anchorLat
            centerLon = anchorLon
            zoom = 14
        },
        onOpenFullScreen = { onSetFullScreen(true) },
        onSelectTowerChip = { tower ->
            onSelectTower(tower.id)
            centerLat = tower.towerLatLng.latitude
            centerLon = tower.towerLatLng.longitude
            zoom = 14
        },
        modifier = modifier,
        viewportContent = {
            TowersOsmRadarMapCanvas(
                tileLoader = tileLoader,
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                userLatLng = userLatLng,
                towers = towers,
                selectedTower = selectedTower,
                spots = spots,
                showHeatmapPoints = showHeatmapPoints,
                showOsmTiles = showTilesLayer,
                onPan = { newLat, newLon ->
                    centerLat = newLat
                    centerLon = newLon
                },
                onZoomChange = { zoom = it.coerceIn(11, 17) },
                onSelectTower = { tower ->
                    onSelectTower(tower.id)
                    centerLat = tower.towerLatLng.latitude
                    centerLon = tower.towerLatLng.longitude
                }
            )
        }
    )

    if (isFullScreenOpen) {
        TowerFullScreenDialog(onDismiss = { onSetFullScreen(false) }) {
            TowersOsmRadarMapCanvas(
                tileLoader = tileLoader,
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                userLatLng = userLatLng,
                towers = towers,
                selectedTower = selectedTower,
                spots = spots,
                showHeatmapPoints = showHeatmapPoints,
                showOsmTiles = showTilesLayer,
                onPan = { newLat, newLon ->
                    centerLat = newLat
                    centerLon = newLon
                },
                onZoomChange = { zoom = it.coerceIn(11, 17) },
                onSelectTower = { onSelectTower(it.id) },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun TowerMapCardChrome(
    towers: List<EstimatedTowerNode>,
    selectedTower: EstimatedTowerNode?,
    showHeatmapPoints: Boolean,
    isLayerHighlighted: Boolean,
    showNoKeyHint: Boolean,
    onToggleHeatmap: () -> Unit,
    onToggleLayer: () -> Unit,
    onRecenter: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onSelectTowerChip: (EstimatedTowerNode) -> Unit,
    modifier: Modifier = Modifier,
    viewportContent: @Composable () -> Unit
) {
    val telemetryColors = LocalTelemetryColors.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("google_maps_cell_towers_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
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
                        imageVector = Icons.Rounded.CellTower,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.tower_map_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.tower_map_subtitle, towers.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleHeatmap,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_toggle_heatmap_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BubbleChart,
                            contentDescription = stringResource(R.string.tower_map_heatmap_cd),
                            tint = if (showHeatmapPoints) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onToggleLayer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_toggle_layer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = stringResource(R.string.tower_map_layer_cd),
                            tint = if (isLayerHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRecenter,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_recenter_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = stringResource(R.string.tower_map_center_cd),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = onOpenFullScreen,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.tower_map_fullscreen_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (showNoKeyHint) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tower_map_no_key_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val cdMap = stringResource(R.string.cd_google_maps_towers)
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .semantics { contentDescription = cdMap }
                    .testTag("google_maps_towers_viewport")
            ) {
                viewportContent()
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (towers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    towers.forEachIndexed { idx, tower ->
                        val isSelected = selectedTower?.id == tower.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectTowerChip(tower) },
                            label = {
                                Text(
                                    text = if (tower.isServing) "★ ${tower.bandLabel} (${tower.estimatedDistanceMeters}m)"
                                    else "${tower.technology} PCI ${tower.pciOrPsc}",
                                    fontSize = 11.sp
                                )
                            },
                            modifier = Modifier.testTag("gmap_tower_chip_$idx")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
            }

            if (selectedTower != null) {
                val towerAccent = signalColorForDbm(selectedTower.signalDbm, telemetryColors)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, towerAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(towerAccent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = selectedTower.title,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = towerAccent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = stringResource(if (selectedTower.isServing) R.string.tower_map_serving else R.string.tower_map_neighbor),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = towerAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpatialMiniStat(
                                label = stringResource(R.string.tower_map_est_dist),
                                value = "${selectedTower.estimatedDistanceMeters} m",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SpatialMiniStat(
                                label = stringResource(R.string.tower_map_azimuth),
                                value = CellTowerSpatialEstimator.localizedCompassDirection(selectedTower.sectorAzimuthDeg),
                                accent = telemetryColors.upload,
                                modifier = Modifier.weight(1.25f)
                            )
                            SpatialMiniStat(
                                label = stringResource(R.string.tower_map_signal),
                                value = selectedTower.signalDbm?.let { "$it dBm" } ?: "--",
                                accent = towerAccent,
                                modifier = Modifier.weight(0.95f)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tower_map_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tower_map_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TowerFullScreenDialog(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_fullscreen_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.tower_map_close_cd)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TowersOsmRadarMapCanvas(
    tileLoader: OsmTileLoader,
    centerLat: Double,
    centerLon: Double,
    zoom: Int,
    userLatLng: LatLng,
    towers: List<EstimatedTowerNode>,
    selectedTower: EstimatedTowerNode?,
    spots: List<SignalSpotEntity>,
    showHeatmapPoints: Boolean,
    showOsmTiles: Boolean,
    onPan: (Double, Double) -> Unit,
    onZoomChange: (Int) -> Unit,
    onSelectTower: (EstimatedTowerNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = appStrings()
    val telemetryColors = LocalTelemetryColors.current
    val isDarkNoc = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val bgColor = if (isDarkNoc) Color(0xFF060E1A) else MaterialTheme.colorScheme.surfaceContainerLow
    val gridColor = if (isDarkNoc) {
        Color(0xFF162A42).copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val userPrimaryColor = MaterialTheme.colorScheme.primary
    val haloBase = if (isDarkNoc) Color(0xFF060E1A) else Color.White
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTrigger by remember { mutableIntStateOf(0) }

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

    LaunchedEffect(showOsmTiles, centerWorldX, centerWorldY, zoom, canvasSize) {
        if (!showOsmTiles || canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        val minTileX = floor((centerWorldX - canvasSize.width / 2.0) / tileSize).toInt() - 1
        val maxTileX = floor((centerWorldX + canvasSize.width / 2.0) / tileSize).toInt() + 1
        val minTileY = floor((centerWorldY - canvasSize.height / 2.0) / tileSize).toInt() - 1
        val maxTileY = floor((centerWorldY + canvasSize.height / 2.0) / tileSize).toInt() + 1
        for (tx in minTileX..maxTileX) {
            for (ty in minTileY..maxTileY) {
                if (tileLoader.getCached(zoom, tx, ty) == null) {
                    launch {
                        if (tileLoader.loadTile(zoom, tx, ty) != null) {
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
                .fillMaxSize()
                .background(bgColor)
                .clipToBounds()
                .onSizeChanged { canvasSize = it }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("osm_tower_radar_canvas")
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
                    .pointerInput(centerLat, centerLon, zoom, towers) {
                        detectTapGestures { offset ->
                            val (wx, wy) = SlippyMapMath.latLonToWorldPixel(centerLat, centerLon, zoom)
                            val tapHitRadiusPx = 30.dp.toPx()
                            val tappedTower = towers.minByOrNull { tower ->
                                val (tx, ty) = SlippyMapMath.latLonToWorldPixel(
                                    tower.towerLatLng.latitude,
                                    tower.towerLatLng.longitude,
                                    zoom
                                )
                                val sx = (tx - wx + size.width / 2.0).toFloat()
                                val sy = (ty - wy + size.height / 2.0).toFloat()
                                hypot(sx - offset.x, sy - offset.y)
                            }?.takeIf { tower ->
                                val (tx, ty) = SlippyMapMath.latLonToWorldPixel(
                                    tower.towerLatLng.latitude,
                                    tower.towerLatLng.longitude,
                                    zoom
                                )
                                val sx = (tx - wx + size.width / 2.0).toFloat()
                                val sy = (ty - wy + size.height / 2.0).toFloat()
                                hypot(sx - offset.x, sy - offset.y) <= tapHitRadiusPx
                            }
                            if (tappedTower != null) {
                                onSelectTower(tappedTower)
                            }
                        }
                    }
            ) {
                val ignoredTrigger = tileTrigger
                if (ignoredTrigger < 0) return@Canvas

                val halfW = size.width / 2.0
                val halfH = size.height / 2.0

                fun toScreenOffset(lat: Double, lon: Double): Offset {
                    val (wx, wy) = SlippyMapMath.latLonToWorldPixel(lat, lon, zoom)
                    return Offset(
                        x = (wx - centerWorldX + halfW).toFloat(),
                        y = (wy - centerWorldY + halfH).toFloat()
                    )
                }

                // 1. Coordinate grid under tiles
                val gridStep = with(density) { 44.dp.toPx() }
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

                // 2. Cached OSM tiles
                if (showOsmTiles) {
                    val minTileX = floor((centerWorldX - halfW) / tileSize).toInt()
                    val maxTileX = floor((centerWorldX + halfW) / tileSize).toInt()
                    val minTileY = floor((centerWorldY - halfH) / tileSize).toInt()
                    val maxTileY = floor((centerWorldY + halfH) / tileSize).toInt()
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
                    if (isDarkNoc) {
                        drawRect(color = Color(0xFF040A14).copy(alpha = 0.24f), size = size)
                    }
                }

                // 3. Signal spots & route trail
                if (showHeatmapPoints && spots.isNotEmpty()) {
                    val routePoints = spots.filter { it.zoneCategory == ZONE_ROUTE || it.zoneCategory.isBlank() }
                        .sortedBy { it.timestampMillis }
                    if (routePoints.size >= 2) {
                        val routePath = Path()
                        routePoints.forEachIndexed { idx, pt ->
                            val o = toScreenOffset(pt.latitude, pt.longitude)
                            if (idx == 0) routePath.moveTo(o.x, o.y) else routePath.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = routePath,
                            color = telemetryColors.upload.copy(alpha = 0.78f),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    spots.forEach { spot ->
                        val o = toScreenOffset(spot.latitude, spot.longitude)
                        val spotColor = when (spot.zoneCategory) {
                            ZONE_DEAD -> telemetryColors.poor
                            ZONE_GOOD -> telemetryColors.excellent
                            else -> signalColorForDbm(spot.signalDbm, telemetryColors)
                        }
                        drawCircle(
                            color = spotColor.copy(alpha = 0.28f),
                            radius = 12.dp.toPx(),
                            center = o
                        )
                        drawCircle(
                            color = spotColor,
                            radius = 4.5.dp.toPx(),
                            center = o
                        )
                    }
                }

                val userScreen = toScreenOffset(userLatLng.latitude, userLatLng.longitude)

                // 4. Tower sector cones & serving link beam
                towers.forEach { tower ->
                    val accent = signalColorForDbm(tower.signalDbm, telemetryColors)
                    val isSelected = selectedTower?.id == tower.id
                    if (tower.sectorConePoints.size >= 3) {
                        val conePath = Path()
                        tower.sectorConePoints.forEachIndexed { idx, pt ->
                            val o = toScreenOffset(pt.latitude, pt.longitude)
                            if (idx == 0) conePath.moveTo(o.x, o.y) else conePath.lineTo(o.x, o.y)
                        }
                        conePath.close()
                        drawPath(
                            path = conePath,
                            color = accent.copy(alpha = if (tower.isServing) 0.24f else if (isSelected) 0.20f else 0.12f)
                        )
                        drawPath(
                            path = conePath,
                            color = accent.copy(alpha = if (tower.isServing || isSelected) 0.88f else 0.45f),
                            style = Stroke(width = if (tower.isServing || isSelected) 2.2.dp.toPx() else 1.2.dp.toPx())
                        )
                    }

                    val towerScreen = toScreenOffset(tower.towerLatLng.latitude, tower.towerLatLng.longitude)
                    if (tower.isServing) {
                        drawLine(
                            color = accent.copy(alpha = 0.9f),
                            start = towerScreen,
                            end = userScreen,
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Tower pin
                    drawCircle(
                        color = haloBase,
                        radius = if (tower.isServing || isSelected) 9.dp.toPx() else 7.dp.toPx(),
                        center = towerScreen
                    )
                    drawCircle(
                        color = accent,
                        radius = if (tower.isServing || isSelected) 6.5.dp.toPx() else 5.dp.toPx(),
                        center = towerScreen
                    )
                    if (isSelected) {
                        drawCircle(
                            color = accent.copy(alpha = 0.55f),
                            radius = 13.dp.toPx(),
                            center = towerScreen,
                            style = Stroke(width = 1.6.dp.toPx())
                        )
                    }
                }

                // 5. User anchor halo & pin
                drawCircle(
                    color = userPrimaryColor.copy(alpha = 0.18f),
                    radius = 22.dp.toPx(),
                    center = userScreen
                )
                drawCircle(
                    color = userPrimaryColor.copy(alpha = 0.72f),
                    radius = 22.dp.toPx(),
                    center = userScreen,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = haloBase,
                    radius = 7.dp.toPx(),
                    center = userScreen
                )
                drawCircle(
                    color = userPrimaryColor,
                    radius = 4.8.dp.toPx(),
                    center = userScreen
                )
            }

            // Zoom +/- pill for OSM mode
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { onZoomChange(zoom + 1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("osm_tower_zoom_in_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = s.mapZoomInCd,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onZoomChange(zoom - 1) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("osm_tower_zoom_out_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = s.mapZoomOutCd,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TowersGoogleMapCanvas(
    userLatLng: LatLng,
    towers: List<EstimatedTowerNode>,
    selectedTower: EstimatedTowerNode?,
    spots: List<SignalSpotEntity>,
    showHeatmapPoints: Boolean,
    useHybridSatellite: Boolean,
    hasAnyLocationPermission: Boolean,
    nocMapStyle: MapStyleOptions?,
    cameraPositionState: CameraPositionState,
    onSelectTower: (EstimatedTowerNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val myLocationLabel = stringResource(R.string.tower_map_my_loc)

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = if (useHybridSatellite) MapType.HYBRID else MapType.NORMAL,
            mapStyleOptions = if (useHybridSatellite) null else nocMapStyle,
            isMyLocationEnabled = hasAnyLocationPermission
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            compassEnabled = true,
            mapToolbarEnabled = false,
            myLocationButtonEnabled = false
        )
    ) {
        Circle(
            center = userLatLng,
            radius = 90.0,
            fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            strokeWidth = 3f
        )
        Marker(
            state = remember(userLatLng) { MarkerState(position = userLatLng) },
            title = myLocationLabel,
            snippet = String.format(Locale.US, "%.4f, %.4f", userLatLng.latitude, userLatLng.longitude),
            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
        )

        if (showHeatmapPoints && spots.isNotEmpty()) {
            val routePoints = spots.filter { it.zoneCategory == ZONE_ROUTE || it.zoneCategory.isBlank() }
                .sortedBy { it.timestampMillis }
                .map { LatLng(it.latitude, it.longitude) }

            if (routePoints.size >= 2) {
                Polyline(
                    points = routePoints,
                    color = telemetryColors.upload.copy(alpha = 0.8f),
                    width = 5f
                )
            }

            spots.forEach { spot ->
                val spotLatLng = LatLng(spot.latitude, spot.longitude)
                val spotColor = when (spot.zoneCategory) {
                    ZONE_DEAD -> telemetryColors.poor
                    ZONE_GOOD -> telemetryColors.excellent
                    else -> signalColorForDbm(spot.signalDbm, telemetryColors)
                }

                Circle(
                    center = spotLatLng,
                    radius = 35.0,
                    fillColor = spotColor.copy(alpha = 0.35f),
                    strokeColor = spotColor.copy(alpha = 0.8f),
                    strokeWidth = 2f
                )

                val hue = when (spot.zoneCategory) {
                    ZONE_DEAD -> BitmapDescriptorFactory.HUE_RED
                    ZONE_GOOD -> BitmapDescriptorFactory.HUE_GREEN
                    else -> when {
                        (spot.signalDbm ?: -100) >= -85 -> BitmapDescriptorFactory.HUE_GREEN
                        (spot.signalDbm ?: -100) >= -98 -> BitmapDescriptorFactory.HUE_CYAN
                        (spot.signalDbm ?: -100) >= -110 -> BitmapDescriptorFactory.HUE_ORANGE
                        else -> BitmapDescriptorFactory.HUE_RED
                    }
                }

                Marker(
                    state = remember(spot.id, spotLatLng) { MarkerState(position = spotLatLng) },
                    title = stringResource(R.string.tower_map_spot_title, spot.signalDbm?.let { "$it dBm" } ?: spot.signalQualityLabel),
                    snippet = "${spot.networkType} • ${spot.carrierName}${if (spot.note.isNotBlank()) " • ${spot.note}" else ""}",
                    icon = BitmapDescriptorFactory.defaultMarker(hue),
                    alpha = 0.9f
                )
            }
        }

        towers.forEach { tower ->
            val accent = signalColorForDbm(tower.signalDbm, telemetryColors)
            val isSelected = selectedTower?.id == tower.id

            Polygon(
                points = tower.sectorConePoints,
                fillColor = accent.copy(alpha = if (tower.isServing) 0.24f else if (isSelected) 0.20f else 0.11f),
                strokeColor = accent.copy(alpha = if (tower.isServing || isSelected) 0.88f else 0.45f),
                strokeWidth = if (tower.isServing || isSelected) 4f else 2f
            )

            if (tower.isServing) {
                Polyline(
                    points = listOf(tower.towerLatLng, userLatLng),
                    color = accent.copy(alpha = 0.9f),
                    width = 6f
                )
            }

            val hue = when {
                tower.isServing -> BitmapDescriptorFactory.HUE_GREEN
                (tower.signalDbm ?: -105) >= -95 -> BitmapDescriptorFactory.HUE_CYAN
                (tower.signalDbm ?: -105) >= -108 -> BitmapDescriptorFactory.HUE_ORANGE
                else -> BitmapDescriptorFactory.HUE_RED
            }

            Marker(
                state = remember(tower.id, tower.towerLatLng) { MarkerState(position = tower.towerLatLng) },
                title = tower.title,
                snippet = "${tower.bandLabel} • ${tower.signalDbm?.let { "$it dBm" } ?: "--"} • ${tower.estimatedDistanceMeters}m",
                icon = BitmapDescriptorFactory.defaultMarker(hue),
                onClick = {
                    onSelectTower(tower)
                    false
                }
            )
        }
    }
}

@Composable
private fun SpatialMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = TabularMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun signalColorForDbm(
    dbm: Int?,
    telemetryColors: com.cellzing.networktools.ui.theme.TelemetryColors
): Color {
    return when {
        dbm == null -> telemetryColors.good
        dbm >= -85 -> telemetryColors.excellent
        dbm >= -98 -> telemetryColors.good
        dbm >= -110 -> telemetryColors.fair
        else -> telemetryColors.poor
    }
}

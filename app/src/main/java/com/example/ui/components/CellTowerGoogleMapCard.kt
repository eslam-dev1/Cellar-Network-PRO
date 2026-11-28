package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.data.network.GeoCoordinate
import com.example.data.network.NetworkTelemetrySnapshot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.TabularMonoStyle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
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

                // Serving tower sector points directly toward the user for spatial coverage alignment;
                // neighbor sectors point near-user or along their 120° sector triad orientation.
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

        // Fallback to CellTowerSummary list if FieldTestCellDetail wasn't populated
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
}

@Composable
fun CellTowerGoogleMapCard(
    snapshot: NetworkTelemetrySnapshot,
    currentLocation: GeoCoordinate?,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    val coroutineScope = rememberCoroutineScope()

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

    var useHybridSatellite by rememberSaveable { mutableStateOf(false) }
    var isFullScreenOpen by remember { mutableStateOf(false) }

    val hasConfiguredMapsKey = remember {
        val key = BuildConfig.MAPS_API_KEY.trim()
        key.isNotEmpty() && key != "MAPS_API_KEY_DEFAULT_VALUE"
    }

    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(userLatLng, 14.2f)
    }

    LaunchedEffect(userLatLng) {
        if (currentLocation != null) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(userLatLng, cameraPositionState.position.zoom.coerceAtLeast(14f))
            )
        }
    }

    val nocMapStyle = remember(isDarkTheme) {
        if (isDarkTheme) MapStyleOptions(NOC_DARK_MAP_STYLE_JSON) else null
    }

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
            // Header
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
                            text = "خريطة الأبراج واتجاه التغطية",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Google Maps SDK • ${towers.size} برج مرصود ومجاور",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { useHybridSatellite = !useHybridSatellite },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_toggle_layer_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = "تبديل طبقة الخريطة",
                            tint = if (useHybridSatellite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                cameraPositionState.animate(
                                    CameraUpdateFactory.newLatLngZoom(userLatLng, 14.5f)
                                )
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_recenter_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = "توسيط الخريطة على موقعي",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { isFullScreenOpen = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gmap_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "عرض خريطة الأبراج بملء الشاشة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!hasConfiguredMapsKey) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = telemetryColors.fair.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, telemetryColors.fair.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = telemetryColors.fair,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "لإظهار بلاطات Google Maps أضف MAPS_API_KEY في لوحة Secrets بـ AI Studio. تظل قطاعات الأبراج ومخاريط الاتجاه فعالة.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Embedded Google Map Viewport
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
                TowersGoogleMapCanvas(
                    userLatLng = userLatLng,
                    towers = towers,
                    selectedTower = selectedTower,
                    useHybridSatellite = useHybridSatellite,
                    nocMapStyle = nocMapStyle,
                    cameraPositionState = cameraPositionState,
                    onSelectTower = { tower ->
                        selectedTowerId = tower.id
                        coroutineScope.launch {
                            cameraPositionState.animate(
                                CameraUpdateFactory.newLatLng(tower.towerLatLng)
                            )
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Tower Selector Chips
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
                            onClick = {
                                selectedTowerId = tower.id
                                coroutineScope.launch {
                                    cameraPositionState.animate(
                                        CameraUpdateFactory.newLatLngZoom(tower.towerLatLng, 14.5f)
                                    )
                                }
                            },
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

            // Spatial Context Details Card for Selected Tower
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
                                    text = if (selectedTower.isServing) "برج متصل" else "برج مجاور",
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
                                label = "المسافة التقديرية",
                                value = "${selectedTower.estimatedDistanceMeters} m",
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SpatialMiniStat(
                                label = "اتجاه التغطية",
                                value = CellTowerSpatialEstimator.formatCompassDirection(selectedTower.sectorAzimuthDeg),
                                accent = telemetryColors.upload,
                                modifier = Modifier.weight(1.25f)
                            )
                            SpatialMiniStat(
                                label = "قوة الإشارة",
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
                            text = "لم تُرصد أبراج خلوية بعد؛ تأكد من تفعيل بيانات الشريحة ومنح أذونات الهاتف والموقع لعرض الأبراج القريبة ومخاريط التغطية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "ملاحظة: مواقع الأبراج واتجاهات القطاعات تقديرية اعتماداً على Timing Advance و RSRP ومعرف الخلية لأن أندرويد لا يتيح إحداثيات GPS الخاصة بالأبراج مباشرة.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    if (isFullScreenOpen) {
        Dialog(
            onDismissRequest = { isFullScreenOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    TowersGoogleMapCanvas(
                        userLatLng = userLatLng,
                        towers = towers,
                        selectedTower = selectedTower,
                        useHybridSatellite = useHybridSatellite,
                        nocMapStyle = nocMapStyle,
                        cameraPositionState = cameraPositionState,
                        onSelectTower = { selectedTowerId = it.id },
                        modifier = Modifier.fillMaxSize()
                    )

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                    ) {
                        IconButton(
                            onClick = { isFullScreenOpen = false },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("gmap_fullscreen_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "إغلاق ملء الشاشة"
                            )
                        }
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
    useHybridSatellite: Boolean,
    nocMapStyle: MapStyleOptions?,
    cameraPositionState: com.google.maps.android.compose.CameraPositionState,
    onSelectTower: (EstimatedTowerNode) -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetryColors = LocalTelemetryColors.current

    GoogleMap(
        modifier = modifier.fillMaxSize(),
        cameraPositionState = cameraPositionState,
        properties = MapProperties(
            mapType = if (useHybridSatellite) MapType.HYBRID else MapType.NORMAL,
            mapStyleOptions = if (useHybridSatellite) null else nocMapStyle,
            isMyLocationEnabled = false
        ),
        uiSettings = MapUiSettings(
            zoomControlsEnabled = false,
            compassEnabled = true,
            mapToolbarEnabled = false,
            myLocationButtonEnabled = false
        )
    ) {
        // User Anchor Halo & Marker
        Circle(
            center = userLatLng,
            radius = 90.0,
            fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            strokeColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
            strokeWidth = 3f
        )
        Marker(
            state = remember(userLatLng) { MarkerState(position = userLatLng) },
            title = "موقعك الحالي",
            snippet = String.format(Locale.US, "%.4f, %.4f", userLatLng.latitude, userLatLng.longitude),
            icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)
        )

        // Nearby Cell Towers & Coverage Direction Cones
        towers.forEach { tower ->
            val accent = signalColorForDbm(tower.signalDbm, telemetryColors)
            val isSelected = selectedTower?.id == tower.id

            // Directional Coverage Sector Polygon
            Polygon(
                points = tower.sectorConePoints,
                fillColor = accent.copy(alpha = if (tower.isServing) 0.24f else if (isSelected) 0.20f else 0.11f),
                strokeColor = accent.copy(alpha = if (tower.isServing || isSelected) 0.88f else 0.45f),
                strokeWidth = if (tower.isServing || isSelected) 4f else 2f
            )

            // Link Line between Serving Tower and User
            if (tower.isServing) {
                Polyline(
                    points = listOf(tower.towerLatLng, userLatLng),
                    color = accent.copy(alpha = 0.9f),
                    width = 6f
                )
            }

            // Tower Marker Pin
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
    telemetryColors: com.example.ui.theme.TelemetryColors
): Color {
    return when {
        dbm == null -> telemetryColors.good
        dbm >= -85 -> telemetryColors.excellent
        dbm >= -98 -> telemetryColors.good
        dbm >= -110 -> telemetryColors.fair
        else -> telemetryColors.poor
    }
}

package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.platform.LocalContext
import com.example.data.network.ControlLaunchOutcome
import com.example.data.network.NetworkControlActions
import com.example.ui.NetworkViewModel
import com.example.ui.components.AutoSwitchSuggestionBanner
import com.example.ui.components.InAppRadioLockDialog
import com.example.ui.components.QuickNetworkResetDialog
import com.example.ui.screens.BandLockingScreen
import com.example.ui.screens.ControlDashboardScreen
import com.example.ui.screens.DataUsageScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.FieldTestScreen
import com.example.ui.screens.LiveTelemetryScreen
import com.example.ui.screens.ProfToolsScreen
import com.example.ui.screens.QuickSettingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SimComparisonScreen
import com.example.ui.theme.NetControlTheme
import kotlinx.coroutines.launch

const val ROUTE_CONTROL = "control_dashboard"
const val ROUTE_QUICK_SETTINGS = "quick_settings"
const val ROUTE_TELEMETRY = "live_telemetry"
const val ROUTE_DIAGNOSTICS = "diagnostics"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_PROF_TOOLS = "prof_tools"
const val ROUTE_DATA_USAGE = "data_usage"
const val ROUTE_FIELD_TEST = "field_test"
const val ROUTE_BAND_LOCKING = "band_locking"
const val ROUTE_SIM_COMPARISON = "sim_comparison"

private data class NavTabItem(
    val route: String,
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var pendingStartRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingStartRoute = intent?.getStringExtra(EXTRA_START_ROUTE)
        setContent {
            val viewModel: NetworkViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.onPermissionsUpdated()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val currentLang = uiState.preferences.appLanguage
            val targetLocale = remember(currentLang) {
                if (currentLang == "system") {
                    java.util.Locale.getDefault()
                } else {
                    java.util.Locale.forLanguageTag(currentLang)
                }
            }

            val localizedConfiguration = remember(targetLocale) {
                val config = android.content.res.Configuration(resources.configuration)
                config.setLocale(targetLocale)
                config.setLayoutDirection(targetLocale)
                config
            }
            val localizedContext = remember(targetLocale, localizedConfiguration) {
                val configContext = createConfigurationContext(localizedConfiguration)
                object : android.content.ContextWrapper(this@MainActivity) {
                    override fun getResources(): android.content.res.Resources = configContext.resources
                }
            }

            LaunchedEffect(targetLocale, currentLang) {
                try {
                    java.util.Locale.setDefault(targetLocale)
                    @Suppress("DEPRECATION")
                    resources.updateConfiguration(localizedConfiguration, resources.displayMetrics)
                } catch (_: Exception) {
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    try {
                        val localeManager = getSystemService(android.app.LocaleManager::class.java)
                        localeManager?.applicationLocales = if (currentLang == "system") {
                            android.os.LocaleList.getEmptyLocaleList()
                        } else {
                            android.os.LocaleList.forLanguageTags(currentLang)
                        }
                    } catch (_: Exception) {
                    }
                }
                try {
                    val tags = if (currentLang == "system") "" else currentLang
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(
                        androidx.core.os.LocaleListCompat.forLanguageTags(tags)
                    )
                } catch (_: Exception) {
                }
            }

            val isRtl = when (targetLocale.language) {
                "ar", "fa", "ur", "he" -> true
                else -> false
            }
            val layoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            val isSystemDark = isSystemInDarkTheme()
            val useDarkBars = uiState.preferences.amoledBlackEnabled || when (uiState.preferences.themeMode) {
                "light" -> false
                "system" -> isSystemDark
                else -> true
            }
            LaunchedEffect(useDarkBars) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalLayoutDirection provides layoutDir,
                LocalActivityResultRegistryOwner provides this@MainActivity
            ) {
                NetControlTheme(
                    themeMode = uiState.preferences.themeMode,
                    dynamicColor = uiState.preferences.dynamicColorEnabled,
                    amoledBlack = uiState.preferences.amoledBlackEnabled,
                    sunlightHighContrast = uiState.sunlightStatus.isHighContrastActive
                ) {
                    NetControlRoot(
                        viewModel = viewModel,
                        pendingStartRoute = pendingStartRoute,
                        onConsumedStartRoute = { pendingStartRoute = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_START_ROUTE)?.let { route ->
            pendingStartRoute = route
        }
    }

    companion object {
        const val EXTRA_START_ROUTE = "extra_start_route"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NetControlRoot(
    viewModel: NetworkViewModel,
    pendingStartRoute: String? = null,
    onConsumedStartRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val tabs = remember {
        listOf(
            NavTabItem(
                route = ROUTE_CONTROL,
                titleRes = R.string.nav_control,
                selectedIcon = Icons.Rounded.Tune,
                unselectedIcon = Icons.Outlined.Tune,
                testTag = "nav_tab_control"
            ),
            NavTabItem(
                route = ROUTE_QUICK_SETTINGS,
                titleRes = R.string.nav_quick_settings,
                selectedIcon = Icons.Rounded.Bolt,
                unselectedIcon = Icons.Outlined.Bolt,
                testTag = "nav_tab_quick_settings"
            ),
            NavTabItem(
                route = ROUTE_TELEMETRY,
                titleRes = R.string.nav_telemetry,
                selectedIcon = Icons.Rounded.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                testTag = "nav_tab_telemetry"
            ),
            NavTabItem(
                route = ROUTE_DIAGNOSTICS,
                titleRes = R.string.nav_diagnostics,
                selectedIcon = Icons.Rounded.NetworkCheck,
                unselectedIcon = Icons.Outlined.NetworkCheck,
                testTag = "nav_tab_diagnostics"
            ),
            NavTabItem(
                route = ROUTE_SETTINGS,
                titleRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_tab_settings"
            ),
            NavTabItem(
                route = ROUTE_PROF_TOOLS,
                titleRes = R.string.nav_prof_tools,
                selectedIcon = Icons.Rounded.Assessment,
                unselectedIcon = Icons.Rounded.Assessment,
                testTag = "nav_tab_prof_tools"
            )
        )
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingStartRoute) {
        val target = pendingStartRoute
        if (!target.isNullOrBlank()) {
            navigateToTab(target)
            onConsumedStartRoute()
        }
    }

    fun showMessage(msg: String) {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val isDataUsageRoute = currentDestination?.route == ROUTE_DATA_USAGE
    val isFieldTestRoute = currentDestination?.route == ROUTE_FIELD_TEST
    val isBandLockingRoute = currentDestination?.route == ROUTE_BAND_LOCKING
    val isSimComparisonRoute = currentDestination?.route == ROUTE_SIM_COMPARISON
    val isSecondaryScreen = isDataUsageRoute || isFieldTestRoute || isBandLockingRoute || isSimComparisonRoute

    fun openDataUsageMonitor() {
        if (!isDataUsageRoute) {
            navController.navigate(ROUTE_DATA_USAGE) {
                launchSingleTop = true
            }
        }
    }

    fun openFieldTestMode() {
        if (!isFieldTestRoute) {
            navController.navigate(ROUTE_FIELD_TEST) {
                launchSingleTop = true
            }
        }
    }

    fun openBandLockingSettings() {
        if (!isBandLockingRoute) {
            navController.navigate(ROUTE_BAND_LOCKING) {
                launchSingleTop = true
            }
        }
    }

    fun openSimComparison() {
        if (!isSimComparisonRoute) {
            navController.navigate(ROUTE_SIM_COMPARISON) {
                launchSingleTop = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    navigationIcon = {
                        if (isSecondaryScreen) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag(
                                        when {
                                            isSimComparisonRoute -> "sim_comparison_back_button"
                                            isBandLockingRoute -> "band_locking_back_button"
                                            isFieldTestRoute -> "field_test_back_button"
                                            else -> "data_usage_back_button"
                                        }
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.btn_back)
                                )
                            }
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = when {
                                    isSimComparisonRoute -> Icons.Rounded.CompareArrows
                                    isBandLockingRoute -> Icons.Rounded.Tune
                                    isFieldTestRoute -> Icons.Rounded.SettingsInputAntenna
                                    isDataUsageRoute -> Icons.Rounded.DataUsage
                                    else -> Icons.Rounded.CellTower
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    when {
                                        isSimComparisonRoute -> R.string.sim_comparison_title
                                        isBandLockingRoute -> R.string.band_locking_title
                                        isFieldTestRoute -> R.string.field_test_mode_title
                                        isDataUsageRoute -> R.string.data_usage_monitor_title
                                        else -> R.string.app_name
                                    }
                                ),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        if (!isSecondaryScreen) {
                            IconButton(
                                onClick = ::openFieldTestMode,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_field_test_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SettingsInputAntenna,
                                    contentDescription = stringResource(R.string.field_test_mode_title),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = ::openDataUsageMonitor,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("topbar_data_usage_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DataUsage,
                                    contentDescription = stringResource(R.string.data_usage_monitor_title),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail && !isSecondaryScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        val scrollState = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(scrollState),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                val labelText = stringResource(tab.titleRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = labelText
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = labelText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 10.sp
                                        )
                                    },
                                    modifier = Modifier
                                        .width(72.dp)
                                        .testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isSecondaryScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            val labelText = stringResource(tab.titleRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = labelText
                                    )
                                },
                                label = {
                                    Text(
                                        text = labelText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AutoSwitchSuggestionBanner(
                        alertState = uiState.autoSwitch,
                        onSwitchRecommended = { target ->
                            viewModel.acceptAutoSwitchSuggestion(target)
                            viewModel.applyPreferredNetworkModeInApp(target, ::showMessage)
                        },
                        onOpenInternetPanel = {
                            viewModel.dismissAutoSwitchSuggestion()
                            val outcome = NetworkControlActions.openInternetPanel(context)
                            when (outcome) {
                                is ControlLaunchOutcome.Opened -> showMessage(outcome.message)
                                is ControlLaunchOutcome.FallbackOpened -> showMessage(outcome.message)
                                is ControlLaunchOutcome.Failed -> showMessage(outcome.message)
                            }
                        },
                        onDismiss = { viewModel.dismissAutoSwitchSuggestion() },
                        modifier = Modifier.widthIn(max = 840.dp)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_CONTROL,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 840.dp)
                        ) {
                        composable(ROUTE_CONTROL) {
                            ControlDashboardScreen(
                                state = uiState,
                                onPermissionsUpdated = { viewModel.onPermissionsUpdated() },
                                onRefreshNow = { viewModel.refreshNow() },
                                onQuickDiagnosticsClick = {
                                    navigateToTab(ROUTE_DIAGNOSTICS)
                                    viewModel.runStandardDiagnostics()
                                },
                                onOpenDataUsageClick = ::openDataUsageMonitor,
                                onOpenSimComparison = ::openSimComparison,
                                onSelectPreferredNetworkMode = { target ->
                                    viewModel.applyPreferredNetworkModeInApp(target, ::showMessage)
                                },
                                onStartQuickNetworkReset = viewModel::startQuickNetworkReset,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_QUICK_SETTINGS) {
                            QuickSettingsScreen(
                                state = uiState,
                                onOpenDataUsageMonitor = ::openDataUsageMonitor,
                                onOpenSimComparison = ::openSimComparison,
                                onSelectPreferredNetworkMode = { target ->
                                    viewModel.applyPreferredNetworkModeInApp(target, ::showMessage)
                                },
                                onStartQuickNetworkReset = viewModel::startQuickNetworkReset,
                                onSetQuickSettingsOrder = viewModel::setQuickSettingsOrder,
                                onToggleFavoriteQuickSetting = viewModel::toggleFavoriteQuickSetting,
                                onToggleHiddenQuickSetting = viewModel::toggleHiddenQuickSetting,
                                onResetQuickSettingsCustomization = viewModel::resetQuickSettingsCustomization,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_DATA_USAGE) {
                            DataUsageScreen(
                                state = uiState,
                                onSelectPeriod = viewModel::setDataUsagePeriod,
                                onSelectNetworkFilter = viewModel::setDataUsageNetworkFilter,
                                onRefreshDataUsage = viewModel::refreshDataUsage,
                                onSaveDataLimitConfig = viewModel::saveDataLimitConfig,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_FIELD_TEST) {
                            FieldTestScreen(
                                state = uiState,
                                onRefreshNow = { viewModel.refreshNow() },
                                onPermissionsUpdated = { viewModel.onPermissionsUpdated() },
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_TELEMETRY) {
                            LiveTelemetryScreen(
                                state = uiState,
                                onToggleRouteTracking = viewModel::setRouteTrackingEnabled,
                                onCaptureRoutePointNow = viewModel::captureRoutePointNow,
                                onClearRouteSamples = viewModel::clearRouteSamples,
                                onSaveSignalSpot = viewModel::saveSignalSpot,
                                onDeleteSignalSpot = viewModel::deleteSignalSpot,
                                onOpenFieldTestMode = ::openFieldTestMode,
                                onSeedVicinitySurvey = viewModel::seedVicinityHistoricalSpots,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_DIAGNOSTICS) {
                            DiagnosticsScreen(
                                state = uiState,
                                onTargetHostChange = viewModel::updateTargetHostInput,
                                onRunStandardDiagnostics = viewModel::runStandardDiagnostics,
                                onRunCellularDiagnostics = viewModel::runCellularBoundDiagnostics,
                                onSelectSpeedTestSizeMb = viewModel::setSpeedTestSizeMb,
                                onStartSpeedTest = viewModel::startSpeedTest,
                                onCancelSpeedTest = viewModel::cancelSpeedTest,
                                onClearLogs = viewModel::clearLogs,
                                onOpenSimComparison = ::openSimComparison
                            )
                        }
                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                state = uiState,
                                onSetRefreshInterval = viewModel::setRefreshInterval,
                                onSetDefaultHost = viewModel::setDefaultPingHost,
                                onSetUseMbps = viewModel::setUseMbps,
                                onSetThemeMode = viewModel::setThemeMode,
                                onSetDynamicColorEnabled = viewModel::setDynamicColorEnabled,
                                onSetAmoledBlackEnabled = viewModel::setAmoledBlackEnabled,
                                onSetDynamicSunlightContrastMode = viewModel::setDynamicSunlightContrastMode,
                                onSetSunlightLuxThreshold = viewModel::setSunlightLuxThreshold,
                                onSimulateAmbientLux = viewModel::simulateAmbientLux,
                                onSetAutoBatterySaver = viewModel::setAutoBatterySaverEnabled,
                                onSetLowBatteryThreshold = viewModel::setLowBatteryThresholdPercent,
                                onSetForceBatterySaver = viewModel::setForceBatterySaverMode,
                                onSetAutoSwitchMonitorEnabled = viewModel::setAutoSwitchMonitorEnabled,
                                onSetCriticalSignalThresholdDbm = viewModel::setCriticalSignalThresholdDbm,
                                onSetCriticalSignalDurationSec = viewModel::setCriticalSignalDurationSec,
                                onSetAutoSwitchNotificationEnabled = viewModel::setAutoSwitchNotificationEnabled,
                                onSetCriticalSignalSoundEnabled = viewModel::setCriticalSignalSoundEnabled,
                                onSetCriticalSignalVibrationEnabled = viewModel::setCriticalSignalVibrationEnabled,
                                onTestCriticalSignalPocketAlert = viewModel::testCriticalSignalPocketAlert,
                                onSetBackgroundMonitoringEnabled = viewModel::setBackgroundMonitoringEnabled,
                                onSetAppLanguage = viewModel::setAppLanguage,
                                onPermissionsUpdated = viewModel::onPermissionsUpdated,
                                onRefreshHomeWidgets = viewModel::refreshHomeWidgets,
                                onExportDiagnosticLogs = viewModel::exportDiagnosticLogsReport,
                                onExportSignalSpots = viewModel::exportSignalCoverageSpotsReport,
                                onOpenBandLocking = ::openBandLockingSettings,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_BAND_LOCKING) {
                            BandLockingScreen(
                                state = uiState,
                                onApplyBandLock = viewModel::applyBandLockConfiguration,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_SIM_COMPARISON) {
                            SimComparisonScreen(
                                state = uiState,
                                onSelectTestSizeMb = viewModel::setSimComparisonSizeMb,
                                onRunSequentialComparison = viewModel::runSequentialDualSimComparison,
                                onMeasureSimSlot = viewModel::measureSimForComparison,
                                onClearComparison = viewModel::clearSimComparison,
                                onRefreshNow = viewModel::refreshNow,
                                onPermissionsUpdated = viewModel::onPermissionsUpdated,
                                onShowMessage = ::showMessage
                            )
                        }
                        composable(ROUTE_PROF_TOOLS) {
                            ProfToolsScreen(
                                state = uiState,
                                onOpenSimComparison = ::openSimComparison,
                                onShowMessage = ::showMessage
                            )
                        }
                    }
                    }
                }
            }
        }

        QuickNetworkResetDialog(
            state = uiState.quickReset,
            onSelectHoldDuration = viewModel::setQuickResetHoldDuration,
            onOpenAirplaneSettings = {
                val outcome = NetworkControlActions.openAirplaneModeSettings(context)
                when (outcome) {
                    is ControlLaunchOutcome.Opened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.FallbackOpened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.Failed -> showMessage(outcome.message)
                }
            },
            onOpenInternetPanel = {
                val outcome = NetworkControlActions.openInternetPanel(context)
                when (outcome) {
                    is ControlLaunchOutcome.Opened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.FallbackOpened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.Failed -> showMessage(outcome.message)
                }
            },
            onSilentRevalidate = {
                val ok = viewModel.runSilentConnectivityRevalidation()
                showMessage(
                    if (ok) "تم إرسال طلب إعادة فحص مسار الشبكة للنظام"
                    else "تم تحديث قراءات الإشارة الحالية"
                )
            },
            onRestartReset = viewModel::startQuickNetworkReset,
            onDismiss = viewModel::dismissQuickResetDialog
        )

        InAppRadioLockDialog(
            state = uiState.inAppLockDialog,
            onOpenDirectRadioInfo = {
                val outcome = NetworkControlActions.openRadioInfoMenu(context)
                when (outcome) {
                    is ControlLaunchOutcome.Opened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.FallbackOpened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.Failed -> showMessage(outcome.message)
                }
            },
            onOpenDialerCode = {
                val outcome = NetworkControlActions.openTestingDialerCode(context)
                when (outcome) {
                    is ControlLaunchOutcome.Opened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.FallbackOpened -> showMessage(outcome.message)
                    is ControlLaunchOutcome.Failed -> showMessage(outcome.message)
                }
            },
            onRetryDirectApply = {
                viewModel.retryInAppNetworkLock(::showMessage)
            },
            onDismiss = viewModel::dismissInAppRadioLockDialog,
            onShowMessage = ::showMessage
        )
    }
}

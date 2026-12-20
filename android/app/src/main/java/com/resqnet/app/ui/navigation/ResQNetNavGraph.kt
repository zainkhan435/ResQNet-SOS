package com.resqnet.app.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.resqnet.app.data.network.BleDiscoveryManager
import com.resqnet.app.data.network.WifiDirectManager
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.screens.AppInfoScreen
import com.resqnet.app.ui.screens.CitizenHomeScreen
import com.resqnet.app.ui.screens.CloudSyncStatusScreen
import com.resqnet.app.ui.screens.CreateSosScreen
import com.resqnet.app.ui.screens.DiagnosticsScreen
import com.resqnet.app.ui.screens.EmergencyDetailsScreen
import com.resqnet.app.ui.screens.LocationConfirmationScreen
import com.resqnet.app.ui.screens.MessageHistoryScreen
import com.resqnet.app.ui.screens.NearbyDevicesScreen
import com.resqnet.app.ui.screens.NetworkStatusScreen
import com.resqnet.app.ui.screens.RoleSelectionScreen
import com.resqnet.app.ui.screens.SettingsScreen
import com.resqnet.app.ui.screens.SplashScreen
import com.resqnet.app.ui.screens.WelcomeScreen
import com.resqnet.app.ui.screens.WifiDirectConnectionScreen
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.viewmodel.ResQNetViewModel

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val ROLE_SELECTION = "role_selection"
    const val CITIZEN_HOME = "citizen_home"
    const val RESPONDER_DASHBOARD = "responder_dashboard"
    const val CREATE_SOS = "create_sos"
    const val LOCATION_CONFIRM = "location_confirm"
    const val NEARBY_DEVICES = "nearby_devices"
    const val WIFI_DIRECT_CONNECTION = "wifi_direct_connection"
    const val EMERGENCY_DETAILS = "emergency_details/{sosId}"
    const val MESSAGE_HISTORY = "message_history"
    const val NETWORK_STATUS = "network_status"
    const val DIAGNOSTICS = "diagnostics"
    const val CLOUD_SYNC_STATUS = "cloud_sync_status"
    const val SETTINGS = "settings"
    const val APP_INFO = "app_info"

    fun sosConfirmation(sosId: String) = "emergency_details/$sosId"
    fun emergencyDetails(sosId: String) = "emergency_details/$sosId"
}

@Composable
fun ResQNetNavGraph(
    viewModel: ResQNetViewModel,
    openNearbySignal: Boolean = false,
    openSosIdSignal: String? = null,
    onConsumedSignals: () -> Unit = {}
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsState()
    val transport by viewModel.transportState.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val reportsNewest by viewModel.reportsByNewest.collectAsState()
    val recentEvents by viewModel.recentEvents.collectAsState()
    val isSyncing by viewModel.isSyncingNow.collectAsState()
    val lastSyncSummary by viewModel.lastSyncSummary.collectAsState()
    val cloudHealthMessage by viewModel.cloudHealthMessage.collectAsState()
    val authStatusMessage by viewModel.authStatusMessage.collectAsState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var askedInitialPermissions by rememberSaveable { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshEnvironmentState()
    }

    // Request BLE + Notification + Wi-Fi Direct permissions once upon reaching Home so background auto-alerts work immediately
    LaunchedEffect(settings.onboardingCompleted, currentRoute) {
        if (!askedInitialPermissions &&
            settings.onboardingCompleted &&
            (currentRoute == Routes.CITIZEN_HOME || currentRoute == Routes.RESPONDER_DASHBOARD)
        ) {
            askedInitialPermissions = true
            val missing = (WifiDirectManager.missingRecommendedPermissions(context) +
                BleDiscoveryManager.missingBlePermissions(context)).distinct()
            if (missing.isNotEmpty()) {
                permLauncher.launch(missing.toTypedArray())
            } else {
                viewModel.refreshEnvironmentState()
            }
        }
    }

    LaunchedEffect(openNearbySignal, openSosIdSignal, currentRoute) {
        if (currentRoute == null || currentRoute == Routes.SPLASH) return@LaunchedEffect
        if (openNearbySignal) {
            navController.navigate(Routes.NEARBY_DEVICES) { launchSingleTop = true }
            onConsumedSignals()
        } else if (!openSosIdSignal.isNullOrBlank()) {
            navController.navigate(Routes.emergencyDetails(openSosIdSignal)) { launchSingleTop = true }
            onConsumedSignals()
        }
    }

    val bottomTabRoutes = setOf(
        Routes.CITIZEN_HOME,
        Routes.RESPONDER_DASHBOARD,
        Routes.NEARBY_DEVICES,
        Routes.MESSAGE_HISTORY,
        Routes.SETTINGS
    )

    val homeRoute = if (settings.role == UserRole.RESPONDER) {
        Routes.RESPONDER_DASHBOARD
    } else {
        Routes.CITIZEN_HOME
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentRoute in bottomTabRoutes) {
                NavigationBar(
                    containerColor = CardSurface,
                    tonalElevation = 0.dp
                ) {
                    val items = listOf(
                        Triple(homeRoute, "Home", Icons.Default.Home),
                        Triple(Routes.NEARBY_DEVICES, "Nearby", Icons.Default.WifiTethering),
                        Triple(Routes.MESSAGE_HISTORY, "History", Icons.Default.History),
                        Triple(Routes.SETTINGS, "Profile", Icons.Default.Person)
                    )
                    items.forEach { (route, label, icon) ->
                        val selected = if (route == homeRoute) {
                            currentRoute == Routes.CITIZEN_HOME || currentRoute == Routes.RESPONDER_DASHBOARD
                        } else {
                            currentRoute == route
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = BrandIndigo,
                                selectedTextColor = BrandIndigo,
                                indicatorColor = BrandSoft,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(
                    onboardingCompleted = settings.onboardingCompleted,
                    savedRole = settings.role,
                    onDone = { target ->
                        navController.navigate(target) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.WELCOME) {
                WelcomeScreen(
                    onContinue = { navController.navigate(Routes.ROLE_SELECTION) }
                )
            }

            composable(Routes.ROLE_SELECTION) {
                RoleSelectionScreen(
                    currentRole = settings.role,
                    onSelectRole = { role ->
                        viewModel.selectRole(role, completeOnboarding = true)
                        val dest = if (role == UserRole.RESPONDER) {
                            Routes.RESPONDER_DASHBOARD
                        } else {
                            Routes.CITIZEN_HOME
                        }
                        navController.navigate(dest) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }

            composable(Routes.CITIZEN_HOME) {
                CitizenHomeScreen(
                    settings = settings,
                    transport = transport,
                    isOnline = isOnline,
                    reports = reportsNewest,
                    onCreateSos = { navController.navigate(Routes.CREATE_SOS) },
                    onReceiveDetectedBeacon = {
                        viewModel.triggerReceiveFromBeaconAlert()
                        navController.navigate(Routes.NEARBY_DEVICES)
                    },
                    onSwitchRole = { role -> viewModel.selectRole(role, completeOnboarding = true) },
                    onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                    onOpenHistory = { navController.navigate(Routes.MESSAGE_HISTORY) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                    onOpenReportDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) }
                )
            }

            composable(Routes.RESPONDER_DASHBOARD) {
                CitizenHomeScreen(
                    settings = settings,
                    transport = transport,
                    isOnline = isOnline,
                    reports = reportsNewest,
                    onCreateSos = { navController.navigate(Routes.CREATE_SOS) },
                    onReceiveDetectedBeacon = {
                        viewModel.triggerReceiveFromBeaconAlert()
                        navController.navigate(Routes.NEARBY_DEVICES)
                    },
                    onSwitchRole = { role -> viewModel.selectRole(role, completeOnboarding = true) },
                    onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                    onOpenHistory = { navController.navigate(Routes.MESSAGE_HISTORY) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                    onOpenReportDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) }
                )
            }

            composable(Routes.CREATE_SOS) { entry ->
                val savedState = entry.savedStateHandle
                val hasOverride by savedState.getStateFlow("loc_overridden", false).collectAsState()
                val lat by savedState.getStateFlow<Double?>("loc_lat", null).collectAsState()
                val lng by savedState.getStateFlow<Double?>("loc_lng", null).collectAsState()
                val acc by savedState.getStateFlow<Float?>("loc_acc", null).collectAsState()
                val confirmedLoc = if (lat != null && lng != null) GeoLocation(lat!!, lng!!, acc) else null

                CreateSosScreen(
                    confirmedLocation = confirmedLoc,
                    hasConfirmedLocationOverride = hasOverride,
                    onCaptureLocation = { viewModel.captureCurrentLocation() },
                    onOpenLocationConfirmation = { current ->
                        savedState["pending_lat"] = current?.lat
                        savedState["pending_lng"] = current?.lng
                        savedState["pending_acc"] = current?.acc
                        navController.navigate(Routes.LOCATION_CONFIRM)
                    },
                    onSubmitSos = { category, description, peopleCount, injuredCount, priority, includeLoc, manualLoc, attachUri ->
                        viewModel.submitSos(
                            category = category,
                            description = description,
                            peopleCount = peopleCount,
                            injuredCount = injuredCount,
                            priorityOverride = priority,
                            includeLocation = includeLoc,
                            manualLocation = manualLoc,
                            localAttachmentUri = attachUri
                        ) { createdId ->
                            navController.navigate(Routes.sosConfirmation(createdId)) {
                                popUpTo(Routes.CREATE_SOS) { inclusive = true }
                            }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.LOCATION_CONFIRM) {
                val prevSaved = navController.previousBackStackEntry?.savedStateHandle
                val pLat = prevSaved?.get<Double?>("pending_lat")
                val pLng = prevSaved?.get<Double?>("pending_lng")
                val pAcc = prevSaved?.get<Float?>("pending_acc")
                val initial = if (pLat != null && pLng != null) GeoLocation(pLat, pLng, pAcc) else null

                LocationConfirmationScreen(
                    initialLocation = initial,
                    onCaptureGps = { viewModel.captureCurrentLocation() },
                    onResolveAddress = { lat, lng -> viewModel.resolveReadableAddress(lat, lng) },
                    onConfirmLocation = { confirmed ->
                        prevSaved?.set("loc_overridden", true)
                        prevSaved?.set("loc_lat", confirmed?.lat)
                        prevSaved?.set("loc_lng", confirmed?.lng)
                        prevSaved?.set("loc_acc", confirmed?.acc)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.NEARBY_DEVICES) {
                NearbyDevicesScreen(
                    transport = transport,
                    relayEnabled = settings.autoForwardEnabled,
                    bleEnabled = settings.bleDiscoveryEnabled,
                    onToggleRelay = { enabled -> viewModel.toggleRelayParticipation(enabled) },
                    onRefreshEnvironment = { viewModel.refreshEnvironmentState() },
                    onDiscoverPeers = { viewModel.startPeerDiscovery() },
                    onRefreshPeers = { viewModel.refreshPeers() },
                    onStopDiscovery = { viewModel.stopPeerDiscovery() },
                    onConnectPeer = { addr ->
                        viewModel.connectToPeer(addr, preferGroupOwner = settings.role == UserRole.RESPONDER)
                        navController.navigate(Routes.WIFI_DIRECT_CONNECTION)
                    },
                    onDisconnectP2p = { viewModel.disconnectPeer() },
                    onReceiveDetectedBeacon = { viewModel.triggerReceiveFromBeaconAlert() },
                    onOpenConnectionDetails = { navController.navigate(Routes.WIFI_DIRECT_CONNECTION) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onBack = null
                )
            }

            composable(Routes.WIFI_DIRECT_CONNECTION) {
                WifiDirectConnectionScreen(
                    transport = transport,
                    onRefresh = { viewModel.refreshP2pConnection() },
                    onDisconnect = { viewModel.disconnectPeer() },
                    onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = Routes.EMERGENCY_DETAILS,
                arguments = listOf(navArgument("sosId") { type = NavType.StringType })
            ) { backStack ->
                val sosId = backStack.arguments?.getString("sosId").orEmpty()
                LaunchedEffect(sosId) {
                    if (sosId.isNotBlank()) viewModel.markSosReadAndSilence(sosId)
                }
                val report by viewModel.observeReport(sosId).collectAsState(initial = null)
                EmergencyDetailsScreen(
                    report = report,
                    onAcknowledge = { id, note -> viewModel.acknowledgeSos(id, note) },
                    onResolve = { id, note -> viewModel.resolveSos(id, note) },
                    onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.MESSAGE_HISTORY) {
                MessageHistoryScreen(
                    reports = reportsNewest,
                    onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                    onOpenDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) },
                    onBack = null
                )
            }

            composable(Routes.NETWORK_STATUS) {
                NetworkStatusScreen(
                    transport = transport,
                    isOnline = isOnline,
                    events = recentEvents,
                    onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                    onOpenConnection = { navController.navigate(Routes.WIFI_DIRECT_CONNECTION) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.DIAGNOSTICS) {
                DiagnosticsScreen(
                    settings = settings,
                    transport = transport,
                    isInternetAvailable = isOnline,
                    reports = reportsNewest,
                    onRefreshEnvironment = { viewModel.refreshEnvironmentState() },
                    onRetryDiscovery = { viewModel.refreshPeers() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.CLOUD_SYNC_STATUS) {
                CloudSyncStatusScreen(
                    isOnline = isOnline,
                    isSyncing = isSyncing,
                    settings = settings,
                    reports = reportsNewest,
                    lastSyncSummary = lastSyncSummary,
                    cloudHealthMessage = cloudHealthMessage,
                    onSyncNow = { viewModel.syncNow() },
                    onCheckHealth = { viewModel.testCloudHealth() },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    transport = transport,
                    isOnline = isOnline,
                    reports = reportsNewest,
                    authStatusMessage = authStatusMessage,
                    onSaveSettings = { name, fwd, ttl, autoSync, ble, notifs, bleRecv, autoConn, url, key ->
                        viewModel.updateSettings(name, fwd, ttl, autoSync, ble, notifs, bleRecv, autoConn, url, key)
                    },
                    onSwitchRole = { role -> viewModel.selectRole(role, completeOnboarding = true) },
                    onToggleBle = { enabled -> viewModel.toggleBleDiscovery(enabled) },
                    onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings() },
                    onSignUpCognito = { email, pass -> viewModel.signUpCognito(email, pass) },
                    onConfirmCognito = { email, code -> viewModel.confirmCognito(email, code) },
                    onSignInCognito = { email, pass -> viewModel.signInCognito(email, pass) },
                    onSignOutCognito = { viewModel.signOutCognito() },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                    onGenerateSyntheticDrill = { viewModel.createSyntheticDrill() },
                    onClearSyntheticDrills = { viewModel.clearSyntheticDrills() },
                    onOpenAppInfo = { navController.navigate(Routes.APP_INFO) },
                    onBack = null
                )
            }

            composable(Routes.APP_INFO) {
                AppInfoScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

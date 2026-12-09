package com.resqnet.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.screens.AppInfoScreen
import com.resqnet.app.ui.screens.CitizenHomeScreen
import com.resqnet.app.ui.screens.CloudSyncStatusScreen
import com.resqnet.app.ui.screens.CreateSosScreen
import com.resqnet.app.ui.screens.DiagnosticsScreen
import com.resqnet.app.ui.screens.EmergencyDetailsScreen
import com.resqnet.app.ui.screens.MessageHistoryScreen
import com.resqnet.app.ui.screens.NearbyDevicesScreen
import com.resqnet.app.ui.screens.NetworkStatusScreen
import com.resqnet.app.ui.screens.ResponderDashboardScreen
import com.resqnet.app.ui.screens.RoleSelectionScreen
import com.resqnet.app.ui.screens.SettingsScreen
import com.resqnet.app.ui.screens.SosConfirmationScreen
import com.resqnet.app.ui.screens.SplashScreen
import com.resqnet.app.ui.screens.WelcomeScreen
import com.resqnet.app.ui.screens.WifiDirectConnectionScreen
import com.resqnet.app.ui.viewmodel.ResQNetViewModel

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val ROLE_SELECTION = "role_selection"
    const val CITIZEN_HOME = "citizen_home"
    const val CREATE_SOS = "create_sos"
    const val SOS_CONFIRMATION = "sos_confirmation/{sosId}"
    const val NEARBY_DEVICES = "nearby_devices"
    const val WIFI_DIRECT_CONNECTION = "wifi_direct_connection"
    const val RESPONDER_DASHBOARD = "responder_dashboard"
    const val EMERGENCY_DETAILS = "emergency_details/{sosId}"
    const val MESSAGE_HISTORY = "message_history"
    const val NETWORK_STATUS = "network_status"
    const val DIAGNOSTICS = "diagnostics"
    const val CLOUD_SYNC_STATUS = "cloud_sync_status"
    const val SETTINGS = "settings"
    const val APP_INFO = "app_info"

    fun sosConfirmation(sosId: String) = "sos_confirmation/$sosId"
    fun emergencyDetails(sosId: String) = "emergency_details/$sosId"
}

@Composable
fun ResQNetNavGraph(viewModel: ResQNetViewModel) {
    val navController = rememberNavController()
    val settings by viewModel.settings.collectAsState()
    val transport by viewModel.transportState.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val reportsPriority by viewModel.reportsByPriority.collectAsState()
    val reportsNewest by viewModel.reportsByNewest.collectAsState()
    val recentEvents by viewModel.recentEvents.collectAsState()
    val isSyncing by viewModel.isSyncingNow.collectAsState()
    val lastSyncSummary by viewModel.lastSyncSummary.collectAsState()
    val cloudHealthMessage by viewModel.cloudHealthMessage.collectAsState()

    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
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
                onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                onOpenHistory = { navController.navigate(Routes.MESSAGE_HISTORY) },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenReportDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) }
            )
        }

        composable(Routes.CREATE_SOS) {
            CreateSosScreen(
                onCaptureLocation = { viewModel.captureCurrentLocation() },
                onSubmitSos = { category, description, peopleCount, injuredCount, priority, includeLoc, manualLoc ->
                    viewModel.submitSos(
                        category = category,
                        description = description,
                        peopleCount = peopleCount,
                        injuredCount = injuredCount,
                        priorityOverride = priority,
                        includeLocation = includeLoc,
                        manualLocation = manualLoc
                    ) { createdId ->
                        navController.navigate(Routes.sosConfirmation(createdId)) {
                            popUpTo(Routes.CREATE_SOS) { inclusive = true }
                        }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.SOS_CONFIRMATION,
            arguments = listOf(navArgument("sosId") { type = NavType.StringType })
        ) { backStack ->
            val sosId = backStack.arguments?.getString("sosId").orEmpty()
            val report by viewModel.observeReport(sosId).collectAsState(initial = null)
            SosConfirmationScreen(
                report = report,
                onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                onOpenHistory = { navController.navigate(Routes.MESSAGE_HISTORY) },
                onDoneHome = {
                    navController.navigate(Routes.CITIZEN_HOME) {
                        popUpTo(Routes.CITIZEN_HOME) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.NEARBY_DEVICES) {
            NearbyDevicesScreen(
                transport = transport,
                onRefreshEnvironment = { viewModel.refreshEnvironmentState() },
                onDiscoverPeers = { viewModel.startPeerDiscovery() },
                onRefreshPeers = { viewModel.refreshPeers() },
                onStopDiscovery = { viewModel.stopPeerDiscovery() },
                onConnectPeer = { addr ->
                    viewModel.connectToPeer(addr, preferGroupOwner = settings.role == UserRole.RESPONDER)
                    navController.navigate(Routes.WIFI_DIRECT_CONNECTION)
                },
                onDisconnectP2p = { viewModel.disconnectPeer() },
                onOpenConnectionDetails = { navController.navigate(Routes.WIFI_DIRECT_CONNECTION) },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onBack = { navController.popBackStack() }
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

        composable(Routes.RESPONDER_DASHBOARD) {
            ResponderDashboardScreen(
                settings = settings,
                transport = transport,
                isOnline = isOnline,
                reports = reportsPriority,
                onOpenNearby = { navController.navigate(Routes.NEARBY_DEVICES) },
                onOpenHistory = { navController.navigate(Routes.MESSAGE_HISTORY) },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) }
            )
        }

        composable(
            route = Routes.EMERGENCY_DETAILS,
            arguments = listOf(navArgument("sosId") { type = NavType.StringType })
        ) { backStack ->
            val sosId = backStack.arguments?.getString("sosId").orEmpty()
            val report by viewModel.observeReport(sosId).collectAsState(initial = null)
            EmergencyDetailsScreen(
                report = report,
                onAcknowledge = { id, note -> viewModel.acknowledgeSos(id, note) },
                onResolve = { id, note -> viewModel.resolveSos(id, note) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.MESSAGE_HISTORY) {
            MessageHistoryScreen(
                reports = reportsNewest,
                onOpenDetails = { id -> navController.navigate(Routes.emergencyDetails(id)) },
                onBack = { navController.popBackStack() }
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
                onSaveSettings = { name, fwd, ttl, autoSync, url, key ->
                    viewModel.updateSettings(name, fwd, ttl, autoSync, url, key)
                },
                onSwitchRole = { role ->
                    viewModel.selectRole(role, completeOnboarding = true)
                    val dest = if (role == UserRole.RESPONDER) {
                        Routes.RESPONDER_DASHBOARD
                    } else {
                        Routes.CITIZEN_HOME
                    }
                    navController.navigate(dest) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onOpenCloudSync = { navController.navigate(Routes.CLOUD_SYNC_STATUS) },
                onGenerateSyntheticDrill = { viewModel.createSyntheticDrill() },
                onClearSyntheticDrills = { viewModel.clearSyntheticDrills() },
                onOpenAppInfo = { navController.navigate(Routes.APP_INFO) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.APP_INFO) {
            AppInfoScreen(onBack = { navController.popBackStack() })
        }
    }
}

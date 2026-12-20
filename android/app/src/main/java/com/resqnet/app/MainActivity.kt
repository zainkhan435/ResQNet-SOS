package com.resqnet.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.ui.navigation.ResQNetNavGraph
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.ResQNetTheme
import com.resqnet.app.ui.viewmodel.ResQNetViewModel

class MainActivity : ComponentActivity() {
    private val deepLinkOpenNearbyState = mutableStateOf(false)
    private val deepLinkSosIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        runCatching { ResQNetMeshService.start(this) }
        handleNotificationIntent(intent)

        setContent {
            ResQNetTheme {
                val vm: ResQNetViewModel = viewModel()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    vm.incomingAlerts.collect { sos ->
                        snackbarHostState.showSnackbar(
                            message = "Complete SOS saved [P${sos.priority}] ${sos.category.label}: ${sos.description.take(60)}"
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppBackground)
                ) {
                    ResQNetNavGraph(
                        viewModel = vm,
                        openNearbySignal = deepLinkOpenNearbyState.value,
                        openSosIdSignal = deepLinkSosIdState.value,
                        onConsumedSignals = {
                            deepLinkOpenNearbyState.value = false
                            deepLinkSosIdState.value = null
                        }
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = 12.dp)
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val tappedSosId = intent.getStringExtra(EXTRA_SOS_ID)
        val tappedBeacon = intent.getStringExtra(EXTRA_BEACON_TAG)
        if (!tappedSosId.isNullOrBlank() || !tappedBeacon.isNullOrBlank()) {
            ResQNetMeshService.silenceAlert(this, tappedSosId, tappedBeacon)
        }
        if (intent.getBooleanExtra(EXTRA_OPEN_EMERGENCY_RECEIVE, false)) {
            deepLinkOpenNearbyState.value = true
            (application as? ResQNetApplication)?.container?.meshController?.triggerReceiveAfterNotificationTap()
            intent.removeExtra(EXTRA_OPEN_EMERGENCY_RECEIVE)
        }
        if (!tappedSosId.isNullOrBlank()) {
            deepLinkSosIdState.value = tappedSosId
            intent.removeExtra(EXTRA_SOS_ID)
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? ResQNetApplication)?.container?.meshController?.refreshEnvironmentState()
    }

    companion object {
        const val EXTRA_OPEN_EMERGENCY_RECEIVE = "extra_open_emergency_receive"
        const val EXTRA_BEACON_TAG = "extra_beacon_tag"
        const val EXTRA_SOS_ID = "extra_sos_id"
    }
}

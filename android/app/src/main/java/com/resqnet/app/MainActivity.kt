package com.resqnet.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.ui.navigation.ResQNetNavGraph
import com.resqnet.app.ui.theme.NavyBackground
import com.resqnet.app.ui.theme.ResQNetTheme
import com.resqnet.app.ui.viewmodel.ResQNetViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        runCatching { ResQNetMeshService.start(this) }

        setContent {
            ResQNetTheme {
                val vm: ResQNetViewModel = viewModel()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    vm.incomingAlerts.collect { sos ->
                        snackbarHostState.showSnackbar(
                            message = "SOS [P${sos.priority}] ${sos.category.label}: ${sos.description.take(60)}"
                        )
                    }
                }

                Scaffold(
                    containerColor = NavyBackground,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        ResQNetNavGraph(viewModel = vm)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as? ResQNetApplication)?.container?.meshController?.refreshEnvironmentState()
    }
}

package com.resqnet.app

import android.app.Application
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.remote.CloudSyncWorker
import com.resqnet.app.data.remote.ConnectivityObserver
import com.resqnet.app.data.repository.ResQNetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class AppContainer(private val application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val preferences = AppPreferences(application)
    val database = ResQNetDatabase.getInstance(application)
    val cloudApiClient = CloudApiClient()
    val connectivityObserver = ConnectivityObserver(application)

    val repository = ResQNetRepository(
        appContext = application,
        sosDao = database.sosDao(),
        preferences = preferences,
        cloudApiClient = cloudApiClient
    )

    init {
        scope.launch {
            connectivityObserver.isOnline
                .distinctUntilChanged()
                .collect { online ->
                    if (online && preferences.settings.value.autoCloudSyncEnabled) {
                        CloudSyncWorker.enqueue(application, immediateOnlyIfConnected = false)
                    }
                }
        }
    }

    fun attachTransportService(service: ResQNetMeshService) {
        scope.launch {
            repository.attachService(service)
        }
    }

    fun detachTransportService(service: ResQNetMeshService) {
        repository.detachService(service)
    }
}

class ResQNetApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

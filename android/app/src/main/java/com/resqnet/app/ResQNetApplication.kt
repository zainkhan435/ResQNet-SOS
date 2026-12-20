package com.resqnet.app

import android.app.Application
import com.resqnet.app.data.local.AppPreferences
import com.resqnet.app.data.local.ResQNetDatabase
import com.resqnet.app.data.network.MeshController
import com.resqnet.app.data.remote.CloudApiClient
import com.resqnet.app.data.remote.CloudSyncWorker
import com.resqnet.app.data.remote.CognitoAuthClient
import com.resqnet.app.data.remote.ConnectivityObserver
import com.resqnet.app.data.repository.ResQNetRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(private val application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val preferences = AppPreferences(application)
    val database = ResQNetDatabase.getInstance(application)
    val cloudApiClient = CloudApiClient()
    val cognitoAuthClient = CognitoAuthClient()
    val connectivityObserver = ConnectivityObserver(application)

    lateinit var repository: ResQNetRepository
        private set

    val meshController = MeshController(
        context = application,
        preferences = preferences,
        repositoryProvider = { repository }
    )

    init {
        repository = ResQNetRepository(
            appContext = application,
            sosDao = database.sosDao(),
            preferences = preferences,
            cloudApiClient = cloudApiClient,
            extendedDao = database.extendedDao()
        )
        meshController.initialize()
        scope.launch {
            repository.attachService(meshController)
        }
        scope.launch {
            repository.syncActiveEmergencyBeacons()
        }
        scope.launch {
            connectivityObserver.isOnline.collect { online ->
                if (online && preferences.settings.value.autoCloudSyncEnabled) {
                    CloudSyncWorker.enqueue(application, immediateOnlyIfConnected = false)
                }
            }
        }
    }
}

class ResQNetApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.resqnet.app.security.OfflineSecurityManager.initializePersistentIdentity(applicationContext)
        container = AppContainer(this)
        com.resqnet.app.data.remote.CommunityPresenceWorker.schedulePeriodic(applicationContext)
    }
}

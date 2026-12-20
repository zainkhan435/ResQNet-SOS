package com.resqnet.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.resqnet.app.data.network.BleDiscoveryManager
import com.resqnet.app.data.network.ResQNetMeshService
import com.resqnet.app.data.network.WifiDirectManager
import com.resqnet.app.flutter.FlutterMediaActivityHost
import com.resqnet.app.flutter.FlutterNativeBridge
import com.resqnet.app.ui.viewmodel.ResQNetViewModel
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.embedding.engine.dart.DartExecutor
import java.io.File
import java.util.UUID

/**
 * Primary launcher activity hosting ResQNet's modernised Flutter UI module seamlessly
 * inside the Kotlin Android host application, starting background mesh services and
 * forwarding runtime permissions & notification deep-links into the platform bridge.
 */
class ResQNetFlutterActivity : FlutterFragmentActivity(), FlutterMediaActivityHost {

    private var pendingPermCallback: ((Boolean) -> Unit)? = null
    private var pendingPhotoCallback: ((String?) -> Unit)? = null
    private var pendingCameraFile: File? = null
    private var pendingPermissionPurpose: String = "MEDIA"
    private var nativeBridge: FlutterNativeBridge? = null
    private var pendingDeepLinkTab: Int? = null
    private var pendingDeepLinkSosId: String? = null

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var takePictureLauncher: ActivityResultLauncher<Uri>
    private lateinit var pickImageLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            val app = application as? ResQNetApplication
            app?.container?.meshController?.refreshEnvironmentState()
            val granted = when (pendingPermissionPurpose) {
                "CAMERA" -> results[Manifest.permission.CAMERA] == true
                "AUDIO" -> results[Manifest.permission.RECORD_AUDIO] == true
                else -> results.values.all { it }
            }
            pendingPermCallback?.invoke(granted)
            pendingPermCallback = null
        }

        takePictureLauncher = registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { saved ->
            val path = if (saved) pendingCameraFile?.takeIf { it.exists() }?.absolutePath else null
            pendingPhotoCallback?.invoke(path)
            pendingPhotoCallback = null
            pendingCameraFile = null
        }

        pickImageLauncher = registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            pendingPhotoCallback?.invoke(uri?.toString())
            pendingPhotoCallback = null
        }

        super.onCreate(savedInstanceState)
        runCatching { ResQNetMeshService.start(this) }
        handleNotificationIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        (application as? ResQNetApplication)?.container?.meshController?.refreshEnvironmentState()
        nativeBridge?.refreshStream()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val tappedSosId = intent.getStringExtra(MainActivity.EXTRA_SOS_ID)
        val tappedBeacon = intent.getStringExtra(MainActivity.EXTRA_BEACON_TAG)
        if (!tappedSosId.isNullOrBlank() || !tappedBeacon.isNullOrBlank()) {
            ResQNetMeshService.silenceAlert(this, tappedSosId, tappedBeacon)
        }
        if (intent.getBooleanExtra(MainActivity.EXTRA_OPEN_EMERGENCY_RECEIVE, false)) {
            (application as? ResQNetApplication)?.container?.meshController?.triggerReceiveAfterNotificationTap()
            pendingDeepLinkTab = 1
            intent.removeExtra(MainActivity.EXTRA_OPEN_EMERGENCY_RECEIVE)
        }
        if (!tappedSosId.isNullOrBlank()) {
            pendingDeepLinkSosId = tappedSosId
            pendingDeepLinkTab = 0
            intent.removeExtra(MainActivity.EXTRA_SOS_ID)
        }
        val explicitTab = intent.getIntExtra(ResQNetMeshService.EXTRA_OPEN_TAB, -1)
        if (explicitTab >= 0) {
            pendingDeepLinkTab = explicitTab
            intent.removeExtra(ResQNetMeshService.EXTRA_OPEN_TAB)
        }
        nativeBridge?.pushDeepLink(pendingDeepLinkTab, pendingDeepLinkSosId)
    }

    override fun provideFlutterEngine(context: Context): FlutterEngine {
        val existing = FlutterEngineCache.getInstance().get(FlutterNativeBridge.ENGINE_ID)
        if (existing != null) return existing
        val engine = FlutterEngine(context.applicationContext)
        engine.dartExecutor.executeDartEntrypoint(
            DartExecutor.DartEntrypoint.createDefault()
        )
        FlutterEngineCache.getInstance().put(FlutterNativeBridge.ENGINE_ID, engine)
        return engine
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        val app = application as ResQNetApplication
        val vm = androidx.lifecycle.ViewModelProvider(
            this,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[ResQNetViewModel::class.java]
        val bridge = FlutterNativeBridge(
            context = applicationContext,
            viewModelProvider = { vm },
            mediaHost = this
        )
        nativeBridge = bridge
        bridge.attachToEngine(flutterEngine)
        if (pendingDeepLinkTab != null || pendingDeepLinkSosId != null) {
            bridge.pushDeepLink(pendingDeepLinkTab, pendingDeepLinkSosId)
        }
    }

    override fun ensureAudioPermission(onResult: (Boolean) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            onResult(true)
            return
        }
        pendingPermissionPurpose = "AUDIO"
        pendingPermCallback = onResult
        permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
    }

    override fun ensureCameraPermission(onResult: (Boolean) -> Unit) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            onResult(true)
            return
        }
        pendingPermissionPurpose = "CAMERA"
        pendingPermCallback = onResult
        permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
    }

    override fun requestAllConnectivityPermissions(onResult: (Boolean) -> Unit) {
        val missing = (WifiDirectManager.missingRecommendedPermissions(this) +
            BleDiscoveryManager.missingBlePermissions(this)).distinct()
        if (missing.isEmpty()) {
            (application as? ResQNetApplication)?.container?.meshController?.refreshEnvironmentState()
            onResult(true)
            return
        }
        pendingPermissionPurpose = "CONNECTIVITY"
        pendingPermCallback = onResult
        permissionLauncher.launch(missing.toTypedArray())
    }

    override fun openSystemSettings(action: String) {
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { startActivity(intent) }.onFailure {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
            }
        }
    }

    override fun launchCameraCapture(onResult: (String?) -> Unit) {
        ensureCameraPermission { granted ->
            if (!granted) {
                onResult(null)
                return@ensureCameraPermission
            }
            val dir = File(cacheDir, "camera_photos").apply { mkdirs() }
            val photoFile = File(dir, "cap_${UUID.randomUUID().toString().take(8)}.jpg")
            pendingCameraFile = photoFile
            pendingPhotoCallback = onResult
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
            takePictureLauncher.launch(uri)
        }
    }

    override fun launchGalleryPicker(onResult: (String?) -> Unit) {
        pendingPhotoCallback = onResult
        pickImageLauncher.launch("image/*")
    }
}

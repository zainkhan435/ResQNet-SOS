package com.resqnet.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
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
 * Hosts the modernised Flutter Material 3 UI module seamlessly inside the existing
 * Kotlin Android application via Flutter's official Add-to-App architecture, reusing
 * a pre-warmed cached FlutterEngine and native platform channel bridge.
 */
class ResQNetFlutterActivity : FlutterFragmentActivity(), FlutterMediaActivityHost {

    private var pendingPermCallback: ((Boolean) -> Unit)? = null
    private var pendingPhotoCallback: ((String?) -> Unit)? = null
    private var pendingCameraFile: File? = null
    private var pendingPermissionPurpose: String = "MEDIA"

    private lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var takePictureLauncher: ActivityResultLauncher<Uri>
    private lateinit var pickImageLauncher: ActivityResultLauncher<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { results ->
            val granted = if (pendingPermissionPurpose == "CAMERA") {
                results[Manifest.permission.CAMERA] == true
            } else if (pendingPermissionPurpose == "AUDIO") {
                results[Manifest.permission.RECORD_AUDIO] == true
            } else {
                results.values.all { it }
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
        FlutterNativeBridge(
            context = applicationContext,
            viewModelProvider = { vm },
            mediaHost = this
        ).attachToEngine(flutterEngine)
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

package com.resqnet.app

import android.content.Context
import android.os.Bundle
import com.resqnet.app.flutter.FlutterNativeBridge
import com.resqnet.app.ui.viewmodel.ResQNetViewModel
import io.flutter.embedding.android.FlutterFragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.embedding.engine.dart.DartExecutor

/**
 * Hosts the modernised Flutter Material 3 UI module seamlessly inside the existing
 * Kotlin Android application via Flutter's official Add-to-App architecture, reusing
 * a pre-warmed cached FlutterEngine and native platform channel bridge.
 */
class ResQNetFlutterActivity : FlutterFragmentActivity() {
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
        FlutterNativeBridge(applicationContext) { vm }.attachToEngine(flutterEngine)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }
}

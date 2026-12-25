package de.neonhealth.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import de.neonhealth.App
import de.neonhealth.AppContainer
import de.neonhealth.android.AndroidHooks
import de.neonhealth.android.NeonAndroid
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var app: AppContainer
    private val hooks get() = app.hooks as AndroidHooks

    private val healthPermissions = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) lifecycleScope.launch { hooks.importHealth(30) }
    }

    private val qrScanner = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        hooks.onQrScanned(result.contents)
    }

    private val runtimePermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hooks.refreshLiveService()
    }

    private val watchfacePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { contentResolver.takePersistableUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); hooks.onWatchfacePicked(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = NeonAndroid.init(this)
        hooks.healthPermissionLauncher = { healthPermissions.launch(it) }
        hooks.runtimePermissionLauncher = { runtimePermissions.launch(it) }
        hooks.qrLauncher = {
            qrScanner.launch(com.journeyapps.barcodescanner.ScanOptions().apply {
                setCaptureActivity(BandScannerActivity::class.java)
                setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                setPrompt("QR-Code am Band scannen")
                setBeepEnabled(false)
                setOrientationLocked(false)
            })
        }
        hooks.watchfaceLauncher = { watchfacePicker.launch(arrayOf("*/*")) }

        onBackPressedDispatcher.addCallback(this) {
            if (!app.nav.back()) {
                isEnabled = false
                onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        }

        // Beim Öffnen: Daten auffrischen und abgleichen
        lifecycleScope.launch {
            if (hooks.hasHealthPermissions()) hooks.importHealth(3)
            if (app.store.settings.value.syncPassword.isNotBlank()) app.sync.syncNow()
            app.checkReminders()
            hooks.refreshBandDisplay()
            if (hooks.isHuaweiBand()) hooks.refreshWatchfaces()
        }

        setContent { App(app) }
    }

    override fun onResume() {
        super.onResume()
        hooks.resumeAfterHuaweiHealth()
    }

    override fun onDestroy() {
        hooks.healthPermissionLauncher = null
        hooks.runtimePermissionLauncher = null
        hooks.qrLauncher = null
        hooks.watchfaceLauncher = null
        super.onDestroy()
    }
}

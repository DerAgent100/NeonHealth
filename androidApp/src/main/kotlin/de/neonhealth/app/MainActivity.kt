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

    private val runtimePermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hooks.refreshLiveService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        app = NeonAndroid.init(this)
        hooks.healthPermissionLauncher = { healthPermissions.launch(it) }
        hooks.runtimePermissionLauncher = { runtimePermissions.launch(it) }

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
        }

        setContent { App(app) }
    }

    override fun onDestroy() {
        hooks.healthPermissionLauncher = null
        hooks.runtimePermissionLauncher = null
        super.onDestroy()
    }
}

package de.neonhealth.app

import android.os.Bundle
import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.camera.CameraSettings

class BandScannerActivity : CaptureActivity() {
    private lateinit var scanner: DecoratedBarcodeView

    override fun initializeContent() = super.initializeContent().also { scanner = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ZXing setzt beim Einlesen des Intents die Kameraeinstellungen neu.
        // Vor onResume die Kamera selbst kontinuierlich nachführen lassen.
        scanner.barcodeView.cameraSettings.focusMode = CameraSettings.FocusMode.CONTINUOUS
    }
}

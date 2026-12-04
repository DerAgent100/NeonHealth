package de.neonhealth.app

import android.app.Application
import de.neonhealth.android.NeonAndroid

class NeonApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NeonAndroid.init(this)
    }
}

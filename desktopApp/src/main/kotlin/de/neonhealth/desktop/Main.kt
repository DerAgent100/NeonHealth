package de.neonhealth.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import de.neonhealth.App

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "NeonHealth") { App() }
}

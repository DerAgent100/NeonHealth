package de.neonhealth.ui.band

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.neonhealth.AppContainer
import de.neonhealth.ui.components.*

/** Import des Huawei-Datenexports (wird im nächsten Schritt ausgebaut). */
@Composable
fun HuaweiImportScreen(app: AppContainer) {
    Column {
        TopBar("Huawei-Export importieren", onBack = { app.nav.back() })
        NeonCard(Modifier.fillMaxWidth()) {
            Label("In Arbeit")
            Sub("Der Import des Huawei-Datenexports wird gerade gebaut.", Modifier.padding(top = 6.dp))
        }
    }
}

package it.kore.training.health

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import it.kore.training.ui.BulletText
import it.kore.training.ui.GradientButton
import it.kore.training.ui.K
import it.kore.training.ui.KoreTheme
import it.kore.training.ui.screens.HEALTH_DISCLAIMER

/** Privacy policy for health data, opened by Health Connect from its permission screens. */
class HealthPermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KoreTheme {
                Column(Modifier.fillMaxSize().background(K.Bg).verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Text("KORE e i tuoi dati salute", style = MaterialTheme.typography.headlineSmall, color = K.Accent)
                    Spacer(Modifier.height(12.dp))
                    BulletText("KORE legge da Health Connect solo i dati che scegli tu (passi, distanza, attività, frequenza cardiaca, ossigenazione, respirazione, sonno) per mostrarli nella sezione Health & Activity e nei riepiloghi degli allenamenti.")
                    BulletText("KORE non scrive, non modifica e non cancella dati in Health Connect.")
                    BulletText("I dati vengono elaborati solo sul telefono. L'app non ha accesso a Internet: nessun invio a server, nessuna pubblicità, profilazione o telemetria.")
                    BulletText("I dati salute di KORE non entrano nel backup automatico né nel backup JSON di KORE.")
                    BulletText("Puoi revocare i permessi in qualsiasi momento da Health Connect e cancellare i dati di KORE Health dalle impostazioni del modulo.")
                    BulletText("Per i minori e per chi non indica l'età non vengono mostrati dati calorici né obiettivi.")
                    Spacer(Modifier.height(12.dp))
                    Text(HEALTH_DISCLAIMER, color = K.Muted)
                    Spacer(Modifier.height(20.dp))
                    GradientButton("Chiudi") { finish() }
                }
            }
        }
    }
}

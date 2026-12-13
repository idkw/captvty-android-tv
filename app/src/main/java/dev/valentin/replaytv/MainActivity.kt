package dev.valentin.replaytv

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.valentin.replaytv.ui.ReplayTvRoot
import dev.valentin.replaytv.ui.theme.ReplayTvTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Barres système sombres et transparentes (smartphone) ; sans effet sur TV.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val app = ReplayTvApp.from(this)
        setContent {
            ReplayTvTheme {
                ReplayTvRoot(app)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ReplayTvApp.from(this).updates.checkIfStale()
    }
}

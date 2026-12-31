package io.github.elkojo.sekera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.elkojo.sekera.ui.SekeraUi

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SekeraApp
        setContent { SekeraUi(app.groups, app.settings, app.rates, app.scope) }
    }
}

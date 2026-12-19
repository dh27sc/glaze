package dev.glaze

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.glaze.engine.Engine
import dev.glaze.ui.GlazeApp

class GlazeApplication : Application() {
    val engine by lazy { Engine(this) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()   // transparent bars, icons follow light/dark
        super.onCreate(savedInstanceState)
        setContent { GlazeApp((application as GlazeApplication).engine) }
    }
}

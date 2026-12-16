package com.nexo.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** Actividad única de NEXO; toda la interfaz es Compose for Wear OS. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as NexoApplication).container
        setContent {
            NexoApp(container = container)
        }
    }
}

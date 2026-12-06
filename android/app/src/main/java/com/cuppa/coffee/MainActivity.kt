package com.cuppa.coffee

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.rememberNavController
import com.cuppa.coffee.ui.navigation.CuppaApp

/**
 * The single activity. `enableEdgeToEdge()` makes the bars transparent; the
 * icon appearance follows the resolved scheme inside `CuppaApp`, which is the
 * only place that knows whether the app is dark.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CuppaApplication).container
        setContent {
            CuppaApp(container = container, navController = rememberNavController())
        }
    }
}

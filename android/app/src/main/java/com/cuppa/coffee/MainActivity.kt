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
    private val brew get() = (application as CuppaApplication).container.brew
    private val requests = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    override fun onStart() { super.onStart(); brew.visibility(true) }
    override fun onStop() { brew.visibility(false); super.onStop() }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.action == com.cuppa.coffee.service.BrewTimerService.OPEN) requests.trySend(Unit)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CuppaApplication).container
        if (savedInstanceState == null && intent.action == com.cuppa.coffee.service.BrewTimerService.OPEN) requests.trySend(Unit)
        setContent {
            val nav = rememberNavController()
            CuppaApp(container = container, navController = nav)
            androidx.compose.runtime.LaunchedEffect(nav) { for (request in requests) nav.navigate("brew") { launchSingleTop = true } }
        }
    }
}

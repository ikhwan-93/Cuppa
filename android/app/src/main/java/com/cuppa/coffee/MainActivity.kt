package com.cuppa.coffee

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource

/**
 * Placeholder activity. Plan D replaces this body with the real navigation
 * shell; it exists so the debug APK is installable and later instrumentation
 * has a launch target.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Text(text = stringResource(R.string.app_name))
        }
    }
}

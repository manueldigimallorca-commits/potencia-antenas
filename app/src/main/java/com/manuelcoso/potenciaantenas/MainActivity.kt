package com.manuelcoso.potenciaantenas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.manuelcoso.potenciaantenas.ui.AppRoot
import com.manuelcoso.potenciaantenas.ui.LocalAppContainer
import com.manuelcoso.potenciaantenas.ui.theme.PotenciaAntenasTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as PotenciaAntenasApp).container
        setContent {
            PotenciaAntenasTheme {
                CompositionLocalProvider(LocalAppContainer provides container) {
                    AppRoot()
                }
            }
        }
    }
}

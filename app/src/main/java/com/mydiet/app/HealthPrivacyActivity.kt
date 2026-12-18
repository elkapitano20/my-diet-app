package com.mydiet.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Health Connect pokazuje ten ekran, gdy ktoś pyta, po co aplikacji zgoda na dane zdrowotne. */
class HealthPrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyDietTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("My Diet i Health Connect", style = MaterialTheme.typography.headlineSmall)
                        Text("Gdy włączysz wysyłanie w menu, My Diet zapisuje w Health Connect każdy posiłek z dziennika: " +
                            "nazwę, kalorie, białko, tłuszcz i węglowodany (bez błonnika). Dzięki temu widzą je inne aplikacje, " +
                            "np. Samsung Health.")
                        Text("My Diet niczego z Health Connect nie odczytuje i nie wysyła tych danych nigdzie indziej. " +
                            "Zmiana lub usunięcie wpisu w dzienniku zmienia lub usuwa go też w Health Connect.")
                        Text("Wysyłanie wyłączysz w menu My Diet, a zgodę cofniesz w ustawieniach Health Connect.")
                        Button(::finish) { Text("Zamknij") }
                    }
                }
            }
        }
    }
}

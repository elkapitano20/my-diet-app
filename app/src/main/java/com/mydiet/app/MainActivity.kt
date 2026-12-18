package com.mydiet.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val model: DiaryViewModel by viewModels()

    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.takeIf { result.resultCode == RESULT_OK }
            ?.let(model::addSpoken)
    }

    private val healthPermissions = registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        if (it.containsAll(HealthSync.permissions)) model.switchHealthSync(true)
        else model.notice = Notice("Bez zgody na zapis odżywiania nie da się wysyłać posiłków do Health Connect.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MyDietTheme { DiaryScreen(model, onDictate = ::dictate, onHealthSync = ::toggleHealthSync) } }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        model.onResume()
    }

    private fun handle(intent: Intent) {
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (intent.component?.className == DICTATE_ALIAS && !fromRecents) {
            model.show(LocalDate.now())
            dictate()
        }
    }

    private fun toggleHealthSync() {
        if (model.healthSync) return model.switchHealthSync(false)
        when (HealthSync.status(this)) {
            HealthConnectClient.SDK_AVAILABLE -> lifecycleScope.launch {
                if (HealthSync.granted(this@MainActivity)) model.switchHealthSync(true)
                else healthPermissions.launch(HealthSync.permissions)
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                    "market://details?id=${HealthSync.PROVIDER}&url=healthconnect%3A%2F%2Fonboarding")))
            } catch (_: ActivityNotFoundException) {
                model.notice = Notice("Zainstaluj lub zaktualizuj Health Connect ze Sklepu Play.")
            }
            else -> model.notice = Notice("Health Connect nie działa na tym telefonie.")
        }
    }

    private fun dictate() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Np. 200 g ryżu i 150 g kurczaka")
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        try {
            speech.launch(intent)
        } catch (_: ActivityNotFoundException) {
            model.notice = Notice("Brak rozpoznawania mowy. Zainstaluj lub włącz aplikację Google.")
        }
    }

    companion object { const val DICTATE_ALIAS = "com.mydiet.app.DictateLauncher" }
}

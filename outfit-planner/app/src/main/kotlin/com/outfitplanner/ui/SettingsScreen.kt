package com.outfitplanner.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.outfitplanner.OutfitApp
import com.outfitplanner.core.Place
import com.outfitplanner.outfits
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

fun Context.mayLocate() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Saves a rounded position (about 10 km), which is all the weather needs. */
@SuppressLint("MissingPermission")
suspend fun OutfitApp.updatePlace() {
    if (!mayLocate()) return
    val manager = getSystemService(LocationManager::class.java)
    val provider = LocationManager.NETWORK_PROVIDER
    if (!manager.allProviders.contains(provider) || !manager.isProviderEnabled(provider)) return
    val spot = manager.getLastKnownLocation(provider) ?: withTimeoutOrNull(10_000) {
        suspendCancellableCoroutine { waiting ->
            LocationManagerCompat.getCurrentLocation(manager, provider, null as android.os.CancellationSignal?, mainExecutor) {
                if (waiting.isActive) waiting.resume(it)
            }
        }
    } ?: return
    fun round(x: Double) = (x * 10).roundToInt() / 10.0
    val place = Place(round(spot.latitude), round(spot.longitude))
    repository.update { if (it.place == place) it else it.copy(place = place, tempDay = 0) }
}

@Composable
fun SettingsScreen(does: Doing) {
    val app = LocalContext.current.outfits
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(app.settings.hasKey) }
    var imageModel by remember { mutableStateOf(app.settings.imageModel) }
    var textModel by remember { mutableStateOf(app.settings.textModel) }
    var located by remember { mutableStateOf(app.mayLocate()) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { yes ->
        located = yes
        if (yes) scope.launch { app.updatePlace(); app.prepareToday() }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(12.dp)) {
        Title("Settings")
        Section("Google key")
        Text(
            if (hasKey) "A key is saved, encrypted on this phone."
            else "Add a Gemini key from Google AI Studio for pressed pictures, automatic labels and smarter answers. Google charges you for each pressed picture.",
            color = Quiet,
        )
        OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(if (hasKey) "Replace key" else "Paste key") }, visualTransformation = PasswordVisualTransformation(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ app.settings.key = key; hasKey = true; key = ""; does.say("Key saved") }, enabled = key.isNotBlank()) { Text("Save key") }
            if (hasKey) TextButton({ app.settings.key = null; hasKey = false; does.say("Key removed") }) { Text("Remove key") }
        }
        Section("Weather", Modifier.padding(top = 12.dp))
        Text(if (located) "Outfits use your local weather." else "Allow your approximate location so outfits suit the weather.", color = Quiet)
        if (!located) OutlinedButton({ ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }) { Text("Use my weather") }

        Section("What leaves this phone", Modifier.padding(top = 12.dp))
        Text(
            "With a key, Google gets each cut-out photo, what you type when you ask, and the labels of your clean clothes. " +
                "Open-Meteo gets your location rounded to about 10 km. Everything else stays here, so deleting the app erases your closet.",
            color = Quiet,
        )
        Section("AI models", Modifier.padding(top = 12.dp))
        OutlinedTextField(imageModel, { imageModel = it; app.settings.imageModel = it }, Modifier.fillMaxWidth(), label = { Text("Pictures") }, singleLine = true)
        OutlinedTextField(textModel, { textModel = it; app.settings.textModel = it }, Modifier.fillMaxWidth(), label = { Text("Labels and answers") }, singleLine = true)
    }
}

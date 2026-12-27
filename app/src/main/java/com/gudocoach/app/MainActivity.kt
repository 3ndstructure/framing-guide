package com.gudocoach.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

val Ink = Color(0xFF15181B)
val Sub = Color(0xFF5A6268)
val Accent = Color(0xFF2446D8)
val Soft = Color(0xFFECEFF1)
val Pale = Color(0xFFDBE2FB)
val Sun = Color(0xFFFFE45C)

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Accent, onPrimary = Color.White, background = Color.White, surface = Color.White,
                    onBackground = Ink, onSurface = Ink, secondaryContainer = Pale, surfaceVariant = Soft,
                )
            ) {
                Box(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()) { App(vm) }
            }
        }
    }
}

@Composable
fun App(vm: AppVm) {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        granted = got[Manifest.permission.CAMERA] ?: granted
        if (Manifest.permission.ACCESS_FINE_LOCATION in got) vm.markAskedLocation()
    }
    // 처음 한 번, 카메라와 함께 위치도 물어본다. 위치는 찍은 사진에 장소를 남길 때 쓴다.
    fun askAll() {
        val wantLocation = vm.saveLocation && !vm.askedLocation && !hasFineLocation(ctx)
        val list = listOfNotNull(
            Manifest.permission.CAMERA.takeIf { !granted },
            Manifest.permission.ACCESS_FINE_LOCATION.takeIf { wantLocation },
            Manifest.permission.ACCESS_COARSE_LOCATION.takeIf { wantLocation },
        )
        if (list.isNotEmpty()) ask.launch(list.toTypedArray())
    }
    LaunchedEffect(Unit) { askAll() }

    BackHandler(enabled = vm.screen != Screen.CAMERA) {
        vm.screen = when (vm.screen) {
            Screen.INTENT -> Screen.REVIEW
            Screen.FEEDBACK -> Screen.INTENT
            else -> Screen.CAMERA
        }
    }

    when (vm.screen) {
        Screen.CAMERA -> if (granted) CameraScreen(vm) else Column(
            Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally
        ) {
            Text("카메라를 쓸 수 있게 허용해 주세요", fontSize = 20.sp, textAlign = TextAlign.Center)
            PrimaryButton("카메라 허용하기", Modifier.padding(top = 20.dp)) { askAll() }
        }
        Screen.LIBRARY -> LibraryScreen(vm)
        Screen.REVIEW -> ReviewScreen(vm)
        Screen.INTENT -> IntentScreen(vm)
        Screen.FEEDBACK -> FeedbackScreen(vm)
        Screen.SETTINGS -> SettingsScreen(vm)
        Screen.TRACKS -> TrackScreen(vm)
        Screen.FILM -> FilmScreen(vm)
    }
}

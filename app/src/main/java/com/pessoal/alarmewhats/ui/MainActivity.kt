package com.pessoal.alarmewhats.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pessoal.alarmewhats.Store
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { AppTheme { AppRoot() } }
    }
}

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var pausing by remember { mutableStateOf(false) }

    // Relê as permissões sempre que o app volta para a frente, e a cada 30 s (textos de horário).
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val perms = remember(tick) { readPerms(ctx) }
    LaunchedEffect(tick) { Store.cleanupExpired() }

    BackHandler(enabled = picking) { picking = false }

    Box(Modifier.fillMaxSize().background(C.bg)) {
        run {
            if (picking) {
                PickerScreen(onBack = { picking = false }, onPicked = { id -> picking = false; editing = id })
            } else {
                when (tab) {
                    0 -> HomeScreen(perms, onOpen = { editing = it }, onPick = { picking = true }, onPause = { pausing = true })
                    1 -> ContactsScreen(onOpen = { editing = it }, onPick = { picking = true })
                    else -> SettingsScreen(perms)
                }
            }
        }
        if (!picking) {
            FloatingNav(
                tab,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) { tab = it }
        }
        editing?.let { id -> ContactSheet(id, onDismiss = { editing = null }) }
        if (pausing) PauseSheet(onDismiss = { pausing = false })
    }
}

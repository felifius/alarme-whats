package com.pessoal.alarmewhats.ui

import android.Manifest
import android.graphics.Color as AColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.pessoal.alarmewhats.Rule
import com.pessoal.alarmewhats.Store
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        // Fundo sempre escuro: ícones claros na barra de status e de navegação.
        enableEdgeToEdge(SystemBarStyle.dark(AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { AppTheme { AppRoot() } }
    }
}

private sealed interface Open {
    data class Contact(val rule: Rule, val isNew: Boolean) : Open
    data object Add : Open
    data object Settings : Open
    data object Silence : Open
}

private data class Undo(val text: String, val action: () -> Unit, val id: Long = System.nanoTime())

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    val rules by Store.rules.collectAsState()
    val settings by Store.settings.collectAsState()
    val connected by Store.listenerConnected.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val tl = remember { TimelineState(now) }
    var open by remember { mutableStateOf<Open?>(null) }
    var undo by remember { mutableStateOf<Undo?>(null) }

    // Relógio: atualiza a cada 20 s; ao voltar para o app, abre sempre na hora real.
    var resumes by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumes++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(resumes) {
        now = System.currentTimeMillis()
        tl.goNow(now)
        Store.cleanupExpired(now)
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
            tl.tick(now)
        }
    }
    val perms = remember(resumes, now / 60_000) { readPerms(ctx) }

    // O aviso com "Desfazer" some sozinho em 7 s.
    LaunchedEffect(undo?.id) { if (undo != null) { delay(7_000); undo = null } }
    fun showUndo(text: String, action: () -> Unit) { undo = Undo(text, action) }

    fun fixPerm(key: String) = when (key) {
        "listener" -> openListenerSettings(ctx)
        "rebind" -> rebindListener(ctx)
        "notif" -> openAppSettings(ctx)
        "full" -> openFullScreenSettings(ctx)
        else -> openBatterySettings(ctx)
    }

    HomeScreen(
        tl = tl,
        now = now,
        rules = rules,
        settings = settings,
        perms = perms,
        connected = connected,
        undo = undo?.let { u -> { UndoBar(u.text) { u.action(); undo = null } } },
        onOpen = { open = Open.Contact(it, false) },
        onAdd = { open = Open.Add },
        onSettings = { open = Open.Settings },
        onSilence = { open = Open.Silence },
        onResume = { Store.setSettings { it.copy(pausedUntil = 0) }; tl.goNow(System.currentTimeMillis()) },
        onEnable = { Store.setSettings { it.copy(enabled = true) } },
        onFixPerm = ::fixPerm,
    )

    when (val o = open) {
        is Open.Contact -> ContactSheet(
            original = o.rule,
            isNew = o.isNew,
            bandFrom = tl.base,
            onSave = { d ->
                // O leitor pode ter aprendido identificadores enquanto a folha estava aberta.
                val cur = Store.rule(d.id)
                Store.upsert(d.copy(waIds = d.waIds + (cur?.waIds ?: emptySet())))
                open = null
            },
            onDiscard = { d ->
                open = null
                if (o.isNew || d != o.rule) showUndo("Mudanças descartadas") { Store.upsert(d) }
            },
            onRemove = {
                val before = Store.rule(o.rule.id) ?: o.rule
                Store.remove(o.rule.id)
                open = null
                showUndo("${before.name} saiu da lista") { Store.upsert(before) }
            },
        )
        Open.Add -> AddSheet(
            rules = rules,
            settings = settings,
            onClose = { open = null },
            onPick = { r, isNew -> open = Open.Contact(r, isNew) },
        )
        Open.Settings -> SettingsSheet(settings, perms, onClose = { open = null }, onFixPerm = ::fixPerm)
        Open.Silence -> SilenceSheet(
            onClose = { open = null },
            onConfirm = { until ->
                Store.setSettings { it.copy(pausedUntil = until) }
                open = null
                tl.goNow(System.currentTimeMillis())
            },
        )
        null -> {}
    }
}

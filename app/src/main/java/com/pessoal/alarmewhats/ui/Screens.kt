package com.pessoal.alarmewhats.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.AlarmInfo
import com.pessoal.alarmewhats.AlarmPlayer
import com.pessoal.alarmewhats.Matcher
import com.pessoal.alarmewhats.Rule
import com.pessoal.alarmewhats.Schedule
import com.pessoal.alarmewhats.Store
import com.pessoal.alarmewhats.WaListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------- Permissões ----------

data class PermState(val listener: Boolean, val notif: Boolean, val battery: Boolean, val fullScreen: Boolean)

fun readPerms(ctx: Context): PermState {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val pm = ctx.getSystemService(PowerManager::class.java)
    return PermState(
        listener = nm.isNotificationListenerAccessGranted(ComponentName(ctx, WaListener::class.java)),
        notif = Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        battery = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        fullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
    )
}

fun openListenerSettings(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
fun openAppSettings(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
fun openBatterySettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Exception) {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}
fun openFullScreenSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Exception) {
        openAppSettings(ctx)
    }
}
fun rebindListener(ctx: Context) {
    try { NotificationListenerService.requestRebind(ComponentName(ctx, WaListener::class.java)) } catch (_: Exception) {}
}

// ---------- Barra flutuante ----------

@Composable
fun FloatingNav(tab: Int, modifier: Modifier = Modifier, onTab: (Int) -> Unit) {
    val items = listOf(Icons.Rounded.Home to "Início", Icons.Rounded.Group to "Contatos", Icons.Rounded.Settings to "Ajustes")
    Row(
        modifier
            .shadow(16.dp, RoundedCornerShape(32.dp))
            .clip(RoundedCornerShape(32.dp))
            .background(C.raised)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == tab
            Row(
                Modifier
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (on) C.accentDim else C.raised)
                    .clickable { onTab(i) }
                    .padding(horizontal = if (on) 18.dp else 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, label, tint = if (on) C.avatarFg else C.muted, modifier = Modifier.size(22.dp))
                if (on) {
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = C.avatarFg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ---------- Linha de contato ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContactRow(r: Rule, onClick: () -> Unit) {
    val now = System.currentTimeMillis()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(r.name, r.photoUri, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.name, fontSize = 15.sp, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    !r.enabled -> Tag("desligado", false)
                    r.silencedUntil > now -> Tag("silenciado até ${Schedule.whenText(r.silencedUntil)}", false)
                    else -> Tag(Schedule.describe(r), Schedule.isActive(r, now))
                }
                if (r.mode == com.pessoal.alarmewhats.Mode.ONCE) Tag("uma vez", false)
                if (r.insist) Tag("insistir ${r.insistCount}×")
                r.soundName?.let { Tag(it, false) }
            }
        }
        Spacer(Modifier.width(8.dp))
        AccentSwitch(r.enabled) { on -> Store.update(r.id) { it.copy(enabled = on) } }
    }
}

// ---------- Início ----------

@Composable
fun HomeScreen(perms: PermState, onOpen: (String) -> Unit, onPick: () -> Unit, onPause: () -> Unit) {
    val ctx = LocalContext.current
    val rules by Store.rules.collectAsState()
    val s by Store.settings.collectAsState()
    val connected by Store.listenerConnected.collectAsState()
    val now = System.currentTimeMillis()
    val paused = s.pausedUntil > now

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Alarme", fontSize = 30.sp, fontWeight = FontWeight.Bold)

        if (!perms.listener) {
            Banner("O app não está recebendo as notificações do WhatsApp", "Religar", true, Icons.Rounded.Warning) { openListenerSettings(ctx) }
        } else if (!connected) {
            Banner("Reconectando ao leitor de notificações…", "Tentar", false, Icons.Rounded.Sync) { rebindListener(ctx) }
        }
        if (perms.listener && (!perms.notif || !perms.fullScreen || !perms.battery)) {
            Banner("Falta liberar permissões para o alarme funcionar sempre", "Ver", false, Icons.Rounded.Shield) {
                when {
                    !perms.notif -> openAppSettings(ctx)
                    !perms.fullScreen -> openFullScreenSettings(ctx)
                    else -> openBatterySettings(ctx)
                }
            }
        }

        // Status
        AppCard(color = C.accentBg, border = C.accentDim) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionLabel("Status")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when {
                            !s.enabled -> "Desligado"
                            paused -> "Pausado até ${Schedule.whenText(s.pausedUntil)}"
                            else -> "Vigiando ${rules.count { it.enabled }} contato${if (rules.count { it.enabled } == 1) "" else "s"}"
                        },
                        fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        color = if (s.enabled && !paused) C.accent else C.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (perms.listener && connected) "Funcionando · religa sozinho depois de reiniciar" else "Verifique os avisos acima",
                        fontSize = 12.sp, color = C.muted,
                    )
                }
                AccentSwitch(s.enabled) { on -> Store.setSettings { it.copy(enabled = on) } }
            }
            Spacer(Modifier.height(14.dp))
            if (paused) {
                OutlineButton("Retomar agora") { Store.setSettings { it.copy(pausedUntil = 0) } }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Pause, null, tint = C.muted, modifier = Modifier.size(18.dp))
                    ChoiceChip("1 h", false) { Store.setSettings { it.copy(pausedUntil = System.currentTimeMillis() + 3_600_000L) } }
                    ChoiceChip("8 h", false) { Store.setSettings { it.copy(pausedUntil = System.currentTimeMillis() + 8 * 3_600_000L) } }
                    ChoiceChip("Mais…", false, onClick = onPause)
                }
            }
        }

        // Contatos
        AppCard {
            SectionLabel("Contatos")
            Spacer(Modifier.height(6.dp))
            if (rules.isEmpty()) {
                Text("Nenhum contato ainda. Escolha quem pode te acordar.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 8.dp))
            }
            rules.forEach { r -> ContactRow(r) { onOpen(r.id) } }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onPick)
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar("", null, 44.dp, dashed = true)
                Spacer(Modifier.width(12.dp))
                Text("Escolher na agenda", color = C.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

// ---------- Contatos ----------

@Composable
fun ContactsScreen(onOpen: (String) -> Unit, onPick: () -> Unit) {
    val rules by Store.rules.collectAsState()
    val s by Store.settings.collectAsState()
    val recents = s.recent.filter { name -> rules.none { Matcher.matches(it, listOf(name), emptyList()) } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Contatos", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        PrimaryButton("Escolher na agenda", icon = Icons.Rounded.PersonAdd, onClick = onPick)
        if (rules.isNotEmpty()) AppCard {
            SectionLabel("Na lista")
            Spacer(Modifier.height(6.dp))
            rules.forEach { r -> ContactRow(r) { onOpen(r.id) } }
        }
        if (recents.isNotEmpty()) AppCard {
            SectionLabel("Escreveram recentemente no WhatsApp")
            Spacer(Modifier.height(6.dp))
            recents.forEach { name ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name, null, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        val r = Rule(name = name)
                        Store.upsert(r)
                        onOpen(r.id)
                    }) { Icon(Icons.Rounded.AddCircle, "Adicionar", tint = C.accent) }
                }
            }
        }
    }
}

// ---------- Ajustes ----------

@Composable
fun SettingsScreen(perms: PermState) {
    val ctx = LocalContext.current
    val s by Store.settings.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        AppCard {
            SectionLabel("Permissões")
            Spacer(Modifier.height(4.dp))
            PermRow("Acesso às notificações", perms.listener) { openListenerSettings(ctx) }
            if (Build.VERSION.SDK_INT >= 33) PermRow("Mostrar notificações", perms.notif) { openAppSettings(ctx) }
            PermRow("Sem restrição de bateria", perms.battery) { openBatterySettings(ctx) }
            if (Build.VERSION.SDK_INT >= 34) PermRow("Tela cheia sobre o bloqueio", perms.fullScreen) { openFullScreenSettings(ctx) }
        }
        AppCard {
            SectionLabel("Alarme")
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ignorar mensagens em grupos", fontSize = 15.sp)
                    Text("Só conversas individuais disparam", fontSize = 12.sp, color = C.muted)
                }
                AccentSwitch(s.ignoreGroups) { on -> Store.setSettings { it.copy(ignoreGroups = on) } }
            }
            Text("Para sozinho depois de", fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5, 10).forEach { m ->
                    ChoiceChip("$m min", s.autoStopMin == m, Modifier.weight(1f)) { Store.setSettings { it.copy(autoStopMin = m) } }
                }
            }
        }
        PrimaryButton("Testar alarme agora", color = C.field, textColor = C.text, icon = Icons.Rounded.NotificationsActive) {
            AlarmPlayer.start(ctx, AlarmInfo(ruleId = "", name = "Teste", messages = listOf("Esta é uma mensagem de teste")))
        }
        Text(
            "Instalou pelo APK e o Android mostrou “Configuração restrita”? Vá em Configurações > Apps > Alarme Whats > ⋮ > Permitir configurações restritas.",
            fontSize = 12.sp, color = C.muted,
        )
        Text("Versão 2.0", fontSize = 12.sp, color = C.muted)
    }
}

@Composable
private fun PermRow(label: String, ok: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null,
            tint = if (ok) C.accent else C.danger, modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (!ok) TextButton(onClick = onFix) { Text("Liberar", color = C.accent, fontWeight = FontWeight.SemiBold) }
    }
}

// ---------- Escolher na agenda ----------

data class AgendaContact(val name: String, val phone: String, val photoUri: String?)

private fun loadAgenda(ctx: Context): List<AgendaContact> {
    val out = mutableListOf<AgendaContact>()
    val cols = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
    )
    ctx.contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
    )?.use { c ->
        while (c.moveToNext()) {
            val name = c.getString(0) ?: continue
            out.add(AgendaContact(name, c.getString(1).orEmpty(), c.getString(2)))
        }
    }
    return out.distinctBy { it.name }
}

@Composable
fun PickerScreen(onBack: () -> Unit, onPicked: (String) -> Unit) {
    val ctx = LocalContext.current
    val rules by Store.rules.collectAsState()
    val recentAll by Store.settings.collectAsState()
    var granted by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var all by remember { mutableStateOf<List<AgendaContact>?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(granted) {
        if (!granted) ask.launch(Manifest.permission.READ_CONTACTS)
        else all = withContext(Dispatchers.IO) { runCatching { loadAgenda(ctx) }.getOrDefault(emptyList()) }
    }

    fun existing(name: String, phone: String?) =
        rules.firstOrNull { Matcher.matches(it, listOf(name), listOfNotNull(phone)) }

    val q = Matcher.norm(query)
    val list = all.orEmpty().filter { q.isEmpty() || Matcher.norm(it.name).contains(q) || (q.any { ch -> ch.isDigit() } && Matcher.digits(it.phone).contains(Matcher.digits(query))) }
    val recents = recentAll.recent.filter { q.isEmpty() || Matcher.norm(it).contains(q) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Voltar") }
            Text("Escolher contato", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar nome ou número") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))

        if (!granted) {
            Column(Modifier.padding(20.dp)) {
                Text("Para buscar na agenda, o app precisa ver seus contatos. Eles não saem do celular.", color = C.muted)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Permitir acesso aos contatos") { ask.launch(Manifest.permission.READ_CONTACTS) }
            }
        }

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            if (recents.isNotEmpty()) {
                item { SectionLabel("Escreveram recentemente no WhatsApp"); Spacer(Modifier.height(4.dp)) }
                items(recents, key = { "r-$it" }) { name ->
                    val ex = existing(name, null)
                    PickRow(name, null, null, ex != null) {
                        if (ex != null) onPicked(ex.id) else { val r = Rule(name = name); Store.upsert(r); onPicked(r.id) }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            if (granted) {
                item { SectionLabel("Da agenda"); Spacer(Modifier.height(4.dp)) }
                if (all == null) item { CircularProgressIndicator(Modifier.padding(16.dp), color = C.accent) }
                items(list, key = { "a-${it.name}" }) { c ->
                    val ex = existing(c.name, c.phone)
                    PickRow(c.name, c.phone, c.photoUri, ex != null) {
                        if (ex != null) onPicked(ex.id)
                        else {
                            val r = Rule(name = c.name, phone = c.phone.ifBlank { null }, photoUri = c.photoUri)
                            Store.upsert(r); onPicked(r.id)
                        }
                    }
                }
                if (query.isNotBlank() && list.isEmpty() && all != null) item {
                    Text("Ninguém com “$query” na agenda.", color = C.muted, modifier = Modifier.padding(vertical = 12.dp))
                    TextButton(onClick = { val r = Rule(name = query.trim()); Store.upsert(r); onPicked(r.id) }) {
                        Text("Adicionar “${query.trim()}” mesmo assim", color = C.accent)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun PickRow(name: String, phone: String?, photo: String?, inList: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, photo, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.sp, maxLines = 1)
            val sub = listOfNotNull(phone?.takeIf { it.isNotBlank() }, if (inList) "já na lista" else null).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = C.muted, maxLines = 1)
        }
        Icon(
            if (inList) Icons.Rounded.Check else Icons.Rounded.AddCircleOutline, null,
            tint = C.accent, modifier = Modifier.size(24.dp),
        )
    }
}

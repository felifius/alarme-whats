package com.pessoal.alarmewhats.ui

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.AlarmInfo
import com.pessoal.alarmewhats.AlarmPlayer
import com.pessoal.alarmewhats.Matcher
import com.pessoal.alarmewhats.Mode
import com.pessoal.alarmewhats.Rule
import com.pessoal.alarmewhats.Schedule
import com.pessoal.alarmewhats.Settings
import com.pessoal.alarmewhats.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private const val HOUR = 3_600_000L

/** Folha escura que sobe de baixo. Tocar fora, arrastar para baixo ou voltar chama [onDismiss]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSheet(onDismiss: () -> Unit, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.sheet,
        contentColor = C.ink,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = C.line) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp),
            content = content,
        )
    }
}

@Composable
private fun SheetHeader(left: String?, right: String?, onLeft: () -> Unit = {}, onRight: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (left != null) TextAction(left, bold = false, onClick = onLeft)
        Spacer(Modifier.weight(1f))
        if (right != null) TextAction(right, onClick = onRight)
    }
}

@Composable
private fun SheetTitle(text: String, size: Int = 38) {
    Text(
        text, style = Display, fontSize = size.sp, lineHeight = (size * 1.08f).sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) = Text(text, fontSize = 15.sp, color = C.ink3, modifier = modifier)

// ---------- Contato ----------

/**
 * Edita um rascunho. Só "Concluído" grava; Cancelar, voltar ou tocar fora entregam o rascunho
 * para [onDiscard], que mostra "Desfazer".
 */
@Composable
fun ContactSheet(
    original: Rule,
    isNew: Boolean,
    bandFrom: Long,
    onSave: (Rule) -> Unit,
    onDiscard: (Rule) -> Unit,
    onRemove: () -> Unit,
) {
    var d by remember(original.id) { mutableStateOf(original) }
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val name = uri?.let { runCatching { RingtoneManager.getRingtone(ctx, it)?.getTitle(ctx) }.getOrNull() }
            d = d.copy(soundUri = uri?.toString(), soundName = name)
        }
    }
    fun pickTime(initial: Int, onPicked: (Int) -> Unit) =
        TimePickerDialog(ctx, { _, h, m -> onPicked(h * 60 + m) }, initial / 60, initial % 60, true).show()

    AppSheet(onDismiss = { onDiscard(d) }) {
        SheetHeader("Cancelar", "Concluído", onLeft = { onDiscard(d) }, onRight = { onSave(d) })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(d.name, d.photoUri, 52.dp)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.weight(1f)) { SheetTitle(d.name, if (d.name.length > 16) 30 else 38) }
        }
        Note(
            when {
                !d.enabled -> "Não pode te acordar"
                d.mode == Mode.ALWAYS -> "Pode te acordar a qualquer hora"
                d.mode == Mode.ONCE -> "Pode te acordar das ${Schedule.hm(d.startMin)} às ${Schedule.hm(d.endMin)}, só ${Schedule.dayLabel(d.onceDay, now)}"
                else -> "Pode te acordar das ${Schedule.hm(d.startMin)} às ${Schedule.hm(d.endMin)}, ${Schedule.daysText(d.days)}"
            } + if (d.enabled && d.insist) ", se insistir" else "",
        )

        // Prévia na mesma faixa de 12 h da tela principal
        Spacer(Modifier.height(16.dp))
        Box(Modifier.clearAndSetSemantics { }) {
            RuleBar(d, bandFrom, bandFrom + 12 * HOUR, if (d.enabled) BarLook.On else BarLook.Off, track = C.ctl, height = 18.dp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Schedule.clock(bandFrom), fontSize = 13.sp, color = C.ink3)
            Text(Schedule.clock(bandFrom + 12 * HOUR), fontSize = 13.sp, color = C.ink3)
        }

        Spacer(Modifier.height(16.dp))
        Segmented(
            listOf(Mode.ALWAYS to "Sempre", Mode.RECURRING to "Horário", Mode.ONCE to "Uma vez"),
            d.mode, Modifier.fillMaxWidth(), track = C.ctl,
        ) { d = d.copy(mode = it) }

        if (d.mode != Mode.ALWAYS) {
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ClockDial(d.startMin, d.endMin, onChange = { s, e -> d = d.copy(startMin = s, endMin = e) })
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeField("Das", d.startMin, Modifier.weight(1f)) { pickTime(d.startMin) { m -> d = d.copy(startMin = m) } }
                TimeField("Até", d.endMin, Modifier.weight(1f)) { pickTime(d.endMin) { m -> d = d.copy(endMin = m) } }
            }
        }

        if (d.mode == Mode.ONCE) {
            Spacer(Modifier.height(8.dp))
            SheetRow(
                Modifier.clickable(role = Role.Button, onClickLabel = "Escolher o dia") {
                    val day = LocalDate.ofEpochDay(d.onceDay)
                    DatePickerDialog(ctx, { _, y, mo, dd ->
                        d = d.copy(onceDay = LocalDate.of(y, mo + 1, dd).toEpochDay())
                    }, day.year, day.monthValue - 1, day.dayOfMonth).apply {
                        datePicker.minDate = System.currentTimeMillis() - 1000
                    }.show()
                },
            ) {
                Text("Dia", fontSize = 17.sp, modifier = Modifier.weight(1f))
                Text(Schedule.dayLabel(d.onceDay, now).replaceFirstChar { it.uppercase() }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (d.mode == Mode.RECURRING) {
            Spacer(Modifier.height(14.dp))
            val names = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                names.forEachIndexed { i, full ->
                    val day = i + 1
                    val on = day in d.days
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) C.ink else C.ctl)
                            .semantics { contentDescription = full }
                            .toggleable(value = on, role = Role.Checkbox) {
                                d = d.copy(days = if (on) d.days - day else d.days + day)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(full.take(1), color = if (on) C.onInk else C.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
            Text(
                "A janela começa nos dias marcados. Ex.: sexta 22h até sábado 7h.",
                fontSize = 14.sp, color = C.ink3, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp),
            )
        }

        Spacer(Modifier.height(8.dp))
        SwitchRow("Pode tocar", checked = d.enabled, divider = false) { d = d.copy(enabled = it) }
        SwitchRow(
            "Só se insistir",
            if (d.insist) "${d.insistCount} mensagens em ${d.insistWindowMin} minutos" else "Toca já na primeira mensagem",
            d.insist,
        ) { d = d.copy(insist = it) }
        if (d.insist) {
            Stepper("Mensagens", "mensagem", d.insistCount, 2..10) { d = d.copy(insistCount = it) }
            Stepper("Em até (minutos)", "minuto", d.insistWindowMin, 1..30) { d = d.copy(insistWindowMin = it) }
        }
        if (d.silencedUntil > now) {
            SheetRow {
                Text("Em silêncio até ${Schedule.whenText(d.silencedUntil, now)}", fontSize = 17.sp, modifier = Modifier.weight(1f))
                TextAction("Voltar a tocar") { d = d.copy(silencedUntil = 0) }
            }
        }
        SheetRow(
            Modifier.clickable(role = Role.Button, onClickLabel = "Escolher som") {
                soundPicker.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Som para ${d.name}")
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, d.soundUri?.let { Uri.parse(it) })
                )
            },
        ) {
            Column(Modifier.weight(1f)) {
                Text("Som", fontSize = 17.sp)
                Text("O volume sobe aos poucos em 30 s", fontSize = 14.sp, color = C.ink3)
            }
            Text(d.soundName ?: "Padrão de alarme", fontSize = 15.sp, color = C.ink3, textAlign = TextAlign.End)
        }
        SheetRow(
            Modifier.clickable(role = Role.Button) {
                AlarmPlayer.start(
                    ctx,
                    AlarmInfo(ruleId = d.id, name = d.name, photoUri = d.photoUri, messages = listOf("Esta é uma mensagem de teste"), soundUri = d.soundUri),
                )
            },
        ) { Text("Testar alarme", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        if (!isNew) {
            SheetRow(Modifier.clickable(role = Role.Button, onClick = onRemove)) {
                Text("Remover ${d.name}", fontSize = 17.sp, color = C.bad)
            }
        }
    }
}

@Composable
private fun TimeField(label: String, min: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(C.ctl)
            .clickable(role = Role.Button, onClickLabel = "Mudar horário", onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, fontSize = 13.sp, color = C.ink3)
        Text(Schedule.hm(min), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Stepper(label: String, unit: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 16.sp, color = C.ink3, modifier = Modifier.weight(1f))
        StepButton("−", "Menos um $unit", value > range.first) { onChange(value - 1) }
        Text("$value", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(48.dp))
        StepButton("+", "Mais um $unit", value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(sign: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(C.ctl)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Text(sign, fontSize = 22.sp, color = if (enabled) C.ink else C.off, modifier = Modifier.clearAndSetSemantics { }) }
}

// ---------- Adicionar ----------

/** Contatos do WhatsApp: conversas recentes primeiro, depois todos com WhatsApp. */
@Composable
fun AddSheet(rules: List<Rule>, settings: Settings, onClose: () -> Unit, onPick: (Rule, Boolean) -> Unit) {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var all by remember { mutableStateOf<List<WaContact>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(granted) {
        if (granted) all = withContext(Dispatchers.IO) { runCatching { loadWhatsAppContacts(ctx) }.getOrDefault(emptyList()) }
    }

    fun existing(name: String, ids: List<String>) = rules.firstOrNull { Matcher.matches(it, listOf(name), ids) }
    fun pick(draft: Rule, ids: List<String>) {
        val ex = existing(draft.name, ids)
        if (ex != null) onPick(ex.copy(waIds = ex.waIds + ids), false) else onPick(draft, true)
    }

    val q = Matcher.norm(query)
    val qDigits = Matcher.digits(query)
    fun hit(name: String, ids: List<String>) =
        q.isEmpty() || Matcher.norm(name).contains(q) ||
            (qDigits.length >= 3 && ids.any { Matcher.digits(it.substringBefore('@')).contains(qDigits) })
    val recents = settings.recent.filter { hit(it.name, it.ids) }
    val recentIds = settings.recent.flatMap { it.ids }.toSet()
    val list = all.orEmpty().filter { it.jid !in recentIds && hit(it.name, listOf(it.jid)) }

    AppSheet(onDismiss = onClose, scroll = false) {
        SheetHeader(null, "Fechar", onRight = onClose)
        SheetTitle("Quem mais pode te acordar?", 32)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Buscar nome ou número") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.ink3) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = C.ink, unfocusedBorderColor = C.line,
                focusedContainerColor = C.ctl, unfocusedContainerColor = C.ctl, cursorColor = C.ink,
                focusedTextColor = C.ink, unfocusedTextColor = C.ink,
                focusedLabelColor = C.ink3, unfocusedLabelColor = C.ink3,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            if (recents.isNotEmpty()) {
                item { Group("Escreveram no WhatsApp há pouco", "Nome exatamente como aparece no WhatsApp") }
                items(recents, key = { "r-${it.name}" }) { rc ->
                    val phone = rc.ids.firstNotNullOfOrNull { Matcher.phoneOf(it) }
                    PickRow(rc.name, phone?.let { "+$it" }, null, existing(rc.name, rc.ids) != null) { pick(ruleFromRecent(rc), rc.ids) }
                }
            }
            if (!granted) {
                item {
                    Spacer(Modifier.height(16.dp))
                    Note("Para listar todos os seus contatos que têm WhatsApp, o app precisa ler os contatos do celular. Nada sai do aparelho.")
                    Spacer(Modifier.height(10.dp))
                    InkButton("Permitir acesso aos contatos") { ask.launch(Manifest.permission.READ_CONTACTS) }
                }
            } else {
                item { Group("Todos com WhatsApp", null) }
                if (all == null) item { CircularProgressIndicator(Modifier.padding(16.dp), color = C.ink) }
                items(list, key = { "w-${it.jid}" }) { c ->
                    PickRow(c.name, Matcher.phoneOf(c.jid)?.let { "+$it" }, c.photoUri, existing(c.name, listOf(c.jid)) != null) {
                        pick(ruleFromWa(c), listOf(c.jid))
                    }
                }
                if (all?.isEmpty() == true) item {
                    Note(
                        "O WhatsApp não compartilhou a lista de contatos neste celular. Peça para a pessoa mandar uma mensagem: ela aparece em “Escreveram no WhatsApp há pouco”.",
                        Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            if (query.isNotBlank() && recents.isEmpty() && list.isEmpty() && all != null) item {
                Note("Ninguém com “$query”.", Modifier.padding(top = 12.dp))
                TextAction("Adicionar “${query.trim()}” pelo nome") { onPick(Rule(name = query.trim()), true) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun Group(title: String, sub: String?) {
    Column(Modifier.padding(top = 18.dp, bottom = 4.dp).semantics(mergeDescendants = true) { heading() }) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (sub != null) Text(sub, fontSize = 14.sp, color = C.ink3)
    }
}

@Composable
private fun PickRow(name: String, phone: String?, photo: String?, inList: Boolean, onClick: () -> Unit) {
    SheetRow(Modifier.clickable(role = Role.Button, onClickLabel = if (inList) "Abrir" else "Adicionar", onClick = onClick)) {
        Avatar(name, photo, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 17.sp, maxLines = 1)
            if (phone != null) Text(phone, fontSize = 14.sp, color = C.ink3, maxLines = 1)
        }
        Text(if (inList) "Na lista" else "Adicionar", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (inList) C.ink3 else C.ink)
    }
}

// ---------- Ajustes ----------

@Composable
fun SettingsSheet(settings: Settings, perms: PermState, onClose: () -> Unit, onFixPerm: (String) -> Unit) {
    val ctx = LocalContext.current
    AppSheet(onDismiss = onClose) {
        SheetHeader(null, "Fechar", onRight = onClose)
        SheetTitle("Ajustes")
        Spacer(Modifier.height(8.dp))
        SwitchRow("Alarme ligado", "Desligado, nenhuma mensagem toca", settings.enabled, divider = false) { on ->
            Store.setSettings { it.copy(enabled = on) }
        }
        SwitchRow("Ignorar grupos", "Só conversas individuais tocam", settings.ignoreGroups) { on ->
            Store.setSettings { it.copy(ignoreGroups = on) }
        }
        Text("Parar sozinho depois de", fontSize = 17.sp, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
        Segmented(listOf(1 to "1 min", 3 to "3 min", 5 to "5 min", 10 to "10 min"), settings.autoStopMin, Modifier.fillMaxWidth(), track = C.ctl) { m ->
            Store.setSettings { it.copy(autoStopMin = m) }
        }

        Text("Permissões do Android", fontSize = 17.sp, modifier = Modifier.padding(top = 20.dp, bottom = 2.dp).semantics { heading() })
        val missing = buildList {
            if (!perms.listener) add("Ler as notificações do WhatsApp" to "listener")
            if (!perms.notif) add("Mostrar notificações" to "notif")
            if (!perms.battery) add("Sem restrição de bateria" to "battery")
            if (!perms.fullScreen) add("Tela cheia sobre o bloqueio" to "full")
        }
        if (missing.isEmpty()) Note("Tudo liberado: notificações, bateria e tela cheia.")
        missing.forEachIndexed { i, (label, key) ->
            SheetRow(divider = i > 0) {
                Text(label, fontSize = 16.sp, color = C.bad, modifier = Modifier.weight(1f))
                TextAction("Liberar") { onFixPerm(key) }
            }
        }

        Spacer(Modifier.height(10.dp))
        SheetRow(Modifier.clickable(role = Role.Button) { AlarmPlayer.start(ctx, AlarmInfo(ruleId = "", name = "Teste", messages = listOf("Esta é uma mensagem de teste"))) }) {
            Text("Testar alarme", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Note(
            "Instalou pelo APK e o Android mostrou “Configuração restrita”? Vá em Configurações > Apps > Alarme Whats > ⋮ > Permitir configurações restritas.",
            Modifier.padding(top = 10.dp),
        )
        Note("Versão 4.0", Modifier.padding(top = 8.dp))
    }
}

// ---------- Silenciar ----------

@Composable
fun SilenceSheet(onClose: () -> Unit, onConfirm: (Long) -> Unit) {
    val now = System.currentTimeMillis()
    val next7 = LocalDateTime.now().toLocalDate().plusDays(if (LocalDateTime.now().hour < 7) 0 else 1)
        .atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val options = listOf(
        "Até ${Schedule.whenText(next7, now)}" to next7,
        "30 minutos" to now + 30 * 60_000L,
        "1 hora" to now + HOUR,
        "8 horas" to now + 8 * HOUR,
    )
    var sel by remember { mutableIntStateOf(0) }
    AppSheet(onDismiss = onClose) {
        SheetHeader("Cancelar", null, onLeft = onClose)
        SheetTitle("Silenciar todos até…", 34)
        Note("As mensagens continuam chegando no WhatsApp. Só o alarme não toca.")
        Spacer(Modifier.height(16.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, (label, _) ->
                val on = sel == i
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) C.ctl else Color.Transparent)
                        .selectable(selected = on, role = Role.RadioButton) { sel = i }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontSize = 17.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (on) Text("✓", fontSize = 17.sp, modifier = Modifier.clearAndSetSemantics { })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        InkButton("Silenciar até ${Schedule.whenText(options[sel].second, now)}") { onConfirm(options[sel].second) }
    }
}

package com.pessoal.alarmewhats.ui

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.Mode
import com.pessoal.alarmewhats.Schedule
import com.pessoal.alarmewhats.Store
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Folha que sobe ao tocar num contato: modo, relógio, das/até, dias, insistir e som. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactSheet(ruleId: String, onDismiss: () -> Unit) {
    val rules by Store.rules.collectAsState()
    val r = rules.firstOrNull { it.id == ruleId }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ctx = LocalContext.current

    if (r == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    fun edit(f: (com.pessoal.alarmewhats.Rule) -> com.pessoal.alarmewhats.Rule) = Store.update(ruleId, f)

    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = res.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val name = uri?.let { runCatching { RingtoneManager.getRingtone(ctx, it)?.getTitle(ctx) }.getOrNull() }
            edit { it.copy(soundUri = uri?.toString(), soundName = name) }
        }
    }

    fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(ctx, { _, h, m -> onPicked(h * 60 + m) }, initial / 60, initial % 60, true).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = C.card,
        dragHandle = { BottomSheetDefaults.DragHandle(color = C.cardBorder) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            // Cabeçalho
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.name, r.photoUri, 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (Schedule.isActive(r)) "pode tocar agora" else "fora do horário agora",
                        fontSize = 12.sp, color = if (Schedule.isActive(r)) C.green else C.muted,
                    )
                }
                AccentSwitch(r.enabled) { on -> edit { it.copy(enabled = on) } }
            }
            if (r.silencedUntil > System.currentTimeMillis()) {
                Spacer(Modifier.height(12.dp))
                Banner("Silenciado até ${Schedule.whenText(r.silencedUntil)}", "Reativar", false, Icons.Rounded.NotificationsOff) {
                    edit { it.copy(silencedUntil = 0) }
                }
            }

            Spacer(Modifier.height(16.dp))
            Segmented(
                listOf("Sempre" to Icons.Rounded.AllInclusive, "Recorrente" to Icons.Rounded.Repeat, "Só uma vez" to Icons.Rounded.Event),
                selected = r.mode.ordinal,
            ) { i -> edit { it.copy(mode = Mode.entries[i]) } }

            if (r.mode != Mode.ALWAYS) {
                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ClockDial(r.startMin, r.endMin, onChange = { s, e -> edit { it.copy(startMin = s, endMin = e) } })
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeField("Das", Icons.Rounded.Bedtime, r.startMin, Modifier.weight(1f)) {
                        pickTime(r.startMin) { m -> edit { it.copy(startMin = m) } }
                    }
                    TimeField("Até", Icons.Rounded.WbSunny, r.endMin, Modifier.weight(1f)) {
                        pickTime(r.endMin) { m -> edit { it.copy(endMin = m) } }
                    }
                }
            }

            if (r.mode == Mode.RECURRING) {
                Spacer(Modifier.height(16.dp))
                SectionLabel("Dias")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("S", "T", "Q", "Q", "S", "S", "D").forEachIndexed { i, l ->
                        val d = i + 1
                        val on = d in r.days
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (on) C.purple else C.raised)
                                .clickable { edit { it.copy(days = if (on) it.days - d else it.days + d) } },
                            contentAlignment = Alignment.Center,
                        ) { Text(l, color = if (on) C.onAccent else C.muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "A janela começa nos dias marcados. Ex.: sexta 22h → sábado 7h.",
                    fontSize = 11.sp, color = C.muted,
                )
            }

            if (r.mode == Mode.ONCE) {
                Spacer(Modifier.height(10.dp))
                OptionRow("Data", "a regra some depois que a janela termina", Icons.Rounded.Event) {
                    ChoiceChip(Schedule.dateText(r.onceDay), true) {
                        val d = LocalDate.ofEpochDay(r.onceDay)
                        DatePickerDialog(ctx, { _, y, mo, day ->
                            edit { it.copy(onceDay = LocalDate.of(y, mo + 1, day).toEpochDay()) }
                        }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
                            datePicker.minDate = System.currentTimeMillis() - 1000
                        }.show()
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = C.cardBorder)
            OptionRow(
                "Só se insistir",
                if (r.insist) "Toca a partir de ${r.insistCount} mensagens em ${r.insistWindowMin} min" else "Toca já na primeira mensagem",
                Icons.Rounded.Forum,
            ) { AccentSwitch(r.insist) { on -> edit { it.copy(insist = on) } } }
            if (r.insist) {
                Stepper("Mensagens", r.insistCount, 2..10) { v -> edit { it.copy(insistCount = v) } }
                Stepper("Em até (min)", r.insistWindowMin, 1..30) { v -> edit { it.copy(insistWindowMin = v) } }
            }
            HorizontalDivider(color = C.cardBorder)
            OptionRow(
                "Som",
                (r.soundName ?: "Padrão de alarme") + " · volume sobe em 30 s",
                Icons.Rounded.MusicNote,
                onClick = {
                    soundPicker.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Som para ${r.name}")
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, r.soundUri?.let { Uri.parse(it) })
                    )
                },
            ) { Icon(Icons.Rounded.ChevronRight, null, tint = C.muted) }

            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { Store.remove(r.id); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Delete, null, tint = C.danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remover contato", color = C.danger)
            }
        }
    }
}

@Composable
private fun Segmented(items: List<Pair<String, ImageVector>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(C.bg)
            .padding(4.dp),
    ) {
        items.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) C.accentDim else C.bg)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = if (on) C.avatarFg else C.muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(label, fontSize = 12.sp, color = if (on) C.avatarFg else C.muted, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun TimeField(label: String, icon: ImageVector, min: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(C.field)
            .border(1.dp, C.accentDim, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = C.muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(label.uppercase(), fontSize = 11.sp, color = C.muted, fontWeight = FontWeight.SemiBold)
        }
        Text(Schedule.hm(min), fontSize = 22.sp, color = C.cyan, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OptionRow(title: String, sub: String, icon: ImageVector, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(sub, fontSize = 12.sp, color = C.muted)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 36.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, color = C.muted, modifier = Modifier.weight(1f))
        FilledTonalIconButton(onClick = { if (value > range.first) onChange(value - 1) }) { Icon(Icons.Rounded.Remove, "Menos") }
        Text("$value", fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        FilledTonalIconButton(onClick = { if (value < range.last) onChange(value + 1) }) { Icon(Icons.Rounded.Add, "Mais") }
    }
}

/** Folha para pausar todos os alarmes por um tempo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PauseSheet(onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = System.currentTimeMillis()
    val tomorrow7 = LocalDateTime.now().toLocalDate().plusDays(
        if (LocalDateTime.now().hour < 7) 0 else 1
    ).atTime(7, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val options = listOf(
        "30 min" to now + 30 * 60_000L,
        "1 hora" to now + 60 * 60_000L,
        "8 horas" to now + 8 * 3_600_000L,
        "Até ${Schedule.whenText(tomorrow7)}" to tomorrow7,
    )
    var sel by remember { mutableIntStateOf(1) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = C.card, dragHandle = { BottomSheetDefaults.DragHandle(color = C.cardBorder) }) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("Pausar todos os alarmes", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("As notificações do WhatsApp continuam chegando normalmente.", fontSize = 13.sp, color = C.muted)
            Spacer(Modifier.height(16.dp))
            options.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEachIndexed { col, (label, _) ->
                        val i = row * 2 + col
                        ChoiceChip(label, sel == i, Modifier.weight(1f).heightIn(min = 48.dp)) { sel = i }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(6.dp))
            PrimaryButton("Pausar até ${Schedule.whenText(options[sel].second)}", icon = Icons.Rounded.Pause) {
                Store.setSettings { it.copy(pausedUntil = options[sel].second) }
                onDismiss()
            }
        }
    }
}

package com.pessoal.alarmewhats.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.Rule
import com.pessoal.alarmewhats.Schedule
import com.pessoal.alarmewhats.Settings
import kotlin.math.roundToInt

private const val SPAN_MIN = 720
private const val STEP_MIN = 10
private const val MIN_MS = 60_000L

/** Linha do tempo de 12 h. Segue o relógio ("Agora") até a pessoa arrastar. */
class TimelineState(now: Long) {
    var follow by mutableStateOf(true)
    var night by mutableStateOf(Schedule.isNight(now))
    var base by mutableLongStateOf(Schedule.bandStart(now, night))
    var x by mutableIntStateOf(offset(now))

    private fun offset(now: Long) = ((now - base) / MIN_MS).toInt().coerceIn(0, SPAN_MIN)

    val t: Long get() = base + x * MIN_MS

    fun goNow(now: Long) {
        follow = true
        night = Schedule.isNight(now)
        base = Schedule.bandStart(now, night)
        x = offset(now)
    }

    fun tick(now: Long) { if (follow) goNow(now) }

    fun setMode(n: Boolean, now: Long) {
        if (n == night) return
        night = n
        base = Schedule.bandStart(now, n)
        if (now in base until base + SPAN_MIN * MIN_MS) goNow(now) else follow = false
    }

    fun drag(min: Float) {
        follow = false
        x = ((min / STEP_MIN).roundToInt() * STEP_MIN).coerceIn(0, SPAN_MIN)
    }
}

@Composable
fun HomeScreen(
    tl: TimelineState,
    now: Long,
    rules: List<Rule>,
    settings: Settings,
    perms: PermState,
    connected: Boolean,
    undo: (@Composable () -> Unit)?,
    onOpen: (Rule) -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onSilence: () -> Unit,
    onResume: () -> Unit,
    onEnable: () -> Unit,
    onFixPerm: (String) -> Unit,
) {
    val t = tl.t
    val sky by animateColorAsState(C.sky(Schedule.minuteOfDay(t)), tween(300), label = "céu")
    val paused = now < settings.pausedUntil

    val phrase = when {
        !settings.enabled -> "Alarme desligado."
        t < settings.pausedUntil -> "Silêncio até ${Schedule.whenText(settings.pausedUntil, now)}."
        else -> Schedule.sentence(rules.filter { Schedule.canRing(it, t, settings) }.map { it.name })
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(sky)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Topo: Noite/Dia, adicionar, ajustes
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Segmented(listOf(true to "Noite", false to "Dia"), tl.night, Modifier.width(190.dp)) { tl.setMode(it, now) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onAdd) { Icon(Icons.Rounded.Add, "Adicionar pessoa", tint = C.ink) }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Tune, "Ajustes", tint = C.ink) }
            }

            // Avisos
            val warns = buildList {
                if (!perms.listener) add(Triple("O app não está recebendo as notificações do WhatsApp", "Religar", "listener"))
                else if (!connected) add(Triple("Reconectando ao leitor de notificações…", "Tentar", "rebind"))
                if (perms.listener && !perms.notif) add(Triple("Falta permitir as notificações do app", "Permitir", "notif"))
                if (perms.listener && !perms.fullScreen) add(Triple("O alarme não abre em tela cheia no bloqueio", "Liberar", "full"))
                if (perms.listener && !perms.battery) add(Triple("O Android pode fechar o app para poupar bateria", "Liberar", "battery"))
            }
            warns.forEach { (text, action, key) ->
                Spacer(Modifier.height(10.dp))
                WarnBar(text, action) { onFixPerm(key) }
            }

            // Quando + frase
            Column(Modifier.heightIn(min = 196.dp), verticalArrangement = Arrangement.Bottom) {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (tl.follow) "Agora" else Schedule.momentLabel(t, now), color = C.ink2, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (!tl.follow) TextAction("Voltar para agora") { tl.goNow(now) }
                }
                val size = when { phrase.length > 48 -> 36; phrase.length > 36 -> 41; else -> 46 }
                Text(
                    phrase,
                    style = Display,
                    fontSize = size.sp,
                    lineHeight = (size * 1.06f).sp,
                    color = C.ink,
                    modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(16.dp))

            if (rules.isEmpty()) {
                Text(
                    "Escolha de quem você quer ouvir o alarme. As outras mensagens continuam sem tocar.",
                    color = C.ink2, fontSize = 17.sp,
                )
            } else {
                Timeline(tl, now, rules, settings, sky, onOpen)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Rodapé fixo
        Column(Modifier.padding(top = 10.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            undo?.invoke()
            when {
                rules.isEmpty() -> InkButton("Adicionar pessoa", onClick = onAdd)
                !settings.enabled -> InkButton("Ligar o alarme", onClick = onEnable)
                paused -> InkButton("Voltar a tocar", onClick = onResume)
                else -> InkButton("Silenciar até…", onClick = onSilence)
            }
        }
    }
}

@Composable
private fun Timeline(tl: TimelineState, now: Long, rules: List<Rule>, settings: Settings, sky: Color, onOpen: (Rule) -> Unit) {
    val frac = tl.x / SPAN_MIN.toFloat()
    val t = tl.t
    val from = tl.base
    val to = tl.base + SPAN_MIN * MIN_MS
    Column(
        Modifier
            .fillMaxWidth()
            // Linha vertical do horário escolhido, atrás dos nomes e das barras.
            .drawBehind {
                val px = frac * size.width
                drawLine(C.ink.copy(alpha = 0.55f), Offset(px, 36.dp.toPx()), Offset(px, size.height), 2.dp.toPx())
            },
    ) {
        Scrubber(tl, now)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
            (0..3).forEach { k ->
                Text(
                    Schedule.clock(from + k * 240 * MIN_MS), color = C.ink2, fontSize = 13.sp,
                    modifier = Modifier.background(sky).padding(horizontal = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        rules.forEach { r -> PersonRow(r, t, now, from, to, settings, sky) { onOpen(r) } }
    }
}

/** Faixa de arrastar com o pino do horário. Para o leitor de tela é um controle deslizante. */
@Composable
private fun Scrubber(tl: TimelineState, now: Long) {
    val label = if (tl.follow) "Agora, ${Schedule.clock(tl.t)}" else Schedule.momentLabel(tl.t, now)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) { detectTapGestures { p -> tl.drag(p.x / size.width * SPAN_MIN) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { ch, _ ->
                    ch.consume()
                    tl.drag(ch.position.x / size.width * SPAN_MIN)
                }
            }
            .semantics {
                contentDescription = "Horário na linha do tempo"
                stateDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(tl.x.toFloat(), 0f..SPAN_MIN.toFloat(), SPAN_MIN / STEP_MIN - 1)
                setProgress { v -> tl.drag(v); true }
            },
    ) {
        Box(Modifier.fillMaxWidth().padding(top = 23.dp).height(2.dp).background(C.ink.copy(alpha = 0.3f)))
        val pinW = 68.dp
        val left = (maxWidth * (tl.x / SPAN_MIN.toFloat()) - pinW / 2).coerceIn(0.dp, maxWidth - pinW)
        Box(
            Modifier.offset(x = left, y = 5.dp).size(pinW, 38.dp).clip(RoundedCornerShape(19.dp)).background(C.ink),
            contentAlignment = Alignment.Center,
        ) { Text(Schedule.clock(tl.t), color = C.onInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonRow(r: Rule, t: Long, now: Long, from: Long, to: Long, settings: Settings, sky: Color, onClick: () -> Unit) {
    val ring = Schedule.canRing(r, t, settings)
    val text = Schedule.rowText(r, now)
    val at = Schedule.clock(t)
    val desc = "${r.name}. $text." + when {
        !r.enabled -> ""
        ring -> " Pode tocar às $at."
        else -> " Não toca às $at."
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Editar", onClick = onClick)
            .semantics { contentDescription = desc }
            .padding(vertical = 10.dp),
    ) {
        Column(Modifier.clearAndSetSemantics { }) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(r.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = C.ink, modifier = Modifier.background(sky).padding(end = 6.dp))
                Text(text, fontSize = 14.sp, color = C.ink2, textAlign = TextAlign.End, modifier = Modifier.background(sky).padding(start = 6.dp))
            }
            Spacer(Modifier.height(7.dp))
            RuleBar(r, from, to, if (!r.enabled) BarLook.Off else if (ring) BarLook.On else BarLook.Pale)
        }
    }
}

enum class BarLook { On, Pale, Off }

/** Barra com as janelas em que a pessoa pode tocar dentro de [from, to). */
@Composable
fun RuleBar(r: Rule, from: Long, to: Long, look: BarLook, track: Color = Color(0x42000000), height: Dp = 14.dp) {
    Canvas(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(track)) {
        val span = (to - from).toFloat()
        val rad = CornerRadius(size.height / 2, size.height / 2)
        Schedule.windows(r, from, to).forEach { (a, b) ->
            val x0 = (a.coerceAtLeast(from) - from) / span * size.width
            val x1 = (b.coerceAtMost(to) - from) / span * size.width
            when (look) {
                BarLook.Off -> {
                    val w = 2.dp.toPx()
                    drawRoundRect(
                        C.ink.copy(alpha = 0.6f), Offset(x0 + w / 2, w / 2), Size(x1 - x0 - w, size.height - w), rad,
                        style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                    )
                }
                else -> drawRoundRect(if (look == BarLook.On) C.ink else C.ink.copy(alpha = 0.42f), Offset(x0, 0f), Size(x1 - x0, size.height), rad)
            }
        }
    }
}

package com.pessoal.alarmewhats.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.Schedule
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DAY = 1440
private const val SNAP = 15

/**
 * Relógio de 24 h: a faixa colorida é o horário em que o alarme pode tocar.
 * Arraste a lua (início) ou o sol (fim). 0h fica em cima, 12h embaixo.
 */
@Composable
fun ClockDial(startMin: Int, endMin: Int, onChange: (Int, Int) -> Unit, size: Dp = 232.dp) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    val strokePx = with(density) { 24.dp.toPx() }
    val radius = sizePx / 2f - strokePx / 2f - with(density) { 4.dp.toPx() }
    val handlePx = with(density) { 30.dp.toPx() }

    val curStart by rememberUpdatedState(startMin)
    val curEnd by rememberUpdatedState(endMin)
    val change by rememberUpdatedState(onChange)
    var dragging by remember { mutableIntStateOf(0) } // 1 = início, 2 = fim

    fun angleOf(min: Int) = min.toFloat() / DAY * 2f * PI.toFloat() // 0 em cima, sentido horário
    fun pointOf(min: Int): Offset {
        val a = angleOf(min)
        return Offset(sizePx / 2f + radius * sin(a), sizePx / 2f - radius * cos(a))
    }
    fun minOf(p: Offset): Int {
        val dx = p.x - sizePx / 2f
        val dy = p.y - sizePx / 2f
        var a = atan2(dx, -dy).toDouble()
        if (a < 0) a += 2 * PI
        val m = (a / (2 * PI) * DAY).roundToInt()
        return ((m + SNAP / 2) / SNAP * SNAP) % DAY
    }
    fun circDist(a: Int, b: Int): Int { val d = abs(a - b) % DAY; return min(d, DAY - d) }

    Box(
        Modifier
            .size(size)
            // O arraste é só visual; pelo leitor de tela, os campos Das e Até fazem o mesmo.
            .clearAndSetSemantics { contentDescription = "Relógio: das ${Schedule.hm(startMin)} às ${Schedule.hm(endMin)}" }
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p ->
                            val m = minOf(p)
                            dragging = if (circDist(m, curStart) <= circDist(m, curEnd)) 1 else 2
                        },
                        onDragEnd = { dragging = 0 },
                        onDragCancel = { dragging = 0 },
                    ) { ch, _ ->
                        ch.consume()
                        val m = minOf(ch.position)
                        when (dragging) {
                            1 -> if (m != curStart) change(m, curEnd)
                            2 -> if (m != curEnd) change(curStart, m)
                        }
                    }
                }
        ) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(C.ctl, radius, c, style = Stroke(strokePx))

            // Marcas das horas
            for (h in 0 until 24) {
                val a = h / 24f * 2f * PI.toFloat()
                val inner = radius - strokePx / 2f - (if (h % 3 == 0) 9.dp.toPx() else 5.dp.toPx())
                val outer = radius - strokePx / 2f - 2.dp.toPx()
                drawLine(
                    if (h % 3 == 0) C.off else C.line,
                    Offset(c.x + inner * sin(a), c.y - inner * cos(a)),
                    Offset(c.x + outer * sin(a), c.y - outer * cos(a)),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Números 0, 3, 6...
            val paint = Paint().apply {
                isAntiAlias = true
                color = C.ink3.toArgb()
                textSize = 11.sp.toPx()
                textAlign = Paint.Align.CENTER
            }
            val labelR = radius - strokePx / 2f - 20.dp.toPx()
            for (h in 0 until 24 step 3) {
                val a = h / 24f * 2f * PI.toFloat()
                val x = c.x + labelR * sin(a)
                val y = c.y - labelR * cos(a) - (paint.ascent() + paint.descent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(h.toString(), x, y, paint)
            }

            // Faixa ativa
            var sweep = ((curEnd - curStart + DAY) % DAY).toFloat() / DAY * 360f
            if (sweep == 0f) sweep = 360f
            drawArc(
                color = C.ink.copy(alpha = 0.55f),
                startAngle = curStart.toFloat() / DAY * 360f - 90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(c.x - radius, c.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(strokePx, cap = StrokeCap.Round),
            )

            // Alças
            drawCircle(C.ink, handlePx / 2f, pointOf(curStart))
            drawCircle(C.ink, handlePx / 2f, pointOf(curEnd))
        }

        // Ícones dentro das alças (posição exata, calculada pela hora)
        val iconPx = with(density) { 18.dp.toPx() }
        listOf(curStart to Icons.Rounded.Bedtime, curEnd to Icons.Rounded.WbSunny).forEach { (m, icon) ->
            val p = pointOf(m)
            Icon(
                icon, null, tint = C.onInk,
                modifier = Modifier
                    .offset { IntOffset((p.x - iconPx / 2f).roundToInt(), (p.y - iconPx / 2f).roundToInt()) }
                    .size(18.dp),
            )
        }

        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Schedule.duration(curStart, curEnd), fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = C.ink)
            Text("${Schedule.hm(curStart)} → ${Schedule.hm(curEnd)}", fontSize = 13.sp, color = C.ink2)
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

package com.pessoal.alarmewhats.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.Matcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cores do protótipo "Quem pode te acordar". O fundo (céu) muda com o horário;
 * todo texto foi conferido com contraste mínimo de 4,5 sobre o céu mais claro.
 */
object C {
    val ink = Color(0xFFF6EFE4)      // texto principal e botões claros
    val ink2 = Color(0xFFD3DBD8)     // texto secundário sobre o céu (≥ 5,0)
    val ink3 = Color(0xFFB9C5C6)     // texto secundário nas folhas
    val onInk = Color(0xFF14222B)    // texto sobre botão claro
    val sheet = Color(0xFF0B151C)    // folhas que sobem
    val ctl = Color(0xFF1F2F3A)      // controles dentro das folhas
    val line = Color(0xFF2A3B46)     // divisórias
    val off = Color(0xFF5D6F7A)      // chave desligada
    val bad = Color(0xFFFF9D8C)      // remover, avisos
    val alarm = Color(0xFF7A3F33)    // tela do alarme
    val alarmSub = Color(0xFFF3DED2)

    // Céu: cor por minuto do dia, começando às 20:00.
    private val stops = listOf(
        0 to 0xFF1D4250, 240 to 0xFF0F1F2A, 480 to 0xFF131F35, 600 to 0xFF47303F,
        690 to 0xFF7A3F33, 960 to 0xFF2B5F6B, 1440 to 0xFF1D4250,
    )

    fun sky(minuteOfDay: Int): Color {
        val n = ((minuteOfDay - 1200) % 1440 + 1440) % 1440
        val i = stops.indexOfFirst { it.first >= n }.coerceAtLeast(1)
        val (a, ca) = stops[i - 1]
        val (b, cb) = stops[i]
        return lerp(Color(ca), Color(cb), (n - a).toFloat() / (b - a))
    }
}

/** Títulos grandes, como no protótipo: peso médio e letras um pouco juntas. */
val Display = TextStyle(fontWeight = FontWeight.Medium, letterSpacing = (-0.03).em)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.ink,
            onPrimary = C.onInk,
            background = C.sheet,
            onBackground = C.ink,
            surface = C.sheet,
            onSurface = C.ink,
            surfaceVariant = C.ctl,
            onSurfaceVariant = C.ink3,
            surfaceContainerLow = C.sheet,
            surfaceContainer = C.sheet,
            surfaceContainerHigh = C.ctl,
            outline = C.line,
            error = C.bad,
        ),
    ) {
        // Sem isso, textos sem cor explícita saem pretos.
        CompositionLocalProvider(LocalContentColor provides C.ink, content = content)
    }
}

/** Botão claro de largura total (o "cta" do protótipo). */
@Composable
fun InkButton(text: String, modifier: Modifier = Modifier, height: Dp = 56.dp, fontSize: Int = 17, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.ink, contentColor = C.onInk),
    ) { Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

/** Botão de texto com área de toque de 48 dp. */
@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = C.ink, bold: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 16.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal) }
}

/** Botões lado a lado (Noite/Dia, Sempre/Horário/Uma vez). O leitor de tela os lê como abas. */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, track: Color = Color(0x3D000000), onSelect: (T) -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(track)
            .padding(3.dp)
            .selectableGroup(),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) C.ink else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(value) })
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 15.sp, color = if (on) C.onInk else C.ink, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

/** Linha de folha com divisória em cima. */
@Composable
fun SheetRow(modifier: Modifier = Modifier, divider: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (divider) Modifier.drawBehind { drawLine(C.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) } else Modifier)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/**
 * Linha com chave. A linha inteira é o controle: o leitor de tela lê o título como nome
 * e "ativado/desativado" como estado.
 */
@Composable
fun SwitchRow(title: String, sub: String? = null, checked: Boolean, divider: Boolean = true, onChange: (Boolean) -> Unit) {
    SheetRow(
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        divider = divider,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp)
            if (sub != null) Text(sub, fontSize = 14.sp, color = C.ink3)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = C.ink,
                checkedThumbColor = C.onInk,
                checkedBorderColor = C.ink,
                uncheckedTrackColor = C.off,
                uncheckedThumbColor = C.ink,
                uncheckedBorderColor = C.off,
            ),
        )
    }
}

/** Aviso fixo embaixo com "Desfazer" (o "aviso" do protótipo). */
@Composable
fun UndoBar(text: String, onUndo: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.ink)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = C.onInk, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        Box(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Desfazer", color = C.onInk, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, textDecoration = TextDecoration.Underline)
        }
    }
}

/** Aviso de permissão ou de leitor desconectado, sobre o céu. */
@Composable
fun WarnBar(text: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.sheet)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = C.bad, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(action, color = C.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

/** Foto do contato (da agenda) ou as iniciais num círculo. */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp = 42.dp) {
    val ctx = LocalContext.current
    var bmp by remember(photoUri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photoUri) {
        if (photoUri != null) {
            bmp = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(Uri.parse(photoUri))?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    val b = bmp
    if (b != null) {
        Image(b, null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(
            Modifier.size(size).clip(CircleShape).background(C.ctl).border(1.dp, C.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(Matcher.initials(name), color = C.ink, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.36f).sp)
        }
    }
}

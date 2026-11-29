package com.pessoal.alarmewhats.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.Matcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object C {
    val bg = Color(0xFF000000)
    val card = Color(0xFF141418)
    val cardBorder = Color(0xFF222228)
    val raised = Color(0xFF1C1C22)
    val field = Color(0xFF1F1F26)
    val accent = Color(0xFFC58BFF)
    val onAccent = Color(0xFF140B20)
    val accentDim = Color(0xFF3B2A55)
    val accentBg = Color(0xFF22183A)
    val avatarBg = Color(0xFF2A1F3D)
    val avatarFg = Color(0xFFE6D4FF)
    val text = Color(0xFFE6E6EA)
    val muted = Color(0xFF8E8E99)
    val danger = Color(0xFFFF5C6C)
    val warnBg = Color(0xFF2A2410)
    val warnBorder = Color(0xFF5A4A15)
    val warn = Color(0xFFFFD77A)
    val errBg = Color(0xFF2A1216)
    val errBorder = Color(0xFF5A2028)
    val err = Color(0xFFFF9AA6)
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.accent,
            onPrimary = C.onAccent,
            primaryContainer = C.accentDim,
            onPrimaryContainer = C.avatarFg,
            secondaryContainer = C.accentDim,
            onSecondaryContainer = C.avatarFg,
            background = C.bg,
            onBackground = C.text,
            surface = C.card,
            onSurface = C.text,
            surfaceVariant = C.field,
            onSurfaceVariant = C.muted,
            surfaceContainerLow = C.card,
            surfaceContainer = C.card,
            surfaceContainerHigh = C.raised,
            outline = C.cardBorder,
            error = C.danger,
        ),
        content = content,
    )
}

@Composable
fun AppCard(modifier: Modifier = Modifier, color: Color = C.card, border: Color = C.cardBorder, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(color)
            .border(1.dp, border, RoundedCornerShape(24.dp))
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(text.uppercase(), color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
}

/** Etiqueta pequena (ex.: "22:00–07:00 · seg–sex"). */
@Composable
fun Tag(text: String, active: Boolean = true) {
    Text(
        text,
        fontSize = 11.sp,
        color = if (active) C.accent else C.muted,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) C.avatarBg else C.field)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) C.accentDim else C.raised)
            .border(1.dp, if (selected) C.accent else C.cardBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 13.sp, color = if (selected) C.avatarFg else C.text, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
fun Banner(text: String, action: String?, error: Boolean, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (error) C.errBg else C.warnBg)
            .border(1.dp, if (error) C.errBorder else C.warnBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (error) C.err else C.warn
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = fg, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
fun AccentSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.onAccent,
            checkedTrackColor = C.accent,
            uncheckedThumbColor = C.muted,
            uncheckedTrackColor = C.field,
            uncheckedBorderColor = C.cardBorder,
        ),
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, color: Color = C.accent, textColor: Color = C.onAccent, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
    ) {
        if (icon != null) {
            Icon(icon, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, C.accentDim),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = C.accent),
    ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
}

/** Foto do contato (da agenda) ou as iniciais num círculo. */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp = 42.dp, dashed: Boolean = false) {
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
            Modifier
                .size(size)
                .clip(CircleShape)
                .then(if (dashed) Modifier.border(1.dp, C.muted, CircleShape) else Modifier.background(C.avatarBg)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (dashed) "+" else Matcher.initials(name),
                color = C.avatarFg,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
            )
        }
    }
}

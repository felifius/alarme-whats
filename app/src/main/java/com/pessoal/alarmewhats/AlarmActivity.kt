package com.pessoal.alarmewhats

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.ui.AppTheme
import com.pessoal.alarmewhats.ui.Avatar
import com.pessoal.alarmewhats.ui.C
import com.pessoal.alarmewhats.ui.OutlineButton
import com.pessoal.alarmewhats.ui.PrimaryButton
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Tela cheia que aparece por cima da tela de bloqueio enquanto o alarme toca. */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        Store.init(this)

        if (!AlarmPlayer.isRinging) {
            finish()
            return
        }

        setContent {
            AppTheme {
                val info by AlarmPlayer.current.collectAsState()
                val vol by AlarmPlayer.volume.collectAsState()
                val i = info
                LaunchedEffect(i == null) { if (i == null) finish() }
                if (i != null) AlarmScreen(i, vol)
            }
        }
    }

    @Composable
    private fun AlarmScreen(info: AlarmInfo, vol: Float) {
        var clock by remember { mutableStateOf(LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { clock = LocalTime.now(); delay(5_000) } }
        val rule = Store.rule(info.ruleId)
        val minutes = ((System.currentTimeMillis() - info.firstAt) / 60_000L).coerceAtLeast(0)

        Column(
            Modifier
                .fillMaxSize()
                .background(Brush.radialGradient(listOf(C.accentDim, C.bg), radius = 1400f))
                .systemBarsPadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("%02d:%02d".format(clock.hour, clock.minute), fontSize = 60.sp, fontWeight = FontWeight.ExtraLight, color = C.text)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(C.raised)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.VolumeUp, null, tint = C.muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                LinearProgressIndicator(
                    progress = { vol },
                    modifier = Modifier.width(80.dp).height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = C.accent,
                    trackColor = C.field,
                )
                Spacer(Modifier.width(8.dp))
                Text(if (vol < 0.99f) "subindo" else "máximo", fontSize = 12.sp, color = C.muted)
            }

            Spacer(Modifier.height(24.dp))
            Avatar(info.name, info.photoUri, 84.dp)
            Spacer(Modifier.height(10.dp))
            Text(info.name, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                if (info.count <= 1) "mandou mensagem no WhatsApp"
                else "${info.count} mensagens em ${if (minutes < 1) "menos de 1" else minutes} min",
                fontSize = 14.sp, color = C.muted,
            )

            Spacer(Modifier.height(16.dp))
            if (info.messages.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(20.dp))
                        .background(C.raised)
                        .border(1.dp, C.cardBorder, RoundedCornerShape(20.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    info.messages.forEach { Text(it, fontSize = 15.sp, color = C.text) }
                }
            }
            Spacer(Modifier.weight(0.01f).heightIn(min = 16.dp))

            if (info.contentIntent != null) {
                PrimaryButton("Abrir conversa", color = C.field, textColor = C.text, icon = Icons.Rounded.Chat) {
                    AlarmPlayer.openConversation(this@AlarmActivity)
                }
                Spacer(Modifier.height(10.dp))
            }
            PrimaryButton("Parar", color = C.danger, textColor = androidx.compose.ui.graphics.Color.White, icon = Icons.Rounded.Close) {
                AlarmPlayer.stop(this@AlarmActivity)
            }
            if (rule != null) {
                Spacer(Modifier.height(10.dp))
                OutlineButton(Schedule.silenceLabel(rule)) { AlarmPlayer.stopAndSilence(this@AlarmActivity) }
                Spacer(Modifier.height(6.dp))
                Text("Já acordou? Esse contato não dispara de novo até lá.", fontSize = 11.sp, color = C.muted)
            }
        }
    }
}

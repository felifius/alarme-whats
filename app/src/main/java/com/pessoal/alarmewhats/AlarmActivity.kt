package com.pessoal.alarmewhats

import android.graphics.Color as AColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pessoal.alarmewhats.ui.AppTheme
import com.pessoal.alarmewhats.ui.Avatar
import com.pessoal.alarmewhats.ui.C
import com.pessoal.alarmewhats.ui.Display
import kotlinx.coroutines.delay

/** Tela cheia que aparece por cima da tela de bloqueio enquanto o alarme toca. */
class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(SystemBarStyle.dark(AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT))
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
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { delay(5_000); now = System.currentTimeMillis() } }
        val rule = Store.rule(info.ruleId)
        val minutes = ((now - info.firstAt) / 60_000L).coerceAtLeast(0)
        val auto = Store.settings.value.autoStopMin
        val nameSize = when { info.name.length > 18 -> 48; info.name.length > 10 -> 60; else -> 76 }

        Column(
            Modifier
                .fillMaxSize()
                .background(C.alarm)
                .systemBarsPadding()
                .padding(horizontal = 26.dp)
                .padding(top = 36.dp, bottom = 22.dp),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (info.count <= 1) "Mensagem no WhatsApp"
                        else "${info.count} mensagens em ${if (minutes < 1) "menos de 1" else minutes} min",
                        fontSize = 18.sp, color = C.ink, modifier = Modifier.weight(1f),
                    )
                    Avatar(info.name, info.photoUri, 52.dp)
                }
                Text(
                    info.name,
                    style = Display,
                    fontSize = nameSize.sp,
                    lineHeight = (nameSize * 0.98f).sp,
                    color = C.ink,
                    modifier = Modifier.padding(top = 6.dp, bottom = 22.dp).semantics { heading() },
                )
                info.messages.forEach {
                    Text("“$it”", fontSize = 24.sp, lineHeight = 31.sp, color = C.ink, modifier = Modifier.padding(bottom = 10.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("Para sozinho em $auto min", fontSize = 16.sp, color = C.alarmSub)
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { vol },
                    modifier = Modifier
                        .width(120.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .semantics { contentDescription = if (vol < 0.99f) "Volume subindo" else "Volume máximo" },
                    color = C.ink,
                    trackColor = Color(0x33000000),
                )
            }

            Spacer(Modifier.height(16.dp))
            if (info.contentIntent != null) {
                Button(
                    onClick = { AlarmPlayer.openConversation(this@AlarmActivity) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x40000000), contentColor = C.ink),
                ) { Text("Abrir conversa", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(10.dp))
            }
            Button(
                onClick = { AlarmPlayer.stop(this@AlarmActivity) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.ink, contentColor = C.onInk),
            ) { Text("Parar", fontSize = 24.sp, fontWeight = FontWeight.SemiBold) }
            if (rule != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { AlarmPlayer.stopAndSilence(this@AlarmActivity) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(Schedule.silenceLabel(rule), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = C.ink, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

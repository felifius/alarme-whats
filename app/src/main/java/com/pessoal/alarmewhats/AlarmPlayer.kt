package com.pessoal.alarmewhats

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AlarmInfo(
    val ruleId: String,
    val name: String,
    val photoUri: String? = null,
    val messages: List<String> = emptyList(),
    val count: Int = 1,
    val firstAt: Long = System.currentTimeMillis(),
    val contentIntent: PendingIntent? = null,
    val soundUri: String? = null,
)

/** Toca o alarme pelo canal de alarme (soa mesmo no silencioso), com volume subindo aos poucos. */
object AlarmPlayer {
    private const val CHANNEL_ID = "alarme"
    private const val NOTIF_ID = 1001
    private const val RAMP_MS = 30_000L
    private const val RAMP_STEP_MS = 500L

    private val _current = MutableStateFlow<AlarmInfo?>(null)
    val current: StateFlow<AlarmInfo?> = _current
    private val _volume = MutableStateFlow(0f)
    val volume: StateFlow<Float> = _volume

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var savedVolume = -1
    private var appCtx: Context? = null
    private var startedAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { appCtx?.let { stop(it) } }
    private val ramp = object : Runnable {
        override fun run() {
            val p = player ?: return
            val f = ((System.currentTimeMillis() - startedAt).toFloat() / RAMP_MS).coerceIn(0f, 1f)
            val v = 0.12f + 0.88f * f
            try { p.setVolume(v, v) } catch (_: Exception) {}
            _volume.value = v
            if (f < 1f) handler.postDelayed(this, RAMP_STEP_MS)
        }
    }

    val isRinging: Boolean get() = _current.value != null

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(ctx: Context, info: AlarmInfo) {
        if (isRinging) return
        val app = ctx.applicationContext
        appCtx = app
        _current.value = info
        startedAt = System.currentTimeMillis()

        val am = app.getSystemService(AudioManager::class.java)
        try {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        } catch (_: Exception) {
            savedVolume = -1
        }

        val uris = listOfNotNull(
            info.soundUri?.let { Uri.parse(it) },
            RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in uris) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(alarmAttrs)
                    setDataSource(app, uri)
                    isLooping = true
                    setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
                    setVolume(0.12f, 0.12f)
                    prepare()
                    start()
                }
                break
            } catch (_: Exception) {
                player?.release()
                player = null
            }
        }
        _volume.value = 0.12f
        handler.post(ramp)

        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            app.getSystemService(Vibrator::class.java)
        }
        vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), alarmAttrs)

        showNotification(app, info.name)
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, Store.settings.value.autoStopMin * 60_000L)
    }

    fun updateMessages(messages: List<String>, count: Int, firstAt: Long) {
        _current.value = _current.value?.copy(messages = messages, count = count, firstAt = firstAt)
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        handler.removeCallbacks(autoStop)
        handler.removeCallbacks(ramp)
        player?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        player = null
        vibrator?.cancel()
        vibrator = null
        if (savedVolume >= 0) {
            try {
                app.getSystemService(AudioManager::class.java)
                    .setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
            } catch (_: Exception) {}
        }
        savedVolume = -1
        app.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        _current.value = null
        _volume.value = 0f
    }

    /** Para e não deixa esse contato disparar de novo até a próxima janela (ou apaga a regra "só uma vez"). */
    fun stopAndSilence(ctx: Context) {
        val info = _current.value
        if (info != null) {
            Store.rule(info.ruleId)?.let { r ->
                val until = Schedule.silenceUntil(r)
                if (until == null) Store.remove(r.id) else Store.upsert(r.copy(silencedUntil = until))
            }
        }
        stop(ctx)
    }

    /** Abre a conversa no WhatsApp e para o alarme. */
    fun openConversation(ctx: Context) {
        val pi = _current.value?.contentIntent
        var opened = false
        if (pi != null) {
            try {
                if (Build.VERSION.SDK_INT >= 34) {
                    val opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    pi.send(ctx, 0, null, null, null, null, opts.toBundle())
                } else {
                    pi.send()
                }
                opened = true
            } catch (_: Exception) {}
        }
        if (!opened) {
            val launch = ctx.packageManager.getLaunchIntentForPackage("com.whatsapp")
                ?: ctx.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
            launch?.let {
                try { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        }
        stop(ctx)
    }

    private fun showNotification(app: Context, sender: String) {
        val nm = app.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(CHANNEL_ID, "Alarme", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Alarme quando chega mensagem de um contato da lista"
            setSound(null, null) // o som vem do MediaPlayer
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openIntent = Intent(app, AlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
        val openPi = PendingIntent.getActivity(app, 0, openIntent, flags)
        val stopPi = PendingIntent.getBroadcast(app, 1, Intent(app, StopReceiver::class.java), flags)

        val notif = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Mensagem de $sender")
            .setContentText("Toque para ver ou em Parar para silenciar")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openPi)
            .setFullScreenIntent(openPi, true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(app, R.drawable.ic_stat_alarm), "Parar", stopPi
                ).build()
            )
            .build()

        try {
            nm.notify(NOTIF_ID, notif)
        } catch (_: SecurityException) {
            // Sem permissão de notificação: o som toca mesmo assim.
        }
    }
}

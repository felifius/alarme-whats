package com.pessoal.alarmewhats

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Botão "Parar" da notificação. */
class StopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmPlayer.stop(context)
    }
}

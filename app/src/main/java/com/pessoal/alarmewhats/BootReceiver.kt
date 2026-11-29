package com.pessoal.alarmewhats

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService

/** Depois de reiniciar o celular (ou atualizar o app), pede ao Android para religar o leitor de notificações. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            NotificationListenerService.requestRebind(ComponentName(context, WaListener::class.java))
        } catch (_: Exception) {
        }
    }
}

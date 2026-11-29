package com.pessoal.alarmewhats

import android.app.Notification
import android.app.Person
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Recebe do Android todas as notificações (depois que você libera o acesso),
 * filtra as do WhatsApp e dispara o alarme se o remetente estiver na lista.
 */
class WaListener : NotificationListenerService() {

    private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    // O WhatsApp republica a mesma notificação várias vezes; isso evita alarmes repetidos.
    private val seen = ArrayDeque<String>()
    private val lastAlarmAt = HashMap<String, Long>()
    private val cooldownMs = 60_000L

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in waPackages) return
        val n = sbn.notification ?: return

        // Ignora o resumo ("5 mensagens de 2 conversas"), chamadas e notificações fixas (backup etc.).
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.category == Notification.CATEGORY_CALL) return

        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val isGroup = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

        // Última mensagem da conversa (formato MessagingStyle, usado pelo WhatsApp).
        val last = ex.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle
        @Suppress("DEPRECATION")
        val msgSender = last?.getCharSequence("sender")?.toString()
            ?: (last?.get("sender_person") as? Person)?.name?.toString()
        val msgTime = last?.getLong("time") ?: n.`when`
        val msgText = last?.getCharSequence("text")?.toString() ?: text

        val candidates = buildList {
            msgSender?.let { add(Matcher.clean(it)) }
            if (!isGroup && title != null) add(Matcher.clean(title))
        }.filter { it.isNotBlank() && !it.startsWith("WhatsApp", ignoreCase = true) }.distinct()

        val sender = candidates.firstOrNull() ?: return
        Prefs.addRecent(this, sender)

        if (!Prefs.isEnabled(this)) return
        if (isGroup && Prefs.ignoreGroups(this)) return

        val contacts = Prefs.contacts(this)
        val match = contacts.firstOrNull { c -> candidates.any { Matcher.matches(c, it) } } ?: return

        val key = "$sender|$msgTime|$msgText"
        if (key in seen) return
        seen.addLast(key)
        while (seen.size > 50) seen.removeFirst()

        val now = System.currentTimeMillis()
        if (now - (lastAlarmAt[match] ?: 0L) < cooldownMs) return
        if (AlarmPlayer.isRinging) return

        lastAlarmAt[match] = now
        AlarmPlayer.start(this, sender)
    }
}

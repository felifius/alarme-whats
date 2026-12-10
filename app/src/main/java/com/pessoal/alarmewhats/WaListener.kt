package com.pessoal.alarmewhats

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Recebe do Android as notificações (depois que você libera o acesso),
 * filtra as do WhatsApp e decide se o alarme deve tocar.
 */
class WaListener : NotificationListenerService() {

    private val waPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    private data class Msg(val time: Long, val text: String)

    // Mensagens recentes por regra: usadas para "só se insistir" e para a prévia no alarme.
    private val history = HashMap<String, ArrayDeque<Msg>>()
    // O WhatsApp republica a mesma notificação várias vezes; isso evita contar duas vezes.
    private val seen = ArrayDeque<String>()
    private val lastAlarmAt = HashMap<String, Long>()
    private val cooldownMs = 60_000L

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }

    override fun onListenerConnected() {
        Store.listenerConnected.value = true
    }

    override fun onListenerDisconnected() {
        Store.listenerConnected.value = false
        try {
            requestRebind(ComponentName(this, WaListener::class.java))
        } catch (_: Exception) {
        }
    }

    /** Títulos que o WhatsApp usa para avisos, não para pessoas (ex.: "📣 Mencionou você"). */
    private fun isSystemTitle(t: String): Boolean {
        val n = Matcher.norm(t).trim { !it.isLetterOrDigit() }
        if (n.startsWith("whatsapp")) return true
        if (t.firstOrNull()?.let { !it.isLetterOrDigit() && it != '+' } == true) return true
        val words = listOf("mencionou voce", "mentioned you", "respondeu a voce", "replied to you", "reagiu", "reacted", "voce")
        return words.any { n == it || n.startsWith("$it ") || n.endsWith(" $it") }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in waPackages) return
        val n = sbn.notification ?: return

        // Ignora o resumo ("5 mensagens de 2 conversas"), chamadas e notificações fixas.
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        if (n.category == Notification.CATEGORY_CALL) return

        val ex = n.extras ?: return
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val isGroup = ex.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

        @Suppress("DEPRECATION")
        val last = ex.getParcelableArray(Notification.EXTRA_MESSAGES)?.lastOrNull() as? Bundle
        @Suppress("DEPRECATION")
        val person = last?.get("sender_person") as? Person
        val msgSender = last?.getCharSequence("sender")?.toString() ?: person?.name?.toString()
        val msgTime = last?.getLong("time") ?: n.`when`
        val msgText = last?.getCharSequence("text")?.toString() ?: text

        val names = buildList {
            msgSender?.let { add(Matcher.clean(it)) }
            if (!isGroup && title != null) add(Matcher.clean(title))
        }.filter { it.isNotBlank() && !isSystemTitle(it) }.distinct()
        // Identificadores do WhatsApp para a conversa (ex.: "5511999999999@s.whatsapp.net").
        // Servem para reconhecer a pessoa mesmo que o nome na agenda seja diferente.
        val ids = buildList {
            person?.key?.let { add(it) }
            person?.uri?.let { add(it.removePrefix("tel:")) }
            if (!isGroup) {
                n.shortcutId?.let { add(it) }
                sbn.tag?.let { add(it) }
            }
        }.map { it.trim() }.filter { it.contains('@') || Matcher.digits(it).length >= 8 }.distinct()

        val sender = names.firstOrNull() ?: return
        Store.addRecent(sender, ids)

        val now = System.currentTimeMillis()
        val s = Store.settings.value
        if (!s.enabled || now < s.pausedUntil) return
        if (isGroup && s.ignoreGroups) return

        Store.cleanupExpired(now)
        val rule = Store.rules.value.firstOrNull { it.enabled && Matcher.matches(it, names, ids) } ?: return

        Store.learnIds(rule.id, ids)

        val key = "$sender|$msgTime|$msgText"
        if (key in seen) return
        seen.addLast(key)
        while (seen.size > 80) seen.removeFirst()

        val h = history.getOrPut(rule.id) { ArrayDeque() }
        h.addLast(Msg(now, msgText))
        while (h.isNotEmpty() && now - h.first().time > 30 * 60_000L) h.removeFirst()
        while (h.size > 20) h.removeFirst()

        val recent10 = h.filter { now - it.time <= 10 * 60_000L }

        // Já está tocando para essa pessoa: só atualiza a prévia.
        if (AlarmPlayer.isRinging) {
            if (AlarmPlayer.current.value?.ruleId == rule.id) {
                AlarmPlayer.updateMessages(recent10.map { it.text }.takeLast(5), recent10.size, recent10.first().time)
            }
            return
        }

        if (now < rule.silencedUntil) return
        if (!Schedule.isActive(rule, now)) return
        if (rule.insist) {
            val inWindow = h.count { now - it.time <= rule.insistWindowMin * 60_000L }
            if (inWindow < rule.insistCount) return
        }
        if (now - (lastAlarmAt[rule.id] ?: 0L) < cooldownMs) return
        lastAlarmAt[rule.id] = now

        AlarmPlayer.start(
            this,
            AlarmInfo(
                ruleId = rule.id,
                name = rule.name,
                photoUri = rule.photoUri,
                messages = recent10.map { it.text }.takeLast(5),
                count = recent10.size,
                firstAt = recent10.first().time,
                contentIntent = n.contentIntent,
                soundUri = rule.soundUri,
            )
        )
    }
}

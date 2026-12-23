package com.pessoal.alarmewhats.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.pessoal.alarmewhats.Matcher
import com.pessoal.alarmewhats.Recent
import com.pessoal.alarmewhats.Rule
import com.pessoal.alarmewhats.WaListener

// ---------- Permissões ----------

data class PermState(val listener: Boolean, val notif: Boolean, val battery: Boolean, val fullScreen: Boolean)

fun readPerms(ctx: Context): PermState {
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val pm = ctx.getSystemService(PowerManager::class.java)
    return PermState(
        listener = nm.isNotificationListenerAccessGranted(ComponentName(ctx, WaListener::class.java)),
        notif = Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        battery = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        fullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
    )
}

fun openListenerSettings(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
fun openAppSettings(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
fun openBatterySettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Exception) {
        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}
fun openFullScreenSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
    } catch (_: Exception) {
        openAppSettings(ctx)
    }
}
fun rebindListener(ctx: Context) {
    try { NotificationListenerService.requestRebind(ComponentName(ctx, WaListener::class.java)) } catch (_: Exception) {}
}

/** Contato que tem WhatsApp, como o próprio WhatsApp registra no celular. */
data class WaContact(val name: String, val jid: String, val photoUri: String?)

private val WA_MIMES = listOf(
    "vnd.android.cursor.item/vnd.com.whatsapp.profile",
    "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile",
)

/**
 * O WhatsApp cria no Android uma "conta" própria com cada contato que tem WhatsApp,
 * guardando o identificador da conversa (ex.: 5511999999999@s.whatsapp.net).
 * Assim a lista mostra só quem tem WhatsApp, com o número que o WhatsApp usa.
 */
fun loadWhatsAppContacts(ctx: Context): List<WaContact> {
    val out = mutableListOf<WaContact>()
    val cols = arrayOf(
        ContactsContract.Data.DISPLAY_NAME,
        ContactsContract.Data.DATA1,
        ContactsContract.Data.PHOTO_THUMBNAIL_URI,
    )
    val sel = ContactsContract.Data.MIMETYPE + " IN (" + WA_MIMES.joinToString(",") { "?" } + ")"
    ctx.contentResolver.query(
        ContactsContract.Data.CONTENT_URI, cols, sel, WA_MIMES.toTypedArray(),
        ContactsContract.Data.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
    )?.use { c ->
        while (c.moveToNext()) {
            val jid = c.getString(1) ?: continue
            val name = c.getString(0)?.takeIf { it.isNotBlank() } ?: Matcher.phoneOf(jid)?.let { "+$it" } ?: continue
            out.add(WaContact(name, jid, c.getString(2)))
        }
    }
    return out.distinctBy { it.jid }
}


/** Rascunho de regra para quem escreveu no WhatsApp, com o nome e os identificadores exatos vistos. */
fun ruleFromRecent(rc: Recent) = Rule(
    name = rc.name,
    phone = rc.ids.firstNotNullOfOrNull { Matcher.phoneOf(it) },
    waIds = rc.ids.toSet(),
)

fun ruleFromWa(c: WaContact) = Rule(name = c.name, phone = Matcher.phoneOf(c.jid), photoUri = c.photoUri, waIds = setOf(c.jid))

package com.pessoal.alarmewhats

import android.content.Context
import android.content.SharedPreferences

/** Configurações guardadas só no próprio celular. */
object Prefs {
    private const val FILE = "config"
    private const val KEY_CONTACTS = "contacts"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_IGNORE_GROUPS = "ignore_groups"
    private const val KEY_RECENT = "recent_senders"
    private const val MAX_RECENT = 15

    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun contacts(c: Context): List<String> =
        (sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet())
            .sortedBy { it.lowercase() }

    fun addContact(c: Context, name: String) {
        val clean = Matcher.clean(name)
        if (clean.isBlank()) return
        val set = HashSet(sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet())
        set.add(clean)
        sp(c).edit().putStringSet(KEY_CONTACTS, set).apply()
    }

    fun removeContact(c: Context, name: String) {
        val set = HashSet(sp(c).getStringSet(KEY_CONTACTS, emptySet()) ?: emptySet())
        set.remove(name)
        sp(c).edit().putStringSet(KEY_CONTACTS, set).apply()
    }

    fun isEnabled(c: Context) = sp(c).getBoolean(KEY_ENABLED, true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_ENABLED, v).apply()

    fun ignoreGroups(c: Context) = sp(c).getBoolean(KEY_IGNORE_GROUPS, true)
    fun setIgnoreGroups(c: Context, v: Boolean) = sp(c).edit().putBoolean(KEY_IGNORE_GROUPS, v).apply()

    /** Últimos remetentes vistos no WhatsApp (mais recente primeiro), para facilitar o cadastro. */
    fun recentSenders(c: Context): List<String> =
        sp(c).getString(KEY_RECENT, "").orEmpty().split('\n').filter { it.isNotBlank() }

    fun addRecent(c: Context, sender: String) {
        val list = recentSenders(c).toMutableList()
        list.remove(sender)
        list.add(0, sender)
        sp(c).edit().putString(KEY_RECENT, list.take(MAX_RECENT).joinToString("\n")).apply()
    }

    fun clearRecent(c: Context) = sp(c).edit().remove(KEY_RECENT).apply()
}

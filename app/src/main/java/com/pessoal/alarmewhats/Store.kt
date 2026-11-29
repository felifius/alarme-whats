package com.pessoal.alarmewhats

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Tudo que o app guarda, só no próprio celular. A tela e o leitor de notificações observam daqui. */
object Store {
    private const val FILE = "config"
    private const val KEY_RULES = "rules_json"
    private const val KEY_SETTINGS = "settings_json"

    private lateinit var sp: SharedPreferences

    private val _rules = MutableStateFlow<List<Rule>>(emptyList())
    val rules: StateFlow<List<Rule>> = _rules
    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings
    val listenerConnected = MutableStateFlow(false)

    @Synchronized
    fun init(c: Context) {
        if (::sp.isInitialized) return
        sp = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _rules.value = loadRules()
        _settings.value = loadSettings()
    }

    // ---------- Regras ----------

    fun rule(id: String): Rule? = _rules.value.firstOrNull { it.id == id }

    fun upsert(r: Rule) {
        val list = _rules.value.toMutableList()
        val i = list.indexOfFirst { it.id == r.id }
        if (i >= 0) list[i] = r else list.add(r)
        saveRules(list)
    }

    fun update(id: String, f: (Rule) -> Rule) {
        rule(id)?.let { upsert(f(it)) }
    }

    fun remove(id: String) = saveRules(_rules.value.filterNot { it.id == id })

    /** Apaga regras "só uma vez" cuja janela já terminou. */
    fun cleanupExpired(now: Long = System.currentTimeMillis()) {
        val keep = _rules.value.filterNot { Schedule.isExpired(it, now) }
        if (keep.size != _rules.value.size) saveRules(keep)
    }

    private fun saveRules(list: List<Rule>) {
        val sorted = list.sortedBy { it.name.lowercase() }
        _rules.value = sorted
        val arr = JSONArray()
        sorted.forEach { arr.put(it.toJson()) }
        sp.edit().putString(KEY_RULES, arr.toString()).apply()
    }

    private fun loadRules(): List<Rule> {
        val raw = sp.getString(KEY_RULES, null)
        if (raw != null) {
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { Rule.fromJson(arr.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
        // Migração da v1: lista simples de nomes.
        val old = sp.getStringSet("contacts", emptySet()).orEmpty().map { Rule(name = it) }
        if (old.isNotEmpty()) saveRules(old)
        return old.sortedBy { it.name.lowercase() }
    }

    // ---------- Configurações ----------

    fun setSettings(f: (Settings) -> Settings) {
        val s = f(_settings.value)
        _settings.value = s
        val o = JSONObject().apply {
            put("enabled", s.enabled); put("pausedUntil", s.pausedUntil); put("ignoreGroups", s.ignoreGroups)
            put("autoStopMin", s.autoStopMin); put("recent", JSONArray(s.recent))
        }
        sp.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    fun addRecent(name: String) {
        val cur = _settings.value.recent
        if (cur.firstOrNull() == name) return
        setSettings { it.copy(recent = (listOf(name) + it.recent.filter { r -> r != name }).take(15)) }
    }

    private fun loadSettings(): Settings {
        val raw = sp.getString(KEY_SETTINGS, null)
        if (raw == null) {
            // Migração da v1.
            return Settings(
                enabled = sp.getBoolean("enabled", true),
                ignoreGroups = sp.getBoolean("ignore_groups", true),
                recent = sp.getString("recent_senders", "").orEmpty().split('\n').filter { it.isNotBlank() },
            )
        }
        return runCatching {
            val o = JSONObject(raw)
            val r = o.optJSONArray("recent") ?: JSONArray()
            Settings(
                enabled = o.optBoolean("enabled", true),
                pausedUntil = o.optLong("pausedUntil", 0L),
                ignoreGroups = o.optBoolean("ignoreGroups", true),
                autoStopMin = o.optInt("autoStopMin", 3),
                recent = (0 until r.length()).map { r.getString(it) },
            )
        }.getOrDefault(Settings())
    }
}

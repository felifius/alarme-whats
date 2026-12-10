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
        _settings.value = loadSettings().let { st ->
            // Limpa avisos do WhatsApp que entraram como "pessoas" na v3.
            st.copy(recent = st.recent.filter { r -> r.name.firstOrNull()?.let { it.isLetterOrDigit() || it == '+' } == true })
        }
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
            put("autoStopMin", s.autoStopMin)
            put("recent", JSONArray().apply {
                s.recent.forEach { r -> put(JSONObject().put("name", r.name).put("ids", JSONArray(r.ids)).put("at", r.at)) }
            })
        }
        sp.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    fun addRecent(name: String, ids: List<String>) {
        val now = System.currentTimeMillis()
        val prev = _settings.value.recent.firstOrNull { it.name == name }
        val merged = Recent(name, ((prev?.ids ?: emptyList()) + ids).distinct().take(6), now)
        // Evita gravar a cada notificação repetida.
        if (prev != null && prev.ids.containsAll(ids) && _settings.value.recent.firstOrNull()?.name == name && now - prev.at < 60_000L) return
        setSettings { it.copy(recent = (listOf(merged) + it.recent.filter { r -> r.name != name }).take(20)) }
    }

    /** Guarda identificadores novos numa regra (o app aprende o número da pessoa no WhatsApp). */
    fun learnIds(id: String, ids: List<String>) {
        val r = rule(id) ?: return
        val add = ids.filter { it.isNotBlank() && it !in r.waIds }
        if (add.isNotEmpty()) upsert(r.copy(waIds = (r.waIds + add).toList().takeLast(8).toSet()))
    }

    private fun loadSettings(): Settings {
        val raw = sp.getString(KEY_SETTINGS, null)
        if (raw == null) {
            // Migração da v1.
            return Settings(
                enabled = sp.getBoolean("enabled", true),
                ignoreGroups = sp.getBoolean("ignore_groups", true),
                recent = sp.getString("recent_senders", "").orEmpty().split('\n').filter { it.isNotBlank() }.map { Recent(it) },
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
                recent = (0 until r.length()).map { i ->
                    // v2 guardava só o nome (texto); v3 guarda objeto com identificadores.
                    val o2 = r.optJSONObject(i)
                    if (o2 == null) Recent(r.getString(i))
                    else Recent(
                        o2.optString("name"),
                        o2.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                        o2.optLong("at", 0L),
                    )
                },
            )
        }.getOrDefault(Settings())
    }
}

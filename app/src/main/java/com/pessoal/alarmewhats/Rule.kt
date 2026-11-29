package com.pessoal.alarmewhats

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

enum class Mode { ALWAYS, RECURRING, ONCE }

/** Regra de um contato: quem é, quando pode tocar e como. */
data class Rule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String? = null,
    val photoUri: String? = null,
    val enabled: Boolean = true,
    val mode: Mode = Mode.ALWAYS,
    /** Minutos desde 00:00. Se fim <= início, a janela atravessa a meia-noite. */
    val startMin: Int = 22 * 60,
    val endMin: Int = 7 * 60,
    /** 1 = segunda ... 7 = domingo (dia em que a janela começa). */
    val days: Set<Int> = (1..7).toSet(),
    /** Data da regra "só uma vez" (epochDay). */
    val onceDay: Long = LocalDate.now().toEpochDay(),
    val insist: Boolean = false,
    val insistCount: Int = 2,
    val insistWindowMin: Int = 5,
    val soundUri: String? = null,
    val soundName: String? = null,
    val silencedUntil: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("phone", phone ?: ""); put("photo", photoUri ?: "")
        put("enabled", enabled); put("mode", mode.name); put("start", startMin); put("end", endMin)
        put("days", JSONArray(days.sorted())); put("onceDay", onceDay)
        put("insist", insist); put("insistCount", insistCount); put("insistWindow", insistWindowMin)
        put("sound", soundUri ?: ""); put("soundName", soundName ?: ""); put("silencedUntil", silencedUntil)
    }

    companion object {
        fun fromJson(o: JSONObject): Rule {
            val d = o.optJSONArray("days")
            val days = if (d == null) (1..7).toSet() else (0 until d.length()).map { d.getInt(it) }.toSet()
            return Rule(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name"),
                phone = o.optString("phone").ifBlank { null },
                photoUri = o.optString("photo").ifBlank { null },
                enabled = o.optBoolean("enabled", true),
                mode = runCatching { Mode.valueOf(o.optString("mode")) }.getOrDefault(Mode.ALWAYS),
                startMin = o.optInt("start", 22 * 60),
                endMin = o.optInt("end", 7 * 60),
                days = days,
                onceDay = o.optLong("onceDay", LocalDate.now().toEpochDay()),
                insist = o.optBoolean("insist", false),
                insistCount = o.optInt("insistCount", 2),
                insistWindowMin = o.optInt("insistWindow", 5),
                soundUri = o.optString("sound").ifBlank { null },
                soundName = o.optString("soundName").ifBlank { null },
                silencedUntil = o.optLong("silencedUntil", 0L),
            )
        }
    }
}

data class Settings(
    val enabled: Boolean = true,
    val pausedUntil: Long = 0L,
    val ignoreGroups: Boolean = true,
    val autoStopMin: Int = 3,
    val recent: List<String> = emptyList(),
)

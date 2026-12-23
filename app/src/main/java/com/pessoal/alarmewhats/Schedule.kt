package com.pessoal.alarmewhats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Regras de horário: quando cada contato pode disparar o alarme. */
object Schedule {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val ptBR = Locale("pt", "BR")

    data class Window(val start: ZonedDateTime, val end: ZonedDateTime)

    private fun at(millis: Long) = ZonedDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    private fun windowOn(r: Rule, date: LocalDate, checkDay: Boolean = true): Window? {
        if (checkDay && date.dayOfWeek.value !in r.days) return null
        val base = date.atStartOfDay(zone)
        val s = base.plusMinutes(r.startMin.toLong())
        var e = base.plusMinutes(r.endMin.toLong())
        if (!e.isAfter(s)) e = e.plusDays(1) // atravessa a meia-noite (ou 24 h se início == fim)
        return Window(s, e)
    }

    fun onceWindow(r: Rule): Window? = windowOn(r, LocalDate.ofEpochDay(r.onceDay), checkDay = false)

    /** Janela que contém o momento [now], ou null se o contato está fora do horário. */
    fun currentWindow(r: Rule, now: Long = System.currentTimeMillis()): Window? {
        val t = at(now)
        return when (r.mode) {
            Mode.ALWAYS -> Window(t, t.plusYears(100))
            Mode.ONCE -> onceWindow(r)?.takeIf { !t.isBefore(it.start) && t.isBefore(it.end) }
            Mode.RECURRING -> listOf(0L, -1L).firstNotNullOfOrNull { off ->
                windowOn(r, t.toLocalDate().plusDays(off))?.takeIf { !t.isBefore(it.start) && t.isBefore(it.end) }
            }
        }
    }

    fun isActive(r: Rule, now: Long = System.currentTimeMillis()) = currentWindow(r, now) != null

    fun isExpired(r: Rule, now: Long = System.currentTimeMillis()): Boolean =
        r.mode == Mode.ONCE && (onceWindow(r)?.let { !at(now).isBefore(it.end) } ?: true)

    /** Próximo início de janela a partir de [after]. */
    fun nextStart(r: Rule, after: Long): ZonedDateTime? {
        val t = at(after)
        return when (r.mode) {
            Mode.ALWAYS -> null
            Mode.ONCE -> onceWindow(r)?.start?.takeIf { !it.isBefore(t) }
            Mode.RECURRING -> (0L..8L).firstNotNullOfOrNull { d ->
                windowOn(r, t.toLocalDate().plusDays(d))?.start?.takeIf { !it.isBefore(t) }
            }
        }
    }

    /** Até quando silenciar ao tocar em "Parar e silenciar". null = apagar a regra (só uma vez). */
    fun silenceUntil(r: Rule, now: Long = System.currentTimeMillis()): Long? = when (r.mode) {
        Mode.ALWAYS -> now + 8 * 3_600_000L
        Mode.ONCE -> null
        Mode.RECURRING -> currentWindow(r, now)?.end?.toInstant()?.toEpochMilli() ?: (now + 8 * 3_600_000L)
    }

    fun silenceLabel(r: Rule, now: Long = System.currentTimeMillis()): String {
        val first = r.name.substringBefore(' ')
        return when (r.mode) {
            Mode.ALWAYS -> "Parar e silenciar $first por 8 h"
            Mode.ONCE -> "Parar e encerrar o alarme de $first"
            Mode.RECURRING -> {
                val until = silenceUntil(r, now) ?: now
                val next = nextStart(r, until)
                if (next == null) "Parar e silenciar $first" else "Parar e silenciar $first até ${whenText(next, now)}"
            }
        }
    }

    // ---------- Linha do tempo ----------

    /** Pode tocar no instante [t]? Junta pausa geral, regra ligada, silêncio do contato e horário. */
    fun canRing(r: Rule, t: Long, s: Settings): Boolean =
        s.enabled && r.enabled && t >= s.pausedUntil && t >= r.silencedUntil && isActive(r, t)

    /** Janelas da regra que encostam em [from, to), em milissegundos. "Sempre" vira uma faixa inteira. */
    fun windows(r: Rule, from: Long, to: Long): List<Pair<Long, Long>> {
        val all = when (r.mode) {
            Mode.ALWAYS -> return listOf(from to to)
            Mode.ONCE -> listOfNotNull(onceWindow(r))
            Mode.RECURRING -> {
                val d0 = at(from).toLocalDate().minusDays(1)
                val d1 = at(to).toLocalDate()
                generateSequence(d0) { it.plusDays(1) }.takeWhile { !it.isAfter(d1) }.mapNotNull { windowOn(r, it) }.toList()
            }
        }
        return all.map { it.start.toInstant().toEpochMilli() to it.end.toInstant().toEpochMilli() }
            .filter { (a, b) -> b > from && a < to }
    }

    fun isNight(t: Long): Boolean = at(t).hour.let { it >= 20 || it < 8 }

    /** Início da faixa de 12 h (Noite 20h–8h, Dia 8h–20h) que contém [t], ou da próxima se [t] não cabe nela. */
    fun bandStart(t: Long, night: Boolean): Long {
        val hour = if (night) 20 else 8
        val d = at(t).toLocalDate()
        return (-1L..1L).map { d.plusDays(it).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli() }
            .first { t < it + 12 * 3_600_000L }
    }

    /** "Mãe e Bruno podem te acordar." */
    fun sentence(names: List<String>): String = when (names.size) {
        0 -> "Ninguém pode te acordar."
        1 -> "Só ${names[0]} pode te acordar."
        2, 3 -> names.dropLast(1).joinToString(", ") + " e ${names.last()} podem te acordar."
        else -> "${names[0]}, ${names[1]} e mais ${names.size - 2} podem te acordar."
    }

    fun minuteOfDay(t: Long): Int = at(t).let { it.hour * 60 + it.minute }
    fun clock(t: Long): String = at(t).let { "%02d:%02d".format(it.hour, it.minute) }
    fun epochDay(t: Long): Long = at(t).toLocalDate().toEpochDay()

    /** "Hoje, 23:40", "Amanhã, 02:00" ou "Sex, 26/12, 23:00". */
    fun momentLabel(t: Long, now: Long = System.currentTimeMillis()): String =
        dayLabel(epochDay(t), now).replaceFirstChar { it.uppercase() } + ", " + clock(t)

    /** "hoje", "amanhã" ou "sex, 26/12". */
    fun dayLabel(epochDay: Long, now: Long = System.currentTimeMillis()): String {
        val today = at(now).toLocalDate().toEpochDay()
        return when (epochDay) {
            today -> "hoje"
            today + 1 -> "amanhã"
            else -> {
                val d = LocalDate.ofEpochDay(epochDay)
                "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, ptBR).removeSuffix(".")}, %02d/%02d".format(d.dayOfMonth, d.monthValue)
            }
        }
    }

    /** Texto curto da linha do contato: "22:00 às 07:00, seg a sex, se insistir". */
    fun rowText(r: Rule, now: Long = System.currentTimeMillis()): String {
        if (!r.enabled) return "Desligado"
        if (r.silencedUntil > now) return "Em silêncio até ${whenText(r.silencedUntil, now)}"
        val base = when (r.mode) {
            Mode.ALWAYS -> "Sempre"
            Mode.RECURRING -> "${hm(r.startMin)} às ${hm(r.endMin)}" + if (r.days.size == 7) "" else ", ${daysText(r.days)}"
            Mode.ONCE -> dayLabel(r.onceDay, now).let { if (it.contains(',')) it else "Só $it" }
                .replaceFirstChar { it.uppercase() } + ", ${hm(r.startMin)} às ${hm(r.endMin)}"
        }
        return base + if (r.insist) ", se insistir" else ""
    }

    // ---------- Textos ----------

    fun hm(min: Int) = "%02d:%02d".format((min / 60) % 24, min % 60)

    fun duration(startMin: Int, endMin: Int): String {
        var d = (endMin - startMin + 1440) % 1440
        if (d == 0) d = 1440
        val h = d / 60
        val m = d % 60
        return if (m == 0) "$h h" else "$h h $m"
    }

    private val dayShort = listOf("seg", "ter", "qua", "qui", "sex", "sáb", "dom")

    fun daysText(days: Set<Int>): String = when {
        days.size == 7 -> "todo dia"
        days == (1..5).toSet() -> "seg a sex"
        days == setOf(6, 7) -> "fim de semana"
        days.isEmpty() -> "nenhum dia"
        else -> days.sorted().joinToString(", ") { dayShort[it - 1] }
    }

    fun dateText(epochDay: Long): String {
        val d = LocalDate.ofEpochDay(epochDay)
        val wd = d.dayOfWeek.getDisplayName(TextStyle.SHORT, ptBR).removeSuffix(".")
        return "$wd ${d.dayOfMonth}/${d.monthValue}"
    }

    fun describe(r: Rule): String = when (r.mode) {
        Mode.ALWAYS -> "sempre"
        Mode.RECURRING -> "${hm(r.startMin)}–${hm(r.endMin)} · ${daysText(r.days)}"
        Mode.ONCE -> "${dateText(r.onceDay)} · ${hm(r.startMin)}–${hm(r.endMin)}"
    }

    /** "22:00", "amanhã 22:00" ou "sex 22:00". */
    fun whenText(t: ZonedDateTime, now: Long = System.currentTimeMillis()): String {
        val today = at(now).toLocalDate()
        val time = "%02d:%02d".format(t.hour, t.minute)
        return when (t.toLocalDate()) {
            today -> time
            today.plusDays(1) -> "amanhã $time"
            else -> "${t.dayOfWeek.getDisplayName(TextStyle.SHORT, ptBR).removeSuffix(".")} $time"
        }
    }

    fun whenText(millis: Long, now: Long = System.currentTimeMillis()) = whenText(at(millis), now)
}

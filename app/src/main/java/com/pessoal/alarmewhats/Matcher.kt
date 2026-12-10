package com.pessoal.alarmewhats

import java.text.Normalizer
import java.util.Locale

/** Compara o remetente da notificação com os contatos cadastrados. */
object Matcher {
    // Caracteres invisíveis que o WhatsApp às vezes coloca em volta de números e nomes.
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    // Ex.: "Fulano (3 mensagens)" -> "Fulano"
    private val countSuffix =
        Regex("\\s*\\(\\d+\\s+(mensagens?|messages?)\\)\\s*$", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")
    private val accents = Regex("\\p{Mn}+")

    fun clean(s: String): String =
        s.replace(invisible, "").replace(countSuffix, "").replace(spaces, " ").trim()

    fun norm(s: String): String =
        Normalizer.normalize(clean(s), Normalizer.Form.NFD)
            .replace(accents, "")
            .lowercase(Locale.ROOT)

    fun digits(s: String) = s.filter { it.isDigit() }

    private fun looksLikeNumber(s: String) = digits(s).length >= 8 && s.none { it.isLetter() }

    private fun sameNumber(a: String, b: String): Boolean {
        val da = digits(a)
        val db = digits(b)
        if (da.length < 8 || db.length < 8) return false
        // Compara os últimos 8 dígitos: aceita com ou sem +55, DDD e o 9 extra.
        return da.takeLast(8) == db.takeLast(8)
    }

    /** Número de telefone contido num identificador do WhatsApp, se houver ("5511...@s.whatsapp.net" -> "5511..."). */
    fun phoneOf(id: String): String? {
        val lower = id.lowercase()
        if (lower.contains("@lid") || lower.contains("@g.us") || lower.contains("@broadcast")) return null
        val d = digits(id.substringBefore('@'))
        return d.takeIf { it.length >= 8 }
    }

    /**
     * [names]: nomes vistos na notificação (como o WhatsApp mostra).
     * [ids]: identificadores do WhatsApp vistos na notificação.
     * Prioridade: identificador igual > número igual (últimos 8 dígitos) > nome igual.
     */
    fun matches(rule: Rule, names: List<String>, ids: List<String>): Boolean {
        if (ids.any { it in rule.waIds }) return true

        val seenNumbers = ids.mapNotNull { phoneOf(it) } + names.filter { looksLikeNumber(it) }
        val ruleNumbers = listOfNotNull(rule.phone, rule.name.takeIf { looksLikeNumber(it) }) +
            rule.waIds.mapNotNull { phoneOf(it) }
        if (seenNumbers.any { s -> ruleNumbers.any { sameNumber(s, it) } }) return true

        return !looksLikeNumber(rule.name) && names.any { norm(it) == norm(rule.name) }
    }

    fun initials(name: String): String {
        val n = clean(name)
        if (n.isEmpty() || n.first() == '+' || n.first().isDigit()) return "#"
        val parts = n.split(' ').filter { it.isNotBlank() && it.first().isLetter() }
        return parts.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { n.take(1).uppercase() }
    }
}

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

    /**
     * [names]: nomes vistos na notificação. [numbers]: números vistos (ex.: identificador do WhatsApp).
     * Nome: igualdade ignorando maiúsculas, acentos e espaços extras. Número: últimos 8 dígitos.
     */
    fun matches(rule: Rule, names: List<String>, numbers: List<String>): Boolean {
        val entry = rule.name
        if (looksLikeNumber(entry)) {
            if ((names + numbers).any { sameNumber(entry, it) }) return true
        } else if (names.any { norm(it) == norm(entry) }) {
            return true
        }
        val phone = rule.phone ?: return false
        return (names.filter { looksLikeNumber(it) } + numbers).any { sameNumber(phone, it) }
    }

    fun initials(name: String): String {
        val n = clean(name)
        if (n.isEmpty() || n.first() == '+' || n.first().isDigit()) return "#"
        val parts = n.split(' ').filter { it.isNotBlank() && it.first().isLetter() }
        return parts.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { n.take(1).uppercase() }
    }
}

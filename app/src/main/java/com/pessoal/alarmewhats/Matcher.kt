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

    private fun norm(s: String): String =
        Normalizer.normalize(clean(s), Normalizer.Form.NFD)
            .replace(accents, "")
            .lowercase(Locale.ROOT)

    private fun digits(s: String) = s.filter { it.isDigit() }

    private fun looksLikeNumber(s: String) =
        digits(s).length >= 8 && s.none { it.isLetter() }

    /**
     * Nome: igualdade ignorando maiúsculas, acentos e espaços extras.
     * Número: compara só os dígitos, aceitando com ou sem +55 / DDD.
     */
    fun matches(entry: String, sender: String): Boolean {
        if (looksLikeNumber(entry)) {
            val d = digits(entry)
            val sd = digits(sender)
            return sd.length >= 8 && (sd.endsWith(d) || d.endsWith(sd))
        }
        return norm(entry) == norm(sender)
    }
}

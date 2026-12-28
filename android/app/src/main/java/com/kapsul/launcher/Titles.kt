package com.kapsul.launcher

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Comparaison des titres de jeux : du nom de fichier d'une ROM à la fiche du jeu. Sans dépendance à Android. */
object Titles {
    private val ROMAN = mapOf(
        "ii" to "2", "iii" to "3", "iv" to "4", "v" to "5", "vi" to "6", "vii" to "7", "viii" to "8", "ix" to "9",
        "xi" to "11", "xii" to "12", "xiii" to "13", "xiv" to "14", "xv" to "15", "xvi" to "16",
    )
    private val TAGS = Regex("[(\\[{][^)\\]}]*[)\\]}]")
    private val MARKS = Regex("\\p{Mn}+")
    private val ARTICLE = Regex(",\\s*(the|a|an|le|la|les|l')(?=\\s*(-|:|$))")
    private val POSSESSIVE = Regex("(?<=\\w)['’](?=s\\b)")
    private val WORDS = Regex("[\\p{L}\\p{N}]+")
    private val DIGITS = Regex("\\d+")
    private const val MIN_SCORE = .84f

    /** « Legend of Lumen, The - Cap (USA).gba » devient « Legend of Lumen, The - Cap ». */
    fun fromFile(fileName: String): String {
        val stem = fileName.substringBeforeLast('.')
        var t = stem.replace(TAGS, " ").replace('_', ' ').trim()
        if (' ' !in t) t = t.replace('.', ' ')
        return t.replace(Regex("\\s+"), " ").trim(' ', '-').ifEmpty { stem }
    }

    /** Forme comparable : sans accents, ponctuation ni articles ; chiffres romains convertis (sauf X, ambigu). */
    fun key(title: String): String {
        val t = Normalizer.normalize(title.replace("œ", "oe").replace("Œ", "oe"), Normalizer.Form.NFKD)
            .replace(MARKS, "").lowercase().replace("&", " and ").replace(ARTICLE, " ").replace(POSSESSIVE, "")
        return WORDS.findAll(t).map { it.value }.filter { it != "the" && it != "version" }
            .joinToString(" ") { ROMAN[it] ?: it }.ifEmpty { t.trim() }
    }

    private fun digits(k: String) = DIGITS.findAll(k).map { it.value }.sorted().toList()

    /**
     * Clé la plus proche de [k] parmi [all], ou null. Un numéro différent est un autre épisode, jamais une faute
     * de frappe. Un titre abrégé (« Tiny Cap ») n'est accepté que s'il ne désigne qu'un seul jeu.
     */
    fun closest(k: String, all: List<String>): String? {
        val nums = digits(k)
        val same = all.filter { digits(it) == nums }
        var best: String? = null
        var score = 0f
        for (c in same) {
            val n = max(c.length, k.length)
            val limit = ((1 - MIN_SCORE) * n).toInt()
            if (abs(c.length - k.length) > limit) continue
            val s = 1f - distance(c, k).toFloat() / n
            if (s >= MIN_SCORE && s > score) { best = c; score = s }
        }
        if (best != null) return best
        val words = k.split(' ').toSet()
        if (words.size < 2) return null
        return same.filter { c -> c.split(' ').containsAll(words) }.distinct().singleOrNull()
    }

    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) cur[j] = min(min(cur[j - 1], prev[j]) + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** Régions à essayer, dans l'ordre : celle du nom de fichier, puis France, Europe, etc. */
    fun regions(fileName: String): List<String> {
        val own = TAGS.findAll(fileName).flatMap { WORDS.findAll(it.value.lowercase()).map { w -> w.value } }.flatMap {
            when (it) {
                "france", "fr" -> listOf("France", "Europe")
                "europe", "e" -> listOf("Europe")
                "usa", "u" -> listOf("North America", "United States")
                "japan", "j" -> listOf("Japan")
                "world", "w" -> listOf("World")
                else -> emptyList()
            }.asSequence()
        }.toList()
        return (own + listOf("France", "Europe", "World", "", "North America", "United States", "Japan")).distinct()
    }
}

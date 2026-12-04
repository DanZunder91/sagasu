package app.sagasu.search

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * ICU transliterator that writes kana (and Hangul, Cyrillic, Greek...) in Latin letters.
 * Kanji are left alone on purpose: ICU only knows their Chinese readings, so 東京 would
 * become "dong jing" instead of "tokyo". Kanji names are found through tags instead.
 */
const val LATIN_TRANSLITERATOR_ID = "[^[:Han:]] Any-Latin; Latin-ASCII"

/** Converts text to Latin letters (see [LATIN_TRANSLITERATOR_ID]). */
fun interface Transliterate {
    fun apply(text: String): String
}

/** Where a searchable text comes from. Weaker sources rank lower. */
enum class TermKind(val weight: Double) {
    /** The name the user gave the app. */
    NAME(1.0),

    /** The app's name as the phone shows it. */
    LABEL(1.0),

    /** A tag the user added. */
    TAG(1.0),

    /** The app's English name, when the phone shows another one. */
    ENGLISH(0.9),

    /** Words from the package name, like "city maps" from org.example.city_maps. */
    PACKAGE(0.6),
}

/** One searchable text, with every form search compares already computed. */
class Term internal constructor(
    val kind: TermKind,
    val text: String,
    /** [TextForms.compact] of the text. */
    val compact: String,
    /** The text in Latin letters, compacted: "カメラ" -> "kamera". */
    val latin: String,
    /** [TextForms.loose] of [latin]. */
    val loose: String,
    internal val words: List<String>,
    internal val latinWords: List<String>,
    internal val looseWords: List<String>,
) {
    /** True when the text has kana or another non-Latin script that search also reads as romaji. */
    val hasRomaji: Boolean get() = latin != compact

    /** [latin] when it is all ASCII, e.g. "kamera"; null when it still holds kanji. */
    val romaji: String? get() = latin.takeIf { hasRomaji && it.all { c -> c.code < 0x80 } }
}

class Query internal constructor(val compact: String, val latin: String, val loose: String)

/** Why an item matched: the best term, its score and whether romaji made the match. */
data class Match(val term: Term, val score: Int, val viaRomaji: Boolean)

data class Hit<T>(val item: T, val match: Match)

class SearchEngine(private val transliterate: Transliterate) {

    private val terms = ConcurrentHashMap<String, Term>()

    /** The [Term] for [text]; cached, since the same names are indexed again and again. */
    fun term(kind: TermKind, text: String): Term =
        terms.getOrPut(kind.name + '\u0000' + text) { buildTerm(kind, text) }

    fun prepare(query: String): Query? {
        val compact = TextForms.compact(query)
        if (compact.isEmpty()) return null
        val latin = latin(query)
        return Query(compact, latin, TextForms.loose(latin))
    }

    /** The best match among [terms], or null when none matches. */
    fun match(terms: List<Term>, query: Query): Match? {
        var best: Match? = null
        for (term in terms) {
            val m = matchTerm(term, query) ?: continue
            if (best == null || m.score > best.score) best = m
        }
        return best
    }

    /**
     * Items matching [query], best first. Equal scores keep the order of [items], so callers
     * pass them pre-sorted by how they want ties broken (e.g. most used first).
     */
    fun <T> search(query: String, items: List<T>, termsOf: (T) -> List<Term>): List<Hit<T>> {
        val q = prepare(query) ?: return emptyList()
        return items
            .mapNotNull { item -> match(termsOf(item), q)?.let { Hit(item, it) } }
            .sortedByDescending { it.match.score }
    }

    /** [text] in Latin letters, compacted. Long-vowel marks are dropped: スーパー -> "supa". */
    fun latin(text: String): String {
        val cleaned = TextForms.base(text).filterNot { it in LONG_VOWEL_MARKS }
        val converted = if (cleaned.all { it.code < 0x80 }) cleaned else transliterate.apply(cleaned)
        return TextForms.compact(converted)
    }

    private fun buildTerm(kind: TermKind, text: String): Term {
        val words = TextForms.words(text).map(TextForms::compact).filter { it.isNotEmpty() }
        val latinWords = words.map(::latin)
        val latin = latin(text)
        return Term(
            kind = kind,
            text = text,
            compact = TextForms.compact(text),
            latin = latin,
            loose = TextForms.loose(latin),
            words = words,
            latinWords = latinWords,
            looseWords = latinWords.map(TextForms::loose),
        )
    }

    private fun matchTerm(term: Term, q: Query): Match? {
        // A few letters inside a package name match almost anything: ask for more.
        val minContains = if (term.kind == TermKind.PACKAGE) 4 else 2
        val direct = score(term.compact, term.words, q.compact, minContains)
        val romaji = score(term.latin, term.latinWords, q.latin, minContains)?.minus(5)
        val loose = if (q.loose.length >= 2) {
            score(term.loose, term.looseWords, q.loose, minContains)?.minus(15)
        } else {
            null
        }
        val best = listOfNotNull(direct, romaji, loose).maxOrNull() ?: return null
        val viaRomaji = term.hasRomaji && (direct == null || best > direct)
        return Match(term, (best * term.kind.weight).roundToInt(), viaRomaji)
    }

    private fun score(text: String, words: List<String>, q: String, minContains: Int): Int? = when {
        q.isEmpty() || text.isEmpty() -> null
        text == q -> 100
        text.startsWith(q) -> 90
        words.any { it.startsWith(q) } -> 80
        q.length >= minContains && text.contains(q) -> 60
        else -> null
    }

    private companion object {
        const val LONG_VOWEL_MARKS = "ー〜～"
    }
}

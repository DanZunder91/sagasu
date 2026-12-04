package app.sagasu.data

import app.sagasu.search.Hit
import app.sagasu.search.SearchEngine
import app.sagasu.search.Term
import app.sagasu.search.TermKind
import java.text.Collator
import java.util.Locale

/** An app with the user's settings applied and its search terms ready. */
class IndexedApp(
    val entry: AppEntry,
    /** The custom name if there is one, else the app's own name. */
    val name: String,
    val customName: String?,
    val tags: List<String>,
    val launches: Int,
    val terms: List<Term>,
    /** The term for [name]; its romaji is shown under kana names. */
    val nameTerm: Term,
    internal val sortKey: String,
)

class AppIndex(
    /**
     * A–Z, with kana names sorted by their romaji (カメラ under K) and kanji names by their tag or
     * English name; names with no Latin spelling come last.
     */
    val alphabetical: List<IndexedApp>,
    /** Most launched first, then A–Z: the tie-break order for search results. */
    val byUsage: List<IndexedApp>,
) {
    fun search(engine: SearchEngine, query: String): List<Hit<IndexedApp>> =
        engine.search(query, byUsage) { it.terms }

    fun frequent(count: Int): List<IndexedApp> = byUsage.filter { it.launches > 0 }.take(count)

    companion object {
        val EMPTY = AppIndex(emptyList(), emptyList())

        fun build(engine: SearchEngine, apps: List<AppEntry>, data: UserData): AppIndex {
            val items = apps.map { app ->
                val custom = data.names[app.key]
                val tags = data.tags[app.key].orEmpty()
                val nameTerm = engine.term(if (custom != null) TermKind.NAME else TermKind.LABEL, custom ?: app.label)
                val terms = buildList {
                    add(nameTerm)
                    if (custom != null) add(engine.term(TermKind.LABEL, app.label))
                    tags.forEach { add(engine.term(TermKind.TAG, it)) }
                    app.englishLabel?.let { add(engine.term(TermKind.ENGLISH, it)) }
                    if (app.packageWords.isNotEmpty()) add(engine.term(TermKind.PACKAGE, app.packageWords))
                }
                // Sort kanji names by a tag or English name when they have one, else by romaji.
                val sortKey = listOfNotNull(
                    nameTerm.latin,
                    tags.firstOrNull()?.let(engine::latin),
                    app.englishLabel?.let(engine::latin),
                ).firstOrNull(::startsLatin) ?: nameTerm.latin
                IndexedApp(app, custom ?: app.label, custom, tags, data.launches[app.key] ?: 0, terms, nameTerm, sortKey)
            }
            // A–Z first, then names with no Latin spelling at all (kanji without a tag), in any locale.
            val collator = Collator.getInstance(Locale.getDefault())
            val alphabetical = items.sortedWith(
                compareBy<IndexedApp> { if (startsLatin(it.sortKey)) 0 else 1 }
                    .thenComparator { a, b -> collator.compare(a.sortKey, b.sortKey) },
            )
            val byUsage = alphabetical.sortedByDescending { it.launches }
            return AppIndex(alphabetical, byUsage)
        }

        private fun startsLatin(text: String) = text.isNotEmpty() && text[0].code < 0x80
    }
}

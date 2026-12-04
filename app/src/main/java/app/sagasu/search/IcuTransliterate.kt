package app.sagasu.search

import android.icu.text.Transliterator

/** [Transliterate] backed by the ICU copy built into Android (API 29+). */
class IcuTransliterate : Transliterate {
    private val transliterator by lazy { Transliterator.getInstance(LATIN_TRANSLITERATOR_ID) }

    // ICU transliterators are not documented as thread-safe; indexing and typing can overlap.
    @Synchronized
    override fun apply(text: String): String = transliterator.transliterate(text)
}

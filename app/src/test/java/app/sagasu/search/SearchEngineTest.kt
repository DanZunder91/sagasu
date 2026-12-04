package app.sagasu.search

import com.ibm.icu.text.Transliterator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {

    private val icu = Transliterator.getInstance(LATIN_TRANSLITERATOR_ID)
    private val engine = SearchEngine { icu.transliterate(it) }

    private class App(val id: String, val terms: List<Term>)

    private fun app(id: String, label: String, vararg extra: Pair<TermKind, String>) =
        App(id, listOf(engine.term(TermKind.LABEL, label)) + extra.map { (k, t) -> engine.term(k, t) })

    private val apps = listOf(
        app("camera", "カメラ"),
        app("super", "スーパーマーケット"),
        app("memo", "ひらがなメモ"),
        app("navi", "東京ナビ"),
        app("weather", "天気予報", TermKind.TAG to "tenki", TermKind.TAG to "weather"),
        app("wallet", "モバイルWallet", TermKind.PACKAGE to "example mobilewallet"),
        app("maps", "City Maps", TermKind.PACKAGE to "city maps"),
        app("settings", "設定", TermKind.ENGLISH to "Settings", TermKind.PACKAGE to "settings"),
        app("ticket", "チケット"),
        app("browser", "Browser"),
        app("photos", "フォト", TermKind.NAME to "My Photos"),
        app("notes", "ＮＯＴＥＳ"),
    )

    private fun search(q: String) = engine.search(q, apps) { it.terms }.map { it.item.id }

    private fun assertFirst(expected: String, vararg queries: String) {
        for (q in queries) assertEquals("query \"$q\" -> ${search(q)}", expected, search(q).firstOrNull())
    }

    @Test fun katakanaIsFoundByRomaji() = assertFirst("camera", "kamera", "kame", "KAMERA")

    @Test fun longVowelsCanBeTypedAnyWay() =
        assertFirst("super", "supa", "suupaa", "supaa", "supamaketto", "maketto")

    @Test fun hiraganaIsFoundByRomaji() = assertFirst("memo", "hiragana", "hiraganamemo")

    @Test fun kanaQueriesMatchEitherKana() {
        assertFirst("camera", "かめら", "カメラ", "ｶﾒﾗ")
        assertFirst("memo", "ヒラガナ")
    }

    @Test fun smallTsuAndHepburnSpellings() = assertFirst("ticket", "chiketto", "tiketto", "chiketo")

    @Test fun kanjiAreFoundByTags() = assertFirst("weather", "tenki", "ten", "weather")

    @Test fun kanjiAreNotReadAsChinese() {
        assertEquals(emptyList<String>(), search("dongjing"))
        assertEquals(emptyList<String>(), search("tokyo"))
        assertFirst("navi", "nabi", "東京")
    }

    @Test fun latinWordInsideJapaneseName() = assertFirst("wallet", "wallet", "wal")

    @Test fun englishNameAndPackageName() = assertFirst("settings", "settings", "sett", "設定")

    @Test fun wordStartsBeatInnerMatches() = assertFirst("maps", "ma", "maps")

    @Test fun customName() = assertFirst("photos", "my", "photos", "foto")

    @Test fun fullWidthLatin() = assertFirst("notes", "notes", "NOTES")

    @Test fun exactNameWins() = assertFirst("browser", "browser", "bro")

    @Test fun blankQueryFindsNothing() {
        assertTrue(search("").isEmpty())
        assertTrue(search("  -  ").isEmpty())
    }

    @Test fun matchSaysWhenRomajiWasUsed() {
        val hit = engine.search("kamera", apps) { it.terms }.first()
        assertTrue(hit.match.viaRomaji)
        assertEquals("kamera", hit.match.term.romaji)
    }

    @Test fun looseSpellingsFoldTogether() {
        assertEquals(TextForms.loose("tokyo"), TextForms.loose("toukyou"))
        assertEquals(TextForms.loose("tokyo"), TextForms.loose("tookyoo"))
        assertEquals(TextForms.loose("shinbun"), TextForms.loose("shimbun"))
        assertEquals(TextForms.loose("ja"), TextForms.loose("jya"))
        assertEquals(TextForms.loose("shi"), TextForms.loose("si"))
    }

    @Test fun wordsSplitAtScriptsAndCamelCase() {
        assertEquals(listOf("モバイル", "Wallet"), TextForms.words("モバイルWallet"))
        assertEquals(listOf("Photo", "Book"), TextForms.words("PhotoBook"))
        assertEquals(listOf("City", "Maps"), TextForms.words("City Maps"))
        assertEquals(listOf("スーパーマーケット"), TextForms.words("スーパーマーケット"))
    }
}

package app.sagasu.search

import java.text.Normalizer
import java.util.Locale

/** The normalized spellings that search compares. */
object TextForms {

    /** NFKC (full-width "ＡＢＣ" -> "ABC", half-width "ｶﾒﾗ" -> "カメラ") and lower case. */
    fun base(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    /**
     * Letters and digits only, with katakana folded into hiragana, so that "City Maps" becomes
     * "citymaps" and "カメラ" and "かめら" are the same text.
     */
    fun compact(text: String): String {
        val s = base(text)
        val out = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch in KATAKANA_FIRST..KATAKANA_LAST -> out.append(ch - KATAKANA_TO_HIRAGANA)
                ch.isLetterOrDigit() -> out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * Folds the usual romaji spelling differences together, so that "toukyou", "tookyoo" and
     * "tokyo" match, as do "shi"/"si", "tsu"/"tu", "ja"/"jya"/"zya", "chiketto"/"tiketo" and
     * "shinbun"/"shimbun". Applied to both sides of a comparison, so it never has to be "right".
     */
    fun loose(latin: String): String {
        var s = latin
        for ((from, to) in SPELLINGS) s = s.replace(from, to)
        s = M_BEFORE_LABIAL.replace(s, "n")
        s = s.replace("ou", "o")
        s = REPEATED_VOWEL.replace(s, "$1")
        return REPEATED_CONSONANT.replace(s, "$1")
    }

    /**
     * Splits a name into words at spaces and punctuation, at camel case ("PhotoBook" -> Photo, Book)
     * and where Latin letters meet Japanese ("モバイルWallet" -> モバイル, Wallet).
     */
    fun words(text: String): List<String> {
        val s = Normalizer.normalize(text, Normalizer.Form.NFKC)
        val words = ArrayList<String>()
        val current = StringBuilder()
        var lastWasLatin: Boolean? = null
        var lastWasLower = false

        fun flush() {
            if (current.isNotEmpty()) words += current.toString()
            current.setLength(0)
            lastWasLatin = null
            lastWasLower = false
        }

        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            i += Character.charCount(cp)
            if (!Character.isLetterOrDigit(cp)) {
                flush()
                continue
            }
            val script = Character.UnicodeScript.of(cp)
            val hasScript = script != Character.UnicodeScript.COMMON &&
                script != Character.UnicodeScript.INHERITED
            val isLatin = script == Character.UnicodeScript.LATIN
            val scriptChange = hasScript && lastWasLatin != null && lastWasLatin != isLatin
            val camelHump = lastWasLower && Character.isUpperCase(cp)
            if (scriptChange || camelHump) flush()
            current.appendCodePoint(cp)
            if (hasScript) lastWasLatin = isLatin
            lastWasLower = Character.isLowerCase(cp)
        }
        flush()
        return words
    }

    private const val KATAKANA_FIRST = 'ァ' // ァ
    private const val KATAKANA_LAST = 'ヶ' // ヶ
    private const val KATAKANA_TO_HIRAGANA = 0x60

    private val SPELLINGS = listOf(
        "tsu" to "tu",
        "shi" to "si", "sh" to "sy",
        "chi" to "ti", "ch" to "ty",
        "ji" to "zi", "j" to "zy",
        "fu" to "hu",
    )
    private val M_BEFORE_LABIAL = Regex("m(?=[bp])")
    private val REPEATED_VOWEL = Regex("([aeiou])\\1+")
    private val REPEATED_CONSONANT = Regex("([bcdfghjklmnpqrstvwxyz])\\1+")
}

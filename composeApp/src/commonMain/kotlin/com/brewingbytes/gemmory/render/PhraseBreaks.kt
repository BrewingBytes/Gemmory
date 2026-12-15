package com.brewingbytes.gemmory.render

/**
 * Japanese phrase breaks in common code (T65, docs/todos.md "Japanese phrase breaks on iOS"): BudouX's parser
 * (google/budoux, Apache-2.0) over its Japanese model ([BUDOUX_JA]). Compose on iOS has no phrase breaks, so [layOut]
 * joins each phrase with word joiners before layout; the text draws the same, since a word joiner has no width. Against
 * Android 13+'s phrase breaks (`goldens/renderer/ja-wrap.txt`, a Japanese text locale) iOS breaks 194 of the 196 rows
 * alike; the two left differ in the plain breaks inside a phrase too long for its line (`GoldenIosTest`).
 */
object PhraseBreaks {
    /** U+2060 WORD JOINER: no line break on either side, and nothing drawn. */
    const val JOINER = '\u2060'

    private val model: Map<String, Map<String, Int>> by lazy { parse(BUDOUX_JA) }
    private val total: Int by lazy { model.values.sumOf { it.values.sum() } }

    /**
     * The UTF-16 offsets in [text] where a phrase starts, after the first: BudouX's `parseBoundaries`. Never inside a
     * surrogate pair, or before a combining mark, a variation selector or either side of a zero width joiner.
     */
    fun boundaries(text: String): List<Int> {
        val chars = ArrayList<String>()
        val offsets = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val size = if (text[i].isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) 2 else 1
            val ch = text.substring(i, i + size)
            if (ch !in INVISIBLE) {
                chars += ch
                offsets += i
            }
            i += size
        }
        val result = ArrayList<Int>()
        for (k in 1 until chars.size) {
            var score = -total
            if (k > 2) {
                score += 2 * get("UW1", chars[k - 3])
                score += 2 * get("TW1", chars[k - 3] + chars[k - 2] + chars[k - 1])
            }
            if (k > 1) {
                score += 2 * get("UW2", chars[k - 2])
                score += 2 * get("BW1", chars[k - 2] + chars[k - 1])
                score += 2 * get("TW2", chars[k - 2] + chars[k - 1] + chars[k])
            }
            score += 2 * get("UW3", chars[k - 1])
            score += 2 * get("UW4", chars[k])
            score += 2 * get("BW2", chars[k - 1] + chars[k])
            if (k + 1 < chars.size) {
                score += 2 * get("UW5", chars[k + 1])
                score += 2 * get("BW3", chars[k] + chars[k + 1])
                score += 2 * get("TW3", chars[k - 1] + chars[k] + chars[k + 1])
            }
            if (k + 2 < chars.size) {
                score += 2 * get("UW6", chars[k + 2])
                score += 2 * get("TW4", chars[k] + chars[k + 1] + chars[k + 2])
            }
            if (score > 0 && !continuesCluster(chars, offsets, k)) result += offsets[k]
        }
        return result
    }

    /**
     * [text] with a [JOINER] between every two characters of a phrase, so a line breaks only between phrases. Not
     * next to whitespace, where a line may still break, nor inside a surrogate pair.
     */
    fun glue(text: String): String = glue(text, emptySet())

    /** [glue], leaving the phrases that start at [loose] unglued: they break as plain text does. */
    fun glue(text: String, loose: Set<Int>): String {
        if (JOINER in text) return glue(text.replace(JOINER.toString(), ""), loose)
        if (text.length < 2) return text
        val starts = phraseStarts(text)
        val out = StringBuilder(text.length * 2)
        var phrase = 0
        for (i in text.indices) {
            if (phrase + 1 < starts.size && starts[phrase + 1] == i) phrase++
            val inside = i > 0 && starts[phrase] != i && starts[phrase] !in loose
            if (inside && !text[i].isLowSurrogate() && !text[i - 1].isWhitespace() && !text[i].isWhitespace()) {
                out.append(JOINER)
            }
            out.append(text[i])
        }
        return out.toString()
    }

    /** An offset in [glued] (from [glue]) as the offset in the text it was made from. */
    fun unglue(glued: String, offset: Int): Int {
        var joiners = 0
        for (i in 0 until offset.coerceAtMost(glued.length)) if (glued[i] == JOINER) joiners++
        return offset - joiners
    }

    /** Where each phrase of [text] starts: 0, then [boundaries]. */
    fun phraseStarts(text: String): List<Int> = listOf(0) + boundaries(text)

    /**
     * [text] glued and laid out by [measure], as Android lays out a Japanese title: a phrase too long for a line breaks
     * at the plain opportunities inside it (ICU's phrase breaks fall back to its line breaks there), so a phrase that a
     * line starts inside of is unglued and the text laid out again. Returns the text laid out and its layout.
     */
    fun <L> layOut(text: String, measure: (String) -> L, lineStarts: (L) -> List<Int>): Pair<String, L> {
        val starts = phraseStarts(text)
        val loose = HashSet<Int>()
        while (true) {
            val glued = glue(text, loose)
            val layout = measure(glued)
            val split = lineStarts(layout).asSequence().map { unglue(glued, it) }
                .map { offset -> starts.last { it <= offset } to offset }
                .firstOrNull { (phrase, offset) -> phrase != offset && phrase !in loose }
                ?: return glued to layout
            loose += split.first
        }
    }

    private fun get(feature: String, key: String): Int = model[feature]?.get(key) ?: 0

    /** BudouX's `continuesCluster`, for the characters a Japanese title can hold. */
    private fun continuesCluster(chars: List<String>, offsets: List<Int>, k: Int): Boolean {
        if (offsets[k - 1] + chars[k - 1].length != offsets[k]) return false
        val ch = chars[k]
        if (ch == ZWJ || chars[k - 1] == ZWJ) return true
        if (ch.length == 2) {
            val cp = 0x10000 + ((ch[0].code - 0xD800) shl 10) + (ch[1].code - 0xDC00)
            if (cp in 0x1F1E6..0x1F1FF) {
                var j = k - 1
                while (j >= 0 && chars[j].length == 2 && regional(chars[j]) && offsets[j] + 2 == offsets[j + 1]) j--
                return (k - j) % 2 == 0
            }
            return cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F || cp in 0xE0100..0xE01EF
        }
        val c = ch[0]
        if (c.code < 0x300) return c == '\n' && chars[k - 1] == "\r"
        if (c.code in 0x4E00..0x9FFF) return false
        if (c.code in EXTEND_NOT_MARK || c.code in 0xFE00..0xFE0F) return true
        return c.category == CharCategory.NON_SPACING_MARK ||
            c.category == CharCategory.COMBINING_SPACING_MARK ||
            c.category == CharCategory.ENCLOSING_MARK
    }

    private fun regional(ch: String): Boolean =
        (0x10000 + ((ch[0].code - 0xD800) shl 10) + (ch[1].code - 0xDC00)) in 0x1F1E6..0x1F1FF

    /** The model's JSON: `{"UW1":{"い":-76,…},…}`, no escapes (checked by `PhraseBreaksTest`). */
    private fun parse(json: String): Map<String, Map<String, Int>> {
        val result = HashMap<String, Map<String, Int>>()
        var i = json.indexOf('{') + 1
        fun string(): String {
            val start = json.indexOf('"', i) + 1
            val end = json.indexOf('"', start)
            i = end + 1
            return json.substring(start, end)
        }
        while (true) {
            val feature = string()
            i = json.indexOf('{', i) + 1
            val entries = HashMap<String, Int>()
            while (true) {
                val key = string()
                val colon = json.indexOf(':', i)
                var end = colon + 1
                while (json[end] == '-' || json[end].isDigit()) end++
                entries[key] = json.substring(colon + 1, end).toInt()
                i = end
                if (json[i] == '}') break
                i++ // ','
            }
            result[feature] = entries
            i++ // '}'
            if (json[i] == '}') break
            i++ // ','
        }
        return result
    }

    private const val ZWJ = "\u200D"

    /** ZWNJ, Thai and Lao SARA AM, the halfwidth katakana sound marks: BudouX's `EXTEND_NOT_MARK`. */
    private val EXTEND_NOT_MARK = setOf(0x200C, 0x0E33, 0x0EB3, 0xFF9E, 0xFF9F)

    /** BudouX's `invisible_format_chars` (U+200B), and our [JOINER], so glued text segments as the plain text. */
    private val INVISIBLE = setOf("\u200B", "\u2060")
}

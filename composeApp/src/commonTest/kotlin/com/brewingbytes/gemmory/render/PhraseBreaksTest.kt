package com.brewingbytes.gemmory.render

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** [PhraseBreaks] against BudouX itself (the Python package, 0.10.5, `load_default_japanese_parser().parse`). */
class PhraseBreaksTest {
    private fun phrases(text: String): List<String> {
        val cuts = listOf(0) + PhraseBreaks.boundaries(text) + text.length
        return cuts.zipWithNext { a, b -> text.substring(a, b) }
    }

    @Test
    fun readmeExample() = assertEquals(listOf("今日は", "天気です。"), phrases("今日は天気です。"))

    /** Every bundled picture's Japanese title (the titles of `goldens/renderer/ja-wrap.txt`), as BudouX splits it. */
    @Test
    fun bundledTitlesSplitAsBudouX() {
        val wrong = TITLES.filter { (title, expected) -> phrases(title) != expected }.map { (title, expected) -> "$title: $expected → ${phrases(title)}" }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun glueJoinsInsidePhrasesOnly() {
        val glued = PhraseBreaks.glue("今日は天気です。")
        val j = PhraseBreaks.JOINER
        assertEquals("今${j}日${j}は天${j}気${j}で${j}す${j}。", glued)
        assertEquals(glued, PhraseBreaks.glue(glued), "gluing twice changes nothing")
        assertEquals(3, PhraseBreaks.unglue(glued, glued.indexOf('天')))
        assertEquals(8, PhraseBreaks.unglue(glued, glued.length))
    }

    @Test
    fun spacesAndSurrogatesStayBreakable() {
        val glued = PhraseBreaks.glue("ゴッホ 星月夜 🌻")
        assertFalse(" ${PhraseBreaks.JOINER}" in glued || "${PhraseBreaks.JOINER} " in glued, glued)
        val emoji = glued.indexOf("🌻")
        assertEquals("🌻", glued.substring(emoji, emoji + 2), "no joiner inside a surrogate pair")
        assertEquals("", PhraseBreaks.glue(""))
        assertEquals("a", PhraseBreaks.glue("a"))
    }

    /**
     * A phrase longer than a line is unglued and broken plainly, as Android's ICU does; the others stay glued. The
     * "layout" here fits 6 characters a line, breaks at the last place no joiner forbids, and between any two
     * characters when there's none, as Skia does.
     */
    @Test
    fun aPhraseTooLongForALineBreaksPlainly() {
        fun lines(glued: String): List<Int> {
            val at = glued.indices.filter { glued[it] != PhraseBreaks.JOINER }
            val breakable = at.map { it > 0 && glued[it - 1] != PhraseBreaks.JOINER }
            val starts = mutableListOf(0)
            var line = 0
            while (at.size - line > 6) {
                line = (line + 1..line + 6).lastOrNull { breakable[it] } ?: (line + 6)
                starts += at[line]
            }
            return starts
        }
        val title = "アール・デコの孔雀" // phrases: アール・デコの|孔雀
        val (glued, starts) = PhraseBreaks.layOut(title, ::lines) { it }
        assertEquals(listOf(0, 6), starts.map { PhraseBreaks.unglue(glued, it) })
        assertFalse(PhraseBreaks.JOINER in glued.substring(0, glued.indexOf('孔')), "the long phrase is unglued: $glued")
        assertEquals("孔${PhraseBreaks.JOINER}雀", glued.substring(glued.indexOf('孔')), "the short one stays glued")
        val (short, shortStarts) = PhraseBreaks.layOut("今日は天気です。", ::lines) { it }
        assertEquals(listOf(0, 3), shortStarts.map { PhraseBreaks.unglue(short, it) }, "phrases that fit break between them")
    }

    /** The model is read whole: BudouX's ja.json has these 13 features, and no escapes our reader would miss. */
    @Test
    fun modelReadsWhole() {
        assertFalse('\\' in BUDOUX_JA)
        val features = Regex("\"([A-Z]W\\d)\":\\{").findAll(BUDOUX_JA).map { it.groupValues[1] }.toList()
        assertEquals(listOf("UW3", "UW4", "UW5", "UW2", "UW1", "UW6", "BW2", "BW1", "TW1", "TW2", "BW3", "TW4", "TW3"), features)
        assertEquals(1649, Regex("\":-?\\d+").findAll(BUDOUX_JA).count())
    }

    private companion object {
        val TITLES = listOf(
        "さくらんぼとミルク差し" to listOf("さくらんぼと", "ミルク差し"),
        "ひなげしの野原" to listOf("ひなげしの", "野原"),
        "ひまわり" to listOf("ひまわり"),
        "アヌシー湖" to listOf("アヌシー湖"),
        "アール・デコの孔雀" to listOf("アール・デコの", "孔雀"),
        "アール・デコの日の出" to listOf("アール・デコの", "日の", "出"),
        "イアの眺め" to listOf("イアの", "眺め"),
        "オレンジとレモン" to listOf("オレンジと", "レモン"),
        "オーロラ" to listOf("オーロラ"),
        "コーラルの曼荼羅" to listOf("コーラルの", "曼荼羅"),
        "ゴールデンアワー" to listOf("ゴールデンアワー"),
        "サントリーニのテラス" to listOf("サントリーニの", "テラス"),
        "シャモニー" to listOf("シャモニー"),
        "ステンドグラスの曼荼羅" to listOf("ステンドグラスの", "曼荼羅"),
        "チューリップの花束" to listOf("チューリップの", "花束"),
        "チューリップ畑" to listOf("チューリップ畑"),
        "トスカーナの丘" to listOf("トスカーナの", "丘"),
        "ビーチの小屋" to listOf("ビーチの", "小屋"),
        "ブーゲンビリアの小道" to listOf("ブーゲンビリアの", "小道"),
        "マカロン" to listOf("マカロン"),
        "ラベンダーとフッド山" to listOf("ラベンダーと", "フッド山"),
        "ラベンダーの畝" to listOf("ラベンダーの", "畝"),
        "リビエラのホテル" to listOf("リビエラの", "ホテル"),
        "冬" to listOf("冬"),
        "印象・日の出" to listOf("印象・日の", "出"),
        "夕日の帆" to listOf("夕日の", "帆"),
        "夕暮れのベネチア" to listOf("夕暮れの", "ベネチア"),
        "山の湖" to listOf("山の", "湖"),
        "市場の屋台" to listOf("市場の", "屋台"),
        "接吻" to listOf("接吻"),
        "日本庭園" to listOf("日本庭園"),
        "星月夜" to listOf("星月夜"),
        "桜の川" to listOf("桜の", "川"),
        "梅の庭" to listOf("梅の", "庭"),
        "灯台" to listOf("灯台"),
        "熱気球" to listOf("熱気球"),
        "白樺の森" to listOf("白樺の", "森"),
        "睡蓮" to listOf("睡蓮"),
        "神奈川沖浪裏" to listOf("神奈川沖浪裏"),
        "秋の道" to listOf("秋の", "道"),
        "芍薬" to listOf("芍薬"),
        "花の曼荼羅" to listOf("花の", "曼荼羅"),
        "花咲くアーモンドの木" to listOf("花咲く", "アーモンドの", "木"),
        "茶トラの猫" to listOf("茶トラの", "猫"),
        "草原のコテージ" to listOf("草原の", "コテージ"),
        "赤い手こぎボート" to listOf("赤い", "手こぎボート"),
        "金色の子犬" to listOf("金色の", "子犬"),
        "霧の桟橋" to listOf("霧の", "桟橋"),
        "青いタイルとレモン" to listOf("青い", "タイルと", "レモン"),
        )
    }
}

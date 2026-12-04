package io.github.immidi.typewriterime.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class EngineUnitTest {

    companion object {
        private lateinit var lexicon: LexiconRepository

        @JvmStatic
        @BeforeClass
        fun setupLexicon() {
            lexicon = LexiconRepository()
            val candidates = listOf(
                File("src/main/assets"),
                File("app/src/main/assets")
            )
            val assetsDir = candidates.firstOrNull { File(it, "zh_phrases.tsv").exists() }
                ?: error("Could not find generated TSV lexicon assets from ${File(".").absolutePath}")
            lexicon.loadFromDirectory(assetsDir)
            assertTrue("Lexicon should be loaded", lexicon.isLoaded)
        }
    }

    @Test
    fun testEnglishHeroCandidatesSwiMatchesReference() {
        val controller = InputController(lexicon)
        controller.setMode(InputMode.EN_QWERTY)
        var res = controller.onLetterInput('s')
        res = controller.onLetterInput('w')
        res = controller.onLetterInput('i')

        val cands = res.decodeResult.candidates
        assertTrue("Should return at least 3 candidates for 'swi'", cands.size >= 3)
        assertEquals("\"swi\"", cands[0].displayLabel)
        assertEquals("swim", cands[1].text)
        assertEquals("swing", cands[2].text)
    }

    @Test
    fun testChineseFullPinyinAndSentenceStitching() {
        val decoder = ChineseDecoder(lexicon, UserHistoryStore())

        val helloWorld = decoder.decode("nihaoshijie")
        assertTrue(
            "Expected '你好世界' in top candidates, got ${helloWorld.candidates.take(5).map { it.text }}",
            helloWorld.candidates.take(3).any { it.text == "你好世界" }
        )

        val weather = decoder.decode("jintiantianqizhenhao")
        assertTrue(
            "Expected stitched sentence '今天天气真好', got ${weather.candidates.take(5).map { it.text }}",
            weather.candidates.take(3).any { it.text == "今天天气真好" }
        )
    }

    @Test
    fun testChineseJianpinAbbreviations() {
        val decoder = ChineseDecoder(lexicon, UserHistoryStore())

        val nh = decoder.decode("nh")
        assertTrue(
            "Expected '你好' for Jianpin 'nh', got ${nh.candidates.take(6).map { it.text }}",
            nh.candidates.take(5).any { it.text == "你好" }
        )

        val dzj = decoder.decode("dzj")
        assertTrue(
            "Expected '打字机' for Jianpin 'dzj', got ${dzj.candidates.take(6).map { it.text }}",
            dzj.candidates.take(5).any { it.text == "打字机" }
        )
    }

    @Test
    fun testXiaoheShuangpinDecoding() {
        val (syls, _) = ShuangpinMapper.decodeToSyllables("nihc", ShuangpinScheme.XIAOHE)
        assertEquals(listOf("ni", "hao"), syls)

        val decoder = ChineseDecoder(lexicon, UserHistoryStore())
        val decoded = decoder.decode("nihc", ShuangpinScheme.XIAOHE)
        assertEquals("你好", decoded.candidates.firstOrNull()?.text)
    }

    @Test
    fun testT9ChineseDecoding() {
        val decoder = T9Decoder(lexicon, UserHistoryStore())
        val res = decoder.decode("64426")
        assertTrue(
            "Expected '你好' for T9 '64426', got ${res.candidates.take(6).map { it.text }}",
            res.candidates.take(4).any { it.text == "你好" }
        )
        assertTrue("Should produce T9 syllable filter chips", res.t9SyllableFilters.contains("ni"))
    }

    @Test
    fun testPartialCandidateSelectionLeavesRemainingPinyin() {
        val controller = InputController(lexicon)
        controller.setMode(InputMode.ZH_FULL_PINYIN)
        var last = InputActionResult()
        for (ch in "jintiantianqi") {
            last = controller.onLetterInput(ch)
        }
        val jintian = last.decodeResult.candidates.firstOrNull { it.text == "今天" }
        assertTrue("Expected partial candidate '今天'", jintian != null)

        val afterPick = controller.onCandidateSelected(jintian!!)
        assertEquals("今天", afterPick.commitText)
        assertEquals("tianqi", controller.rawComposing)
        assertTrue(
            "Remaining buffer should decode to '天气', got ${afterPick.decodeResult.candidates.take(4).map { it.text }}",
            afterPick.decodeResult.candidates.take(3).any { it.text == "天气" }
        )
    }

    @Test
    fun testDynamicNextLetterBoosts() {
        val controller = InputController(lexicon)
        controller.setMode(InputMode.EN_QWERTY)
        controller.onLetterInput('s')
        controller.onLetterInput('w')
        controller.onLetterInput('i')
        val boosts = controller.getNextLetterBoosts()
        assertTrue("After 'swi', 'm'/'n'/'t' should be boosted", boosts.containsKey('m') || boosts.containsKey('n'))
    }
}

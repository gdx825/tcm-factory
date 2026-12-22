package com.tcmfactory.core.reader

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 内置古籍回归测试。
 *
 * 古籍正文随 APK 分发，首启时走「TextCleaner 清洗 → ChapterSplitter 切分」入库。
 * 这里直接对资源文件跑同一套管线，锁住每本书的篇数与结构识别结果，
 * 防止后续替换底本时把篇名改坏、导致目录只剩一两章甚至退化成按字数切分。
 */
class BundledBooksTest {

    private val dir: File by lazy {
        val local = File("src/main/assets/books")
        if (local.isDirectory) local else File("app/src/main/assets/books")
    }

    private fun load(name: String): String {
        val file = File(dir, name)
        assertTrue(file.isFile, "找不到内置古籍：${file.absolutePath}")
        return file.readText(Charsets.UTF_8)
    }

    @Test
    fun `五本内置古籍均能识别出完整篇目`() {
        val expected = linkedMapOf(
            "shanghanlun.txt" to 10,        // 辨太阳上中下 ~ 辨阴阳易
            "jinkuiyaolue.txt" to 25,       // 脏腑经络先后病 ~ 果实菜谷禁忌
            "huangdi-suwen.txt" to 81,      // 素问八十一篇
            "huangdi-lingshu.txt" to 81,    // 灵枢八十一篇
            "wenbing-tiaobian.txt" to 85    // 原病篇 + 上下中焦篇 + 杂说 + 解产难 + 解儿难
        )
        expected.forEach { (name, chapters) ->
            val cleaned = TextCleaner.clean(load(name)).text
            val split = ChapterSplitter.split(cleaned)
            assertTrue(split.hasStructure, "$name 未识别到篇结构，退化为：${split.structureName}")
            assertEquals(chapters, split.chapterCount, "$name 篇数不符")
            // 每篇都应有正文，不能只剩标题
            assertTrue(split.chapters.all { it.charCount > 20 }, "$name 存在空章节")
        }
    }

    @Test
    fun `伤寒论保留全部三百九十八条`() {
        val text = TextCleaner.clean(load("shanghanlun.txt")).text
        val items = text.lines().count { Regex("""^\d{1,3}[．.]""").containsMatchIn(it.trim()) }
        assertEquals(398, items)
    }
}

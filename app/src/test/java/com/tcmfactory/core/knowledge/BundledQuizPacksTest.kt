package com.tcmfactory.core.knowledge

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 内置题库回归测试。
 *
 * 32,557 道题随 APK 分发，任何一条格式异常都会在首启时被静默跳过 ——
 * 用户看不出来，但题量会悄悄少掉。这里把「15 个包 / 32,557 题 / 0 条错误」
 * 固化成断言，防止后续整理资源时误删或改坏文件。
 */
class BundledQuizPacksTest {

    private val dir: File by lazy {
        val local = File("src/main/assets/knowledge")
        if (local.isDirectory) local else File("app/src/main/assets/knowledge")
    }

    private val tcmqaPacks: List<File> by lazy {
        dir.listFiles { f -> f.isFile && f.name.startsWith("tcm.quiz.tcmqa.") && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    @Test
    fun `内置题库共 15 个包 32557 题且全部通过校验`() {
        assertTrue(dir.isDirectory, "找不到内置知识包目录：${dir.absolutePath}")
        assertEquals(15, tcmqaPacks.size, "内置题库包数量应为 15")

        var total = 0
        var errors = 0
        val ids = HashSet<String>()
        tcmqaPacks.forEach { file ->
            val pack = KnowledgeJson.decodeFromString(KnowledgePack.serializer(), file.readText())
            val reason = PackValidator.rejectReason(pack)
            assertEquals(null, reason, "${file.name} 被整包拒绝：$reason")
            assertTrue(pack.kind == PackKind.QUESTIONS)
            assertTrue(ids.add(pack.packId), "packId 重复：${pack.packId}")
            assertTrue(pack.items.size <= PackValidator.MAX_ITEMS)

            val parsed = PackValidator.parse(pack)
            total += parsed.questions.size
            errors += parsed.errors.size
            assertTrue(parsed.errors.isEmpty(), "${file.name} 有 ${parsed.errors.size} 条不合格：${parsed.errors.take(3)}")
        }
        assertEquals(32_557, total)
        assertEquals(0, errors)
    }

    @Test
    fun `内置题库包标识不与原有知识包冲突`() {
        val allIds = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.map { it.name.removeSuffix(".json") }
            .orEmpty()
        assertEquals(allIds.size, allIds.toSet().size, "知识包文件名（packId）存在重复")
        assertTrue(allIds.containsAll(tcmqaPacks.map { it.name.removeSuffix(".json") }))
    }
}

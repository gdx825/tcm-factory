package com.tcmfactory.core.update

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 应用更新描述解析测试。
 *
 * update.json 来自网络，任何一个字段写错都会让所有客户端更新失败；
 * 这里锁住合法样例与几类危险输入（http 地址、非法校验值、过高 schema）。
 */
class AppUpdateTest {

    private val valid = """
        {
          "schemaVersion": 1,
          "versionCode": 16,
          "versionName": "2.2.0",
          "apkUrl": "https://cdn.jsdelivr.net/gh/gdx825/tcm-factory@main/apk/tcm-factory-v2.2.0.apk",
          "apkFallbackUrl": "https://raw.githubusercontent.com/gdx825/tcm-factory/main/apk/tcm-factory-v2.2.0.apk",
          "apkSha256": "${"a".repeat(64)}",
          "apkSize": 20667699,
          "releaseNotes": ["新增应用内更新", "修复若干问题"],
          "releaseUrl": "https://github.com/gdx825/tcm-factory/releases/latest"
        }
    """.trimIndent()

    @Test
    fun `合法描述可以解析出完整字段`() {
        val m = AppUpdateCodec.parse(valid).getOrThrow()
        assertEquals(16, m.versionCode)
        assertEquals("2.2.0", m.versionName)
        assertEquals(2, m.releaseNotes.size)
        assertEquals(20667699L, m.apkSize)
    }

    @Test
    fun `未知字段不影响旧客户端解析`() {
        val raw = valid.replace("\"schemaVersion\": 1,", "\"schemaVersion\": 1, \"futureField\": true,")
        assertTrue(AppUpdateCodec.parse(raw).isSuccess)
    }

    @Test
    fun `非 https 下载地址被拒绝`() {
        val raw = valid.replace("https://cdn.jsdelivr.net", "http://cdn.jsdelivr.net")
        assertTrue(AppUpdateCodec.parse(raw).isFailure)
    }

    @Test
    fun `非法 sha256 被拒绝`() {
        val raw = valid.replace("\"a\".repeat(64)".let { "a".repeat(64) }, "abc")
        assertTrue(AppUpdateCodec.parse(raw).isFailure)
    }

    @Test
    fun `过高的 schema 版本要求升级客户端`() {
        val raw = valid.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        assertTrue(AppUpdateCodec.parse(raw).isFailure)
    }

    @Test
    fun `版本比较只认更大的 versionCode`() {
        assertTrue(AppUpdateCodec.isNewer(16, 15))
        assertFalse(AppUpdateCodec.isNewer(15, 15))
        assertFalse(AppUpdateCodec.isNewer(14, 15))
    }
}

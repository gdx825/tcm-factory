package com.tcmfactory.core.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 应用自身版本更新的远端描述（仓库根目录 `update.json`）。
 *
 * 用静态 JSON 而不是 GitHub Releases API，是因为后者有匿名调用限额，
 * 且国内网络下 api.github.com 经常不可达；静态文件可以放 jsDelivr / Pages / raw
 * 三个镜像，和知识库更新走同一套「多源依次尝试」的思路。
 */
@Serializable
data class AppUpdateManifest(
    val schemaVersion: Int = 1,
    val versionCode: Int = 0,
    val versionName: String = "",
    /** 主下载地址（通常是 jsDelivr）。 */
    val apkUrl: String = "",
    /** 主地址失败时的备用地址（raw GitHub 或 Release 附件）。 */
    val apkFallbackUrl: String? = null,
    /** APK 的 SHA-256（小写十六进制）。提供时下载后强制校验。 */
    val apkSha256: String? = null,
    val apkSize: Long = 0,
    /** 更新要点，一行一条。 */
    val releaseNotes: List<String> = emptyList(),
    /** 浏览器打开的发布页（下载失败时兜底）。 */
    val releaseUrl: String? = null
)

object AppUpdateCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(raw: String): Result<AppUpdateManifest> = runCatching {
        val manifest = json.decodeFromString<AppUpdateManifest>(raw)
        validate(manifest)
        manifest
    }

    private fun validate(m: AppUpdateManifest) {
        require(m.schemaVersion <= 1) { "更新描述版本过新（schema ${m.schemaVersion}），请升级应用" }
        require(m.versionCode > 0) { "更新描述缺少有效的 versionCode" }
        require(m.versionName.isNotBlank()) { "更新描述缺少 versionName" }
        require(m.apkUrl.startsWith("https://")) { "APK 下载地址必须是 https" }
        if (!m.apkFallbackUrl.isNullOrBlank()) {
            require(m.apkFallbackUrl.startsWith("https://")) { "备用下载地址必须是 https" }
        }
        if (!m.apkSha256.isNullOrBlank()) {
            val s = m.apkSha256.trim().lowercase()
            require(s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' }) {
                "apkSha256 格式不正确"
            }
        }
    }

    /** 远端版本是否高于本机版本。 */
    fun isNewer(remoteVersionCode: Int, currentVersionCode: Int): Boolean =
        remoteVersionCode > currentVersionCode
}

/**
 * 官方更新描述的三个镜像，按可达性从优到劣排列。
 *
 * 与知识库官方源相同的三套托管；更新检查每次都会带时间戳参数绕开 CDN 缓存。
 */
object AppUpdateSources {
    val URLS: List<String> = listOf(
        "https://cdn.jsdelivr.net/gh/gdx825/tcm-factory@main/update.json",
        "https://gdx825.github.io/tcm-factory/update.json",
        "https://raw.githubusercontent.com/gdx825/tcm-factory/main/update.json"
    )
}

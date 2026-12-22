package com.tcmfactory.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.tcmfactory.BuildConfig
import com.tcmfactory.core.knowledge.Sha256
import com.tcmfactory.core.knowledge.SourceUrl
import com.tcmfactory.core.update.AppUpdateCodec
import com.tcmfactory.core.update.AppUpdateManifest
import com.tcmfactory.core.update.AppUpdateSources
import com.tcmfactory.data.network.HttpFetcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 应用更新状态。整个进程共享一份，自动检查（启动时）与手动检查（设置页）共用，
 * 避免两处各查一次、两个弹窗打架。
 */
sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data class Checking(val manual: Boolean) : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val info: AppUpdateManifest) : AppUpdateState
    data class Downloading(
        val info: AppUpdateManifest,
        val downloaded: Long,
        val total: Long
    ) : AppUpdateState {
        val progress: Float
            get() = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    data class Verifying(val info: AppUpdateManifest) : AppUpdateState
    data class ReadyToInstall(val info: AppUpdateManifest, val file: File) : AppUpdateState
    data class NeedsPermission(val info: AppUpdateManifest, val file: File) : AppUpdateState
    data class Failed(
        val info: AppUpdateManifest?,
        val message: String,
        val manual: Boolean
    ) : AppUpdateState
}

/**
 * 应用自身更新：检查 → 下载 → 校验 → 调起系统安装。
 *
 * 与知识库更新是完全独立的两条链路：知识库更新改的是学习内容，
 * 这里换的是 APK 本身。下载后必须通过清单里的 SHA-256 校验才允许安装。
 */
@Singleton
class AppUpdateManager @Inject constructor(
    private val fetcher: HttpFetcher,
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * 检查更新。
     *
     * @param manual 用户主动点击时为 true：失败与「已是最新」都要给出反馈；
     *               启动时的自动检查失败则安静回到 Idle，不打扰使用。
     */
    fun check(manual: Boolean) {
        val current = _state.value
        if (current is AppUpdateState.Downloading || current is AppUpdateState.Verifying) return
        if (job?.isActive == true) {
            // 自动检查还在等网络（弱网下可能十几秒）：用户主动点了就立刻重来，
            // 不能让他点了按钮毫无反应。下载/校验进行中则保持之前的直接拒绝。
            if (!manual) return
            job?.cancel()
            job = null
        }

        job = scope.launch {
            _state.value = AppUpdateState.Checking(manual)
            var lastError: Throwable? = null
            for (url in AppUpdateSources.URLS) {
                try {
                    // 更新描述体积很小，每次带时间戳绕开 CDN 缓存，保证刚发布的版本立刻可见。
                    // 每个源单独限制 8 秒：三个源串行最坏 24 秒，不能让用户盯着「正在检查」干等。
                    val bytes = fetcher.getBytes(
                        url = SourceUrl.withCacheBuster(url),
                        maxBytes = MANIFEST_MAX_BYTES,
                        callTimeoutMs = CHECK_TIMEOUT_MS
                    )
                    // 阻塞式 HTTP 调用不响应协程取消；被手动重查顶掉后必须在这里退出，
                    // 否则旧请求的结果会把新状态覆盖回去。
                    ensureActive()
                    val manifest = AppUpdateCodec.parse(bytes.decodeToString()).getOrThrow()
                    _state.value = if (AppUpdateCodec.isNewer(manifest.versionCode, BuildConfig.VERSION_CODE)) {
                        AppUpdateState.Available(manifest)
                    } else if (manual) {
                        AppUpdateState.UpToDate
                    } else {
                        AppUpdateState.Idle
                    }
                    return@launch
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    lastError = t
                    Log.w(TAG, "更新源不可用：$url（${t.message}）")
                }
            }
            ensureActive()
            _state.value = if (manual) {
                AppUpdateState.Failed(
                    info = null,
                    message = buildString {
                        append("检查更新失败：")
                        append(
                            when {
                                lastError?.message?.contains("404") == true ->
                                    "更新服务器上还没有发布更新文件（HTTP 404）。"
                                else -> "无法连接更新服务器，请检查网络后重试。"
                            }
                        )
                        lastError?.message?.takeIf { it.isNotBlank() }?.let { append("（$it）") }
                    },
                    manual = true
                )
            } else {
                AppUpdateState.Idle
            }
        }
    }

    /** 开始下载当前提示的版本。主地址失败自动尝试备用地址。 */
    fun download(info: AppUpdateManifest) {
        if (job?.isActive == true) return
        job = scope.launch {
            val dest = File(File(context.filesDir, "updates"), "tcm-factory-${info.versionName}.apk")
            _state.value = AppUpdateState.Downloading(info, 0, info.apkSize.coerceAtLeast(0))

            val urls = buildList {
                add(info.apkUrl)
                info.apkFallbackUrl?.takeIf { it.isNotBlank() }?.let { if (it != info.apkUrl) add(it) }
            }
            var lastError: Throwable? = null
            for (url in urls) {
                try {
                    fetcher.downloadToFile(url, dest, APK_MAX_BYTES) { done, total ->
                        _state.value = AppUpdateState.Downloading(
                            info = info,
                            downloaded = done,
                            total = if (total > 0) total else info.apkSize
                        )
                    }
                    ensureActive()
                    lastError = null
                    break
                } catch (t: Throwable) {
                    if (t is CancellationException) throw t
                    lastError = t
                    Log.w(TAG, "APK 下载失败：$url（${t.message}）")
                }
            }

            ensureActive()
            if (lastError != null) {
                _state.value = AppUpdateState.Failed(
                    info = info,
                    message = "下载失败：${lastError.message ?: "网络异常"}",
                    manual = true
                )
                return@launch
            }

            ensureActive()
            _state.value = AppUpdateState.Verifying(info)
            val expected = info.apkSha256?.trim()?.takeIf { it.isNotBlank() }
            if (expected != null) {
                val actual = runCatching { Sha256.of(dest) }.getOrNull()
                if (!actual.equals(expected.trim().lowercase(), ignoreCase = true)) {
                    dest.delete()
                    _state.value = AppUpdateState.Failed(
                        info = info,
                        message = "安装包校验失败，文件可能未下载完整，请重试。",
                        manual = true
                    )
                    return@launch
                }
            }
            ensureActive()
            _state.value = AppUpdateState.ReadyToInstall(info, dest)
        }
    }

    fun cancelDownload() {
        val current = _state.value
        val info = when (current) {
            is AppUpdateState.Downloading -> current.info
            is AppUpdateState.Verifying -> current.info
            else -> null
        }
        job?.cancel()
        job = null
        _state.value = if (info != null) AppUpdateState.Available(info) else AppUpdateState.Idle
    }

    /**
     * 调起系统安装程序。
     *
     * Android 8+ 需要用户为本应用打开「允许安装未知应用」；未开启时先跳系统设置页，
     * 回来后用户可再次点击「继续安装」。
     */
    fun install() {
        val current = _state.value
        val info: AppUpdateManifest
        val file: File
        when (current) {
            is AppUpdateState.ReadyToInstall -> { info = current.info; file = current.file }
            is AppUpdateState.NeedsPermission -> { info = current.info; file = current.file }
            else -> return
        }
        if (!file.exists()) {
            _state.value = AppUpdateState.Failed(info, "安装包已不存在，请重新下载。", manual = true)
            return
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = AppUpdateState.NeedsPermission(info, file)
            openInstallPermissionSettings()
            return
        }
        launchInstaller(info, file)
    }

    private fun launchInstaller(info: AppUpdateManifest, file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { t ->
            _state.value = AppUpdateState.Failed(
                info = info,
                message = "无法启动安装程序：${t.message ?: "未知错误"}",
                manual = true
            )
        }
    }

    private fun openInstallPermissionSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun openInBrowser(info: AppUpdateManifest) {
        val url = info.releaseUrl?.takeIf { it.startsWith("https://") } ?: info.apkUrl
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** 关闭弹窗（「稍后」/「取消」）。下次启动仍会重新检查。 */
    fun dismiss() {
        if (job?.isActive == true) {
            job?.cancel()
            job = null
        }
        _state.value = AppUpdateState.Idle
    }

    private companion object {
        const val TAG = "AppUpdateManager"
        const val MANIFEST_MAX_BYTES = 256L * 1024
        const val CHECK_TIMEOUT_MS = 8_000L
        const val APK_MAX_BYTES = 128L * 1024 * 1024
    }
}

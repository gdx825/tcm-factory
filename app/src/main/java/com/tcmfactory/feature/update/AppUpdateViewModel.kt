package com.tcmfactory.feature.update

import androidx.lifecycle.ViewModel
import com.tcmfactory.data.update.AppUpdateManager
import com.tcmfactory.data.update.AppUpdateState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/**
 * 更新弹窗与设置页「检查更新」共用的薄封装。
 *
 * 真正的状态放在单例 [AppUpdateManager] 里，所以 MainActivity 与设置页各自
 * 创建的 ViewModel 看到的是同一份状态。
 */
@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val manager: AppUpdateManager
) : ViewModel() {

    val state: StateFlow<AppUpdateState> = manager.state

    fun check(manual: Boolean) = manager.check(manual)
    fun download() {
        val current = state.value
        if (current is AppUpdateState.Available) manager.download(current.info)
        if (current is AppUpdateState.Failed) current.info?.let { manager.download(it) }
    }
    fun cancelDownload() = manager.cancelDownload()
    fun install() = manager.install()
    fun openInBrowser() {
        val info = when (val s = state.value) {
            is AppUpdateState.Available -> s.info
            is AppUpdateState.Failed -> s.info
            is AppUpdateState.ReadyToInstall -> s.info
            is AppUpdateState.NeedsPermission -> s.info
            else -> null
        } ?: return
        manager.openInBrowser(info)
    }
    fun dismiss() = manager.dismiss()
}

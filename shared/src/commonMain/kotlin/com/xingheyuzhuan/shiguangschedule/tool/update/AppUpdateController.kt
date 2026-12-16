package com.xingheyuzhuan.shiguangschedule.tool.update

import kotlinx.coroutines.flow.StateFlow

/**
 * 检查更新门面：Android 由 [AndroidUpdateController] 持有 UpdateKit 实现全部能力；
 * iOS/JVM 由 Stub 实现占位（更新功能仅 Android 可用）。
 */
interface AppUpdateController {
    val state: StateFlow<UpdateKitState>
    fun checkOnStartup()
    fun checkManual()
    fun download(manifest: UpdateManifest)
    fun downloadLatest(): Boolean
    fun dismiss()
    fun resetDownload()

    /** 优先请求免确认自更新，必要时打开系统确认页。返回 false 表示仍需安装权限。 */
    fun requestInstall(): Boolean
}

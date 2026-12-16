package com.xingheyuzhuan.shiguangschedule.tool.update

import android.content.pm.PackageInstaller
import android.os.Build

/** 一次更新最多提交两个会话。系统给出确认页时继续原会话，之后不再自动重试。 */
internal class InstallPolicy(sdk: Int) {
    var silent = sdk >= Build.VERSION_CODES.S
        private set

    enum class Action { Confirm, RetryInteractive, Success, Cancelled, Failed }

    fun onStatus(status: Int): Action = when (status) {
        PackageInstaller.STATUS_SUCCESS -> Action.Success
        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
            silent = false
            Action.Confirm
        }
        PackageInstaller.STATUS_FAILURE,
        PackageInstaller.STATUS_FAILURE_BLOCKED,
        PackageInstaller.STATUS_FAILURE_ABORTED,
        PackageInstaller.STATUS_FAILURE_TIMEOUT -> when {
            silent -> {
                silent = false
                Action.RetryInteractive
            }
            status == PackageInstaller.STATUS_FAILURE_ABORTED -> Action.Cancelled
            else -> Action.Failed
        }
        else -> Action.Failed
    }
}

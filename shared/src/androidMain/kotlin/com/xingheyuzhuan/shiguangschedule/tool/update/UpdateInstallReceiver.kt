package com.xingheyuzhuan.shiguangschedule.tool.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS || !intent.hasExtra(PackageInstaller.EXTRA_STATUS)) return
        val sessionId = intent.getIntExtra(EXTRA_SESSION, intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1))
        if (sessionId < 0) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val confirmation = if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
        } else null
        if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            Log.w("ApkInstaller", "Update failed ($status): $message")
        }
        val delivered = ApkInstaller.reportStatus(sessionId, status, confirmation)
        if (!delivered && status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // 进程已重建或请求已过期，不能把旧确认页交给下一次更新。
            ApkInstaller.abandonSession(context, sessionId)
        }
    }

    companion object {
        internal const val ACTION_INSTALL_STATUS = "com.xingheyuzhuan.shiguangschedule.action.UPDATE_INSTALL_STATUS"
        internal const val EXTRA_SESSION = "com.xingheyuzhuan.shiguangschedule.extra.UPDATE_SESSION"
    }
}

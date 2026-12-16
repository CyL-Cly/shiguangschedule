package com.xingheyuzhuan.shiguangschedule.tool.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.xingheyuzhuan.shiguangschedule.tool.update.InstallPolicy.Action
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

object ApkInstaller {
    private const val TAG = "ApkInstaller"
    private const val STATUS_TIMEOUT_MS = 120_000L
    private const val CONFIRMATION_TIMEOUT_MS = 600_000L
    private data class Status(val code: Int, val confirmation: Intent?)
    private data class Confirmation(val sessionId: Int, val intent: Intent)
    private val sessions = ConcurrentHashMap<Int, Channel<Status>>()
    private val pending = MutableStateFlow<Confirmation?>(null)

    fun canRequestInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun intentToUnknownAppSources(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
        Uri.parse("package:${context.packageName}"),
    )

    /** 从前台 Activity 启动系统确认页。切入后台或旋转屏幕期间保留请求，恢复后只消费一次。 */
    fun observeConfirmations(activity: ComponentActivity) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                pending.filterNotNull().collect { request ->
                    if (!pending.compareAndSet(request, null)) return@collect
                    val session = sessions[request.sessionId] ?: return@collect
                    try {
                        activity.startActivity(request.intent)
                    } catch (error: RuntimeException) {
                        Log.w(TAG, "Could not open install confirmation", error)
                        session.close()
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun PackageInfo.signers(): Set<Signature> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) signingInfo?.apkContentsSigners.orEmpty().toSet()
        else signatures.orEmpty().toSet()

    @Suppress("DEPRECATION")
    private fun validateArchive(context: Context, file: File, expectedVersionCode: Long) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags)
        val installed = pm.getPackageInfo(context.packageName, flags)
        require(
            archive != null && archive.packageName == context.packageName &&
                PackageInfoCompat.getLongVersionCode(archive) == expectedVersionCode &&
                expectedVersionCode > PackageInfoCompat.getLongVersionCode(installed),
        ) { "APK must be a newer version of this app matching the update manifest" }
        val trusted = installed.signers()
        require(trusted.isNotEmpty() && trusted == archive.signers()) { "APK signing certificate mismatch" }
    }

    internal suspend fun install(
        context: Context,
        file: File,
        expectedVersionCode: Long,
    ): InstallFailure? = withContext(Dispatchers.IO) {
        val policy = InstallPolicy(Build.VERSION.SDK_INT)
        var result: Action
        do {
            validateArchive(context, file, expectedVersionCode)
            result = submit(context, file, policy)
        } while (result == Action.RetryInteractive)
        when (result) {
            Action.Success -> null
            Action.Cancelled -> InstallFailure.Cancelled
            else -> InstallFailure.Other
        }
    }

    private suspend fun submit(context: Context, file: File, policy: InstallPolicy): Action {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(
                    if (policy.silent) PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
                    else PackageInstaller.SessionParams.USER_ACTION_REQUIRED,
                )
            }
        }
        val events = Channel<Status>(Channel.UNLIMITED)
        val sessionId = installer.createSession(params)
        var callback: PendingIntent? = null
        var finished = false
        sessions[sessionId] = events
        try {
            val statusIntent = Intent(context, UpdateInstallReceiver::class.java)
                .setAction(UpdateInstallReceiver.ACTION_INSTALL_STATUS)
                .putExtra(UpdateInstallReceiver.EXTRA_SESSION, sessionId)
            // PackageInstaller supplies status and confirmation as fill-in extras.
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            callback = PendingIntent.getBroadcast(context, sessionId, statusIntent, flags)
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                    session.fsync(output)
                }
                session.commit(callback.intentSender)
            }
            var timeout = STATUS_TIMEOUT_MS
            while (true) {
                val status = withTimeoutOrNull(timeout) { events.receiveCatching().getOrNull() }
                    ?: return Action.Failed
                val action = policy.onStatus(status.code)
                if (action != Action.Confirm) {
                    finished = true
                    return action
                }
                val intent = status.confirmation ?: return Action.Failed
                pending.value = Confirmation(sessionId, intent)
                timeout = CONFIRMATION_TIMEOUT_MS
            }
        } finally {
            sessions.remove(sessionId)
            pending.value?.takeIf { it.sessionId == sessionId }?.let { pending.compareAndSet(it, null) }
            events.close()
            callback?.cancel()
            if (!finished) abandonSession(context, sessionId)
        }
    }

    internal fun reportStatus(sessionId: Int, status: Int, confirmation: Intent?): Boolean =
        sessions[sessionId]?.trySend(Status(status, confirmation))?.isSuccess == true

    internal fun abandonSession(context: Context, sessionId: Int) {
        runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
            .onFailure { Log.w(TAG, "Could not abandon update session $sessionId", it) }
    }
}

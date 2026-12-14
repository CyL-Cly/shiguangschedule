package com.xingheyuzhuan.shiguangschedule.service

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.core.content.getSystemService
import com.xingheyuzhuan.shiguangschedule.data.model.AutoControlMode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal object AutoModeController {
    private const val TAG = "AutoModeController"
    private const val PREFS_NAME = "auto_mode_controller_prefs"
    private const val KEY_ACTIVE_MODE = "active_mode"
    private const val KEY_PREVIOUS_INTERRUPTION_FILTER = "previous_interruption_filter"
    private const val KEY_PREVIOUS_RINGER_MODE = "previous_ringer_mode"

    private val mutex = Mutex()

    suspend fun reconcile(
        context: Context,
        autoModeEnabled: Boolean,
        selectedMode: AutoControlMode,
        shouldBeActive: Boolean
    ): Boolean = mutex.withLock {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activeMode = prefs.getString(KEY_ACTIVE_MODE, null)?.let { stored ->
            AutoControlMode.entries.find { it.value == stored }
        }
        val desiredMode = selectedMode.takeIf { autoModeEnabled && shouldBeActive }
        val transition = planAutoModeTransition(activeMode, desiredMode)
        if (transition.modeToRestore == null && transition.modeToEnable == null) return@withLock true

        val notificationManager = appContext.getSystemService<NotificationManager>() ?: return@withLock false
        val audioManager = appContext.getSystemService<AudioManager>() ?: return@withLock false
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            Log.w(TAG, "缺少勿扰权限，保留自动模式状态以便下次重试")
            return@withLock false
        }

        transition.modeToRestore?.let { mode ->
            try {
                when (mode) {
                    AutoControlMode.DND -> notificationManager.setInterruptionFilter(
                        prefs.getInt(
                            KEY_PREVIOUS_INTERRUPTION_FILTER,
                            NotificationManager.INTERRUPTION_FILTER_ALL
                        )
                    )
                    AutoControlMode.SILENT -> audioManager.ringerMode = prefs.getInt(
                        KEY_PREVIOUS_RINGER_MODE,
                        AudioManager.RINGER_MODE_NORMAL
                    )
                }
            } catch (e: Exception) {
                Log.e(TAG, "恢复旧自动模式失败", e)
                return@withLock false
            }
            if (!prefs.edit().remove(KEY_ACTIVE_MODE).commit()) return@withLock false
        }

        transition.modeToEnable?.let { mode ->
            val stateEditor = prefs.edit().putString(KEY_ACTIVE_MODE, mode.value)
            when (mode) {
                AutoControlMode.DND -> stateEditor.putInt(
                    KEY_PREVIOUS_INTERRUPTION_FILTER,
                    notificationManager.interruptionFilter
                )
                AutoControlMode.SILENT -> stateEditor.putInt(
                    KEY_PREVIOUS_RINGER_MODE,
                    audioManager.ringerMode
                )
            }
            if (!stateEditor.commit()) return@withLock false
            try {
                when (mode) {
                    AutoControlMode.DND -> notificationManager.setInterruptionFilter(
                        NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    )
                    AutoControlMode.SILENT -> audioManager.ringerMode = AudioManager.RINGER_MODE_SILENT
                }
            } catch (e: Exception) {
                prefs.edit().remove(KEY_ACTIVE_MODE).commit()
                Log.e(TAG, "启用自动模式失败", e)
                return@withLock false
            }
        }
        true
    }
}

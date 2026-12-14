package com.xingheyuzhuan.shiguangschedule.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.xingheyuzhuan.shiguangschedule.data.repository.AppSettingsRepository
import com.xingheyuzhuan.shiguangschedule.data.repository.WidgetRepository
import kotlinx.coroutines.flow.first
import org.koin.android.annotation.KoinWorker
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * WorkManager 用于调度上课时行为模式（勿扰/静音）开启/关闭闹钟的 Worker。
 */
@KoinWorker
class DndSchedulerWorker(
    appContext: Context,
    workerParams: WorkerParameters,
    private val appSettingsRepository: AppSettingsRepository,
    private val widgetRepository: WidgetRepository
) : CoroutineWorker(appContext, workerParams) {

    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    companion object {
        const val DND_SCHEDULER_WORK_TAG = "dnd_scheduler_worker_tag"
        private const val TAG = "DndSchedulerWorker"
        private const val DND_SCHEDULER_CHECK_DAYS = 7L
        private val DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

        private const val DND_ALARM_ID_BASE = 50000

        fun enqueueWork(context: Context) {
            val workRequest = OneTimeWorkRequestBuilder<DndSchedulerWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.NOT_REQUIRED).build())
                .addTag(DND_SCHEDULER_WORK_TAG)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                DND_SCHEDULER_WORK_TAG,
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
            Log.d(TAG, "上课时自动模式调度器已重新排队。")
        }
    }

    override suspend fun doWork(): Result {
        val appSettings = appSettingsRepository.getAppSettings().first()
        cancelDndAlarms()

        if (!appSettings.autoModeEnabled) {
            AutoModeController.reconcile(
                applicationContext,
                autoModeEnabled = false,
                selectedMode = appSettings.autoControlMode,
                shouldBeActive = false
            )
            return Result.success()
        }

        val now = LocalDateTime.now(ZoneId.systemDefault())
        val startDate = now.toLocalDate().format(DATE_FORMATTER)
        val endDate = now.toLocalDate().plusDays(DND_SCHEDULER_CHECK_DAYS - 1).format(DATE_FORMATTER)
        val courses = widgetRepository.getWidgetCoursesByDateRange(startDate, endDate).first()
        val schedule = planAutoMode(courses, now)

        AutoModeController.reconcile(
            applicationContext,
            autoModeEnabled = true,
            selectedMode = appSettings.autoControlMode,
            shouldBeActive = schedule.shouldBeActive
        )

        schedule.nextStart?.let { scheduleDndAlarm(it, isStartAction = true) }
        schedule.nextEnd?.let { scheduleDndAlarm(it, isStartAction = false) }
        return Result.success()
    }

    private fun scheduleDndAlarm(dateTime: LocalDateTime, isStartAction: Boolean) {
        val triggerTimeMillis = dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val dndActionValue = if (isStartAction) CourseAlarmReceiver.DND_ACTION_START else CourseAlarmReceiver.DND_ACTION_END
        val requestCode = DND_ALARM_ID_BASE + if (isStartAction) 1 else 2

        val intent = Intent(applicationContext, CourseAlarmReceiver::class.java).apply {
            action = "com.xingheyuzhuan.shiguangschedule.ACTION_COURSE_REMIND"
            putExtra(CourseAlarmReceiver.EXTRA_DND_ACTION, dndActionValue)
            putExtra(CourseAlarmReceiver.EXTRA_ALARM_SLOT_ID, requestCode)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            Log.w(TAG, "无法设置精确闹钟：缺少权限")
            return
        }

        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMillis, pendingIntent)
        Log.i(TAG, "已调度模式闹钟 [${if (isStartAction) "开启" else "关闭"}]: $dateTime (ID: $requestCode)")
    }

    private fun cancelDndAlarms() {
        listOf(1, 2).forEach { offset ->
            val requestCode = DND_ALARM_ID_BASE + offset
            val intent = Intent(applicationContext, CourseAlarmReceiver::class.java).apply {
                action = "com.xingheyuzhuan.shiguangschedule.ACTION_COURSE_REMIND"
            }
            val pendingIntent = PendingIntent.getBroadcast(
                applicationContext,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            pendingIntent?.let {
                alarmManager.cancel(it)
                it.cancel()
                Log.d(TAG, "已注销模式闹钟，ID: $requestCode")
            }
        }
    }
}

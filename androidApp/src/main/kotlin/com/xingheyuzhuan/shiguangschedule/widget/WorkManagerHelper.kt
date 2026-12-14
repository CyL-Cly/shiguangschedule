package com.xingheyuzhuan.shiguangschedule.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.xingheyuzhuan.shiguangschedule.widget.compact.CompactNativeProvider
import com.xingheyuzhuan.shiguangschedule.widget.double_days.DoubleDaysNativeProvider
import com.xingheyuzhuan.shiguangschedule.widget.list_vertical.ListVerticalNativeProvider
import com.xingheyuzhuan.shiguangschedule.widget.tiny.TinyNativeProvider
import com.xingheyuzhuan.shiguangschedule.widget.week_grid.WeekGridNativeProvider
import java.util.concurrent.TimeUnit

object WorkManagerHelper {
    private const val UI_UPDATE_WORK_NAME = "WidgetUiUpdateWorker_Periodic"
    private const val FULL_DATA_SYNC_WORK_NAME = "FullDataSyncWorker_Periodic"

    private val providerClasses = listOf(
        CompactNativeProvider::class.java,
        DoubleDaysNativeProvider::class.java,
        ListVerticalNativeProvider::class.java,
        TinyNativeProvider::class.java,
        WeekGridNativeProvider::class.java
    )

    fun schedulePeriodicWork(context: Context) {
        Log.d("WidgetWorkManager", "正在调度小组件定期任务...")
        val uiUpdateWorkRequest = PeriodicWorkRequestBuilder<WidgetUiUpdateWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UI_UPDATE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            uiUpdateWorkRequest
        )
        schedulePeriodicDataSync(context)
    }

    /** 每日数据维护同时服务提醒续窗，生命周期不依附桌面组件。 */
    fun schedulePeriodicDataSync(context: Context) {
        val fullDataSyncWorkRequest = PeriodicWorkRequestBuilder<FullDataSyncWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            FULL_DATA_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            fullDataSyncWorkRequest
        )
    }

    fun cancelWidgetUiWorkIfNoWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val providerWidgetCounts = providerClasses.map { providerClass ->
            manager.getAppWidgetIds(ComponentName(context, providerClass)).size
        }
        if (shouldCancelWidgetUiWork(providerWidgetCounts)) {
            Log.d("WidgetWorkManager", "所有类型小组件均已移除，取消 UI 周期任务")
            WorkManager.getInstance(context).cancelUniqueWork(UI_UPDATE_WORK_NAME)
        }
    }
}

internal fun shouldCancelWidgetUiWork(providerWidgetCounts: List<Int>): Boolean =
    providerWidgetCounts.all { it == 0 }

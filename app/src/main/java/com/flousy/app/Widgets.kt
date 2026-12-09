package com.flousy.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

object Widgets {
    fun refreshAll(c: Context) {
        val ctx = c.applicationContext
        val am = AppWidgetManager.getInstance(ctx) ?: return
        val house = ComponentName(ctx, HouseWidgetProvider::class.java)
        val houseIds = am.getAppWidgetIds(house)
        for (id in houseIds) {
            val h = am.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
            am.updateAppWidget(id, HouseWidgetProvider.build(ctx, R.layout.widget_house, HouseWidgetProvider.rowsFor(h)))
        }
        if (houseIds.isNotEmpty()) am.notifyAppWidgetViewDataChanged(houseIds, R.id.house_list_view)
        val budget = ComponentName(ctx, BudgetWidgetProvider::class.java)
        for (id in am.getAppWidgetIds(budget)) am.updateAppWidget(id, BudgetWidgetProvider.build(ctx))
    }
}

/** Right after a reboot the launcher can redraw a widget before the app is fully up; this fills it in a moment later. */
class WidgetWarmWorker(appContext: Context, params: WorkerParameters) : Worker(appContext, params) {
    override fun doWork(): Result {
        try {
            Widgets.refreshAll(applicationContext)
        } catch (e: Exception) {
        }
        return Result.success()
    }
}

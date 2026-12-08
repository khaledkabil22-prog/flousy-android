package com.flousy.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

object Widgets {
    fun refreshAll(c: Context) {
        val ctx = c.applicationContext
        val am = AppWidgetManager.getInstance(ctx) ?: return
        val house = ComponentName(ctx, HouseWidgetProvider::class.java)
        for (id in am.getAppWidgetIds(house)) {
            am.updateAppWidget(id, HouseWidgetProvider.build(ctx))
        }
        val budget = ComponentName(ctx, BudgetWidgetProvider::class.java)
        for (id in am.getAppWidgetIds(budget)) {
            am.updateAppWidget(id, BudgetWidgetProvider.build(ctx))
        }
    }
}

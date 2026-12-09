package com.flousy.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews

/** One small green tile that opens the quick-add screen in a single tap. */
class QuickAddWidgetProvider : AppWidgetProvider() {

    companion object {
        /** Squeezed to a single cell, the label would just be an ellipsis, so only the + shows. */
        fun build(context: Context, tight: Boolean = false): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_add)
            views.setTextViewText(R.id.quick_label, context.getString(R.string.quick_add_label))
            views.setViewVisibility(R.id.quick_label, if (tight) View.GONE else View.VISIBLE)
            views.setTextViewText(R.id.quick_plus, "+")
            views.setOnClickPendingIntent(R.id.quick_root, HouseWidgetProvider.addItemIntent(context))
            return views
        }

        fun tightFor(widthDp: Int): Boolean = widthDp in 1..69
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int) {
        val w = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        manager.updateAppWidget(id, build(context, tightFor(w)))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) render(context, appWidgetManager, id)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        render(context, appWidgetManager, appWidgetId)
    }
}

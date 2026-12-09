package com.flousy.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.TextView

/** One small green tile that opens the quick-add screen in a single tap. */
class QuickAddWidgetProvider : AppWidgetProvider() {

    /** How the tile reads at a given size: words only when there is room for them, and type that grows with the tile. */
    data class Look(val plusSp: Float, val labelSp: Float, val showLabel: Boolean)

    companion object {
        fun lookFor(widthDp: Int, heightDp: Int): Look {
            val w = if (widthDp <= 0) 110 else widthDp
            val h = if (heightDp <= 0) 40 else heightDp
            val showLabel = w >= 100 && h >= 38
            return if (showLabel) {
                Look(
                    plusSp = minOf(h * 0.72f, w * 0.45f, 56f),
                    labelSp = minOf(h * 0.42f, w * 0.28f, 26f),
                    showLabel = true
                )
            } else {
                // a single cell: the + carries it alone, as large as the tile allows
                Look(plusSp = minOf(h * 0.74f, w * 0.74f), labelSp = 0f, showLabel = false)
            }
        }

        fun build(context: Context, widthDp: Int = 110, heightDp: Int = 40): RemoteViews {
            val look = lookFor(widthDp, heightDp)
            val views = RemoteViews(context.packageName, R.layout.widget_quick_add)
            views.setTextViewText(R.id.quick_plus, "+")
            views.setTextViewTextSize(R.id.quick_plus, TypedValue.COMPLEX_UNIT_SP, look.plusSp)
            views.setTextViewText(R.id.quick_label, context.getString(R.string.quick_add_label))
            views.setTextViewTextSize(R.id.quick_label, TypedValue.COMPLEX_UNIT_SP, if (look.showLabel) look.labelSp else 12f)
            views.setViewVisibility(R.id.quick_label, if (look.showLabel) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.quick_root, HouseWidgetProvider.addItemIntent(context))
            return views
        }
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int) {
        val o = manager.getAppWidgetOptions(id)
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110)
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 40)
        manager.updateAppWidget(id, build(context, w, h))
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) render(context, appWidgetManager, id)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        render(context, appWidgetManager, appWidgetId)
    }
}

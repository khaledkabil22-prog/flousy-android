package com.flousy.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import java.util.Locale

class BudgetWidgetProvider : AppWidgetProvider() {

    companion object {
        private fun openApp(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            return PendingIntent.getActivity(context, 21, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun monthName(): String {
            val cal = Calendar.getInstance()
            val month = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale("ar", "EG")) ?: ""
            return month + " " + cal.get(Calendar.YEAR)
        }

        fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_budget)
            val pal = Skin.palette(context)
            views.setInt(R.id.budget_root, "setBackgroundResource", if (pal.dark) R.drawable.widget_bg_dark else R.drawable.widget_bg)
            views.setTextColor(R.id.budget_month, pal.textMut)
            views.setTextColor(R.id.budget_sub, pal.textMut)
            views.setTextColor(R.id.budget_big, pal.accent)
            views.setTextColor(R.id.budget_spent, pal.text)
            views.setTextColor(R.id.budget_left, pal.accent)
            val budget = Store.budget(context)
            val spent = Store.spentThisMonth(context)

            views.setTextViewText(R.id.budget_month, monthName())
            views.setOnClickPendingIntent(R.id.budget_root, openApp(context))

            if (budget <= 0L) {
                views.setTextViewText(R.id.budget_big, "—")
                views.setTextViewText(R.id.budget_sub, "مفيش ميزانية متظبطة. افتح التطبيق وحددها.")
                views.setViewVisibility(R.id.budget_bar, View.GONE)
                views.setViewVisibility(R.id.budget_spent, View.GONE)
                views.setViewVisibility(R.id.budget_left, View.GONE)
            } else {
                val left = (budget - spent).coerceAtLeast(0L)
                val pct = ((spent.toDouble() / budget.toDouble()) * 100).toInt().coerceIn(0, 100)
                views.setTextViewText(R.id.budget_big, "\u200F" + Store.money(left) + Store.CUR)
                views.setTextViewText(R.id.budget_sub, "\u200Fفاضل من " + Store.money(budget))
                views.setViewVisibility(R.id.budget_bar, View.VISIBLE)
                views.setProgressBar(R.id.budget_bar, 100, pct, false)
                views.setViewVisibility(R.id.budget_spent, View.VISIBLE)
                views.setViewVisibility(R.id.budget_left, View.VISIBLE)
                views.setTextViewText(R.id.budget_spent, "\u200Fصرفت " + Store.money(spent))
                views.setTextViewText(R.id.budget_left, "\u200Fمتبقي " + Store.money(left))
            }
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, build(context))
        }
    }
}

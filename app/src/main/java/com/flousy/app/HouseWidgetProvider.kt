package com.flousy.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

class HouseWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE = "com.flousy.app.HOUSE_TOGGLE"
        const val ACTION_DELETE = "com.flousy.app.HOUSE_DELETE"
        const val MAX_ROWS = 6

        private val ROW_IDS = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5)
        private val TXT_IDS = intArrayOf(R.id.txt0, R.id.txt1, R.id.txt2, R.id.txt3, R.id.txt4, R.id.txt5)
        private val DEL_IDS = intArrayOf(R.id.del0, R.id.del1, R.id.del2, R.id.del3, R.id.del4, R.id.del5)

        private fun broadcast(context: Context, action: String, id: Long): PendingIntent {
            val i = Intent(context, HouseWidgetProvider::class.java)
            i.action = action
            i.data = Uri.parse("flousy://house/" + action + "/" + id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            return PendingIntent.getBroadcast(context, (action.hashCode() * 31 + id.toInt()), i, flags)
        }

        private fun openApp(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            return PendingIntent.getActivity(context, 11, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun addItemIntent(context: Context): PendingIntent {
            val i = Intent(context, AddItemActivity::class.java)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            return PendingIntent.getActivity(context, 12, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_house)
            val items = Store.items(context)

            views.setViewVisibility(R.id.widget_empty, if (items.isEmpty()) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_more, if (items.size > MAX_ROWS) View.VISIBLE else View.GONE)
            if (items.size > MAX_ROWS) {
                views.setTextViewText(R.id.widget_more, "+" + (items.size - MAX_ROWS) + " كمان")
            }

            for (i in 0 until MAX_ROWS) {
                if (i < items.size) {
                    val item = items[i]
                    val label = "\u200F" + if (item.price > 0) item.title + " · " + Store.money(item.price) else if (Store.pricing(item)) item.title + " · بيتسعّر..." else item.title
                    views.setViewVisibility(ROW_IDS[i], View.VISIBLE)
                    views.setTextViewText(TXT_IDS[i], label)
                    val flags = if (item.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG
                    views.setInt(TXT_IDS[i], "setPaintFlags", flags)
                    views.setTextColor(TXT_IDS[i], if (item.done) 0xFF9AA1AC.toInt() else 0xFF14181F.toInt())
                    views.setOnClickPendingIntent(ROW_IDS[i], broadcast(context, ACTION_TOGGLE, item.id))
                    views.setOnClickPendingIntent(DEL_IDS[i], broadcast(context, ACTION_DELETE, item.id))
                } else {
                    views.setViewVisibility(ROW_IDS[i], View.GONE)
                }
            }

            views.setOnClickPendingIntent(R.id.widget_add, addItemIntent(context))
            views.setOnClickPendingIntent(R.id.widget_head, openApp(context))
            return views
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, build(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_TOGGLE || action == ACTION_DELETE) {
            val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
            if (action == ACTION_TOGGLE) Store.toggleItem(context, id) else Store.deleteItem(context, id)
            Widgets.refreshAll(context)
        }
    }
}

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
        private val PRICE_IDS = intArrayOf(R.id.price0, R.id.price1, R.id.price2, R.id.price3, R.id.price4, R.id.price5)
        private val TICK_IDS = intArrayOf(R.id.tick0, R.id.tick1, R.id.tick2, R.id.tick3, R.id.tick4, R.id.tick5)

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

        /** How many rows fit in a widget of this height. Widgets cannot measure themselves, so the launcher tells us. */
        fun rowsFor(heightDp: Int): Int = when {
            heightDp <= 0 -> 4
            heightDp < 110 -> 2
            heightDp < 160 -> 3
            heightDp < 215 -> 4
            heightDp < 265 -> 5
            else -> MAX_ROWS
        }

        fun build(context: Context, layout: Int = R.layout.widget_house, maxRows: Int = MAX_ROWS): RemoteViews {
            val views = RemoteViews(context.packageName, layout)
            val items = Store.items(context)

            views.setTextViewText(R.id.widget_title, context.getString(R.string.house_widget_title))
            // the ones he already got sink to the bottom so a tap feels like it landed
            val ordered = items.sortedBy { it.done }
            val shown = maxRows.coerceIn(1, MAX_ROWS)
            val left = items.count { !it.done }
            views.setViewVisibility(R.id.widget_empty, if (left == 0) View.VISIBLE else View.GONE)
            views.setTextViewText(
                R.id.widget_empty,
                if (items.isEmpty()) "لسه مفيش حاجة في القايمة، زوّد اللي ناقص" else "خلصت القايمة كلها"
            )
            val hidden = (ordered.size - shown).coerceAtLeast(0)
            views.setViewVisibility(R.id.widget_more, if (hidden > 0) View.VISIBLE else View.GONE)
            if (hidden > 0) views.setTextViewText(R.id.widget_more, "+" + hidden + " كمان")

            for (i in 0 until MAX_ROWS) {
                if (i >= shown) {
                    views.setViewVisibility(ROW_IDS[i], View.GONE)
                    continue
                }
                if (i < ordered.size) {
                    val item = ordered[i]
                    views.setViewVisibility(ROW_IDS[i], View.VISIBLE)
                    views.setTextViewText(TXT_IDS[i], "\u200F" + item.title)
                    views.setTextViewText(
                        PRICE_IDS[i],
                        when {
                            item.price > 0 -> "\u200F" + Store.money(item.price) + Store.CUR
                            Store.pricing(item) -> "بيتسعّر..."
                            else -> ""
                        }
                    )
                    views.setTextViewText(TICK_IDS[i], if (item.done) "\u2713" else "\u25CB")
                    views.setTextColor(TICK_IDS[i], if (item.done) 0xFF1F9D63.toInt() else 0xFFC6CCD4.toInt())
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
        for (id in appWidgetIds) render(context, appWidgetManager, id)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle) {
        render(context, appWidgetManager, appWidgetId)
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int) {
        val h = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        manager.updateAppWidget(id, build(context, R.layout.widget_house, rowsFor(h)))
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

package com.flousy.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

/**
 * "طلبات البيت" on the home screen. Short lists are drawn as a compact card that hugs its content;
 * a list longer than the widget's space switches to a scrolling list so nothing is out of reach.
 */
class HouseWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE = "com.flousy.app.HOUSE_TOGGLE"
        const val ACTION_DELETE = "com.flousy.app.HOUSE_DELETE"
        const val ACTION_ITEM = "com.flousy.app.HOUSE_ITEM"
        const val MAX_ROWS = 6
        const val PRICE_PENDING = "بيتسعّر..."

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

        /** Tapping the card opens the requests page itself, not whatever screen the app was left on. */
        private fun openRequests(context: Context): PendingIntent {
            val i = Intent(context, MainActivity::class.java)
            i.putExtra(MainActivity.EXTRA_TAB, 2)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            return PendingIntent.getActivity(context, 11, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun addItemIntent(context: Context): PendingIntent {
            val i = Intent(context, AddItemActivity::class.java)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            return PendingIntent.getActivity(context, 12, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        /** Rows inside the scrolling list hand their id and action to this one template. */
        private fun itemTemplate(context: Context): PendingIntent {
            val i = Intent(context, HouseWidgetProvider::class.java)
            i.action = ACTION_ITEM
            i.data = Uri.parse("flousy://house/item")
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            return PendingIntent.getBroadcast(context, 41, i, flags)
        }

        /** The money total for the whole list, shown beside the title. */
        private fun totalLine(items: List<Item>): String {
            val total = items.sumOf { it.price }
            return if (total > 0L) "\u200F" + Store.money(total) + Store.CUR else ""
        }

        private fun emptyLine(items: List<Item>): String =
            if (items.isEmpty()) "لسه مفيش حاجة في القايمة، زوّد اللي ناقص" else "خلصت القايمة كلها"

        /** How many rows fit in a widget of this height. Widgets cannot measure themselves, so the launcher tells us. */
        fun rowsFor(heightDp: Int): Int = when {
            heightDp <= 0 -> 4
            heightDp < 110 -> 2
            heightDp < 160 -> 3
            heightDp < 215 -> 4
            heightDp < 265 -> 5
            else -> MAX_ROWS
        }

        /** True when the list is longer than the space, so it has to scroll. */
        fun scrolls(count: Int, shown: Int): Boolean = count > shown

        fun build(context: Context, layout: Int = R.layout.widget_house, maxRows: Int = MAX_ROWS): RemoteViews {
            val ordered = Store.items(context).sortedBy { it.done }
            val shown = maxRows.coerceIn(1, MAX_ROWS)
            return if (scrolls(ordered.size, shown)) scroll(context, ordered) else compact(context, layout, ordered, shown)
        }

        /** Everything fits: a card that hugs its content, so there is no dead space under the last row. */
        private fun compact(context: Context, layout: Int, ordered: List<Item>, shown: Int): RemoteViews {
            val views = RemoteViews(context.packageName, layout)
            val pal = Skin.palette(context)
            views.setInt(R.id.widget_head, "setBackgroundResource", if (pal.dark) R.drawable.widget_card_dark else R.drawable.widget_card)
            views.setTextColor(R.id.widget_empty, pal.textMut)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.house_widget_title))
            views.setTextViewText(R.id.widget_total, totalLine(ordered))
            views.setViewVisibility(R.id.widget_empty, if (ordered.isEmpty()) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_empty, emptyLine(ordered))

            for (i in 0 until MAX_ROWS) {
                if (i >= shown || i >= ordered.size) {
                    views.setViewVisibility(ROW_IDS[i], View.GONE)
                    continue
                }
                val item = ordered[i]
                views.setViewVisibility(ROW_IDS[i], View.VISIBLE)
                views.setTextViewText(TXT_IDS[i], "\u200F" + item.title)
                // an item still waiting on its price says so, exactly as it did before
                views.setTextViewText(
                    PRICE_IDS[i],
                    when {
                        item.price > 0L -> "\u200F" + Store.money(item.price) + Store.CUR
                        Store.pricing(item) -> PRICE_PENDING
                        else -> ""
                    }
                )
                views.setTextViewText(TICK_IDS[i], if (item.done) "\u2713" else "\u25CB")
                views.setTextColor(TICK_IDS[i], if (item.done) pal.accent else pal.tickIdle)
                views.setTextColor(PRICE_IDS[i], pal.textMut)
                views.setTextColor(DEL_IDS[i], pal.del)
                views.setInt(ROW_IDS[i], "setBackgroundResource", if (pal.dark) R.drawable.widget_row_divider_dark else R.drawable.widget_row_divider)
                views.setInt(
                    TXT_IDS[i], "setPaintFlags",
                    if (item.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG
                )
                views.setTextColor(TXT_IDS[i], if (item.done) pal.doneText else pal.text)
                views.setOnClickPendingIntent(ROW_IDS[i], broadcast(context, ACTION_TOGGLE, item.id))
                views.setOnClickPendingIntent(DEL_IDS[i], broadcast(context, ACTION_DELETE, item.id))
            }

            views.setOnClickPendingIntent(R.id.widget_head, openRequests(context))
            views.setOnClickPendingIntent(R.id.widget_root, openRequests(context))
            return views
        }

        /** More items than fit: the list scrolls inside the card so every one of them is reachable. */
        private fun scroll(context: Context, ordered: List<Item>): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_house_scroll)
            val pal = Skin.palette(context)
            views.setInt(R.id.widget_head, "setBackgroundResource", if (pal.dark) R.drawable.widget_card_dark else R.drawable.widget_card)
            views.setTextColor(R.id.widget_empty, pal.textMut)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.house_widget_title))
            views.setTextViewText(R.id.widget_total, totalLine(ordered))
            views.setEmptyView(R.id.house_list_view, R.id.widget_empty)
            views.setTextViewText(R.id.widget_empty, emptyLine(ordered))
            views.setRemoteAdapter(R.id.house_list_view, Intent(context, HouseWidgetService::class.java))
            views.setPendingIntentTemplate(R.id.house_list_view, itemTemplate(context))
            views.setOnClickPendingIntent(R.id.widget_head, openRequests(context))
            views.setOnClickPendingIntent(R.id.widget_root, openRequests(context))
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
        manager.notifyAppWidgetViewDataChanged(id, R.id.house_list_view)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        when (action) {
            ACTION_TOGGLE, ACTION_DELETE -> {
                val id = intent.data?.lastPathSegment?.toLongOrNull() ?: return
                if (action == ACTION_TOGGLE) Store.toggleItem(context, id) else Store.deleteItem(context, id)
                Widgets.refreshAll(context)
            }
            ACTION_ITEM -> {
                val id = intent.getLongExtra("id", 0L)
                if (id == 0L) return
                if (intent.getStringExtra("what") == "delete") Store.deleteItem(context, id) else Store.toggleItem(context, id)
                Widgets.refreshAll(context)
            }
        }
    }
}

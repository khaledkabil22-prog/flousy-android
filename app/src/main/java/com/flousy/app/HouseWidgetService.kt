package com.flousy.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.widget.RemoteViews
import android.widget.RemoteViewsService

/**
 * The scrolling half of the house widget: when the list is longer than the space, every item stays
 * reachable inside the widget instead of being cut off.
 */
class HouseWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = Factory(applicationContext)

    class Factory(private val c: Context) : RemoteViewsFactory {
        private var items: List<Item> = emptyList()

        override fun onCreate() {}

        override fun onDataSetChanged() {
            items = Store.items(c).sortedBy { it.done }
        }

        override fun onDestroy() {}

        override fun getCount(): Int = items.size

        override fun getViewAt(position: Int): RemoteViews? {
            val item = items.getOrNull(position) ?: return null
            val rv = RemoteViews(c.packageName, R.layout.widget_house_row)
            val pal = Skin.palette(c)
            rv.setInt(R.id.row_root, "setBackgroundResource", if (pal.dark) R.drawable.widget_row_divider_dark else R.drawable.widget_row_divider)
            rv.setTextViewText(R.id.tick, if (item.done) "\u2713" else "\u25CB")
            rv.setTextColor(R.id.tick, if (item.done) pal.accent else pal.tickIdle)
            rv.setTextColor(R.id.price, pal.textMut)
            rv.setTextColor(R.id.del, pal.del)
            rv.setTextViewText(R.id.txt, "\u200F" + item.title)
            rv.setTextColor(R.id.txt, if (item.done) pal.doneText else pal.text)
            rv.setInt(
                R.id.txt, "setPaintFlags",
                if (item.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG
            )
            rv.setTextViewText(
                R.id.price,
                when {
                    item.price > 0L -> "\u200F" + Store.money(item.price) + Store.CUR
                    Store.pricing(item) -> HouseWidgetProvider.PRICE_PENDING
                    else -> ""
                }
            )
            rv.setOnClickFillInIntent(R.id.row_root, Intent().putExtra("what", "toggle").putExtra("id", item.id))
            rv.setOnClickFillInIntent(R.id.del, Intent().putExtra("what", "delete").putExtra("id", item.id))
            return rv
        }

        override fun getLoadingView(): RemoteViews? = null

        override fun getViewTypeCount(): Int = 1

        override fun getItemId(position: Int): Long = items.getOrNull(position)?.id ?: position.toLong()

        override fun hasStableIds(): Boolean = true
    }

    companion object {
        fun notifyChanged(c: Context) {
            val am = AppWidgetManager.getInstance(c) ?: return
            val ids = am.getAppWidgetIds(android.content.ComponentName(c, HouseWidgetProvider::class.java))
            if (ids.isNotEmpty()) am.notifyAppWidgetViewDataChanged(ids, R.id.house_list_view)
        }
    }
}

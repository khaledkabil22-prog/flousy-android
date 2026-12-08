package com.flousy.app

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SyncTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test fun nameOnlyItemNeedsPriceThenInstinctFillsIt() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addItem(ctx, "زيت")
        val it0 = Store.items(ctx)[0]
        assertTrue(it0.needsPrice); assertEquals(0L, it0.price); assertTrue(Store.pricing(it0))
        val snap = Sync.snapshot(ctx)
        assertTrue(snap.getJSONArray("items").getJSONObject(0).getBoolean("needs_price"))
        val remote = JSONObject(snap.toString())
        val ro = remote.getJSONArray("items").getJSONObject(0)
        ro.put("price", 95).put("needs_price", false).put("price_source", "كارفور، سعر اليوم")
        Sync.merge(ctx, remote)
        val it1 = Store.items(ctx)[0]
        assertEquals(95L, it1.price); assertFalse(it1.needsPrice); assertEquals("كارفور، سعر اليوم", it1.source)
    }

    @Test fun deletedItemsDoNotComeBack() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addItem(ctx, "أرز")
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        Store.deleteItem(ctx, Store.items(ctx)[0].id)
        Sync.merge(ctx, remote)
        assertTrue(Store.items(ctx).isEmpty())
    }

    @Test fun manualPriceOverride() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addItem(ctx, "سكر")
        Store.setItemPrice(ctx, Store.items(ctx)[0].id, 40)
        assertFalse(Store.pricing(Store.items(ctx)[0]))
    }

    @Test fun reminderStaysInWindow() {
        val cal = Calendar.getInstance().apply { set(2026, 11, 9, 22, 30, 0) }
        val t = Reminders.nextTime(cal.timeInMillis, 180, false, "10:00", "00:00")
        val k = Calendar.getInstance().apply { timeInMillis = t }
        assertEquals(10, k.get(Calendar.HOUR_OF_DAY))
        val cal2 = Calendar.getInstance().apply { set(2026, 11, 9, 11, 0, 0) }
        val t2 = Reminders.nextTime(cal2.timeInMillis, 180, false, "10:00", "00:00")
        assertEquals(14, Calendar.getInstance().apply { timeInMillis = t2 }.get(Calendar.HOUR_OF_DAY))
    }
}

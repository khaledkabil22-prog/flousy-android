package com.flousy.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PriceHistoryTest {

    @Test
    fun aMovedPriceKeepsTheOneBeforeIt() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "كيس لبن", 23)
        val id = Store.items(ctx).first().id
        Store.setItemPrice(ctx, id, 25)
        val item = Store.items(ctx).first()
        assertEquals(25L, item.price)
        assertEquals(23L, item.prevPrice)
    }

    @Test
    fun theFirstPriceHasNothingToCompareWith() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "كيس لبن")
        val id = Store.items(ctx).first().id
        Store.setItemPrice(ctx, id, 25)
        assertEquals(25L, Store.items(ctx).first().price)
        assertEquals(0L, Store.items(ctx).first().prevPrice)
    }

    @Test
    fun theWidgetFallsBackToItsLastSnapshot() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "زيت", 180)
        ctx.getSharedPreferences("flousy_store", 0).edit().remove("items").commit()
        val items = Store.items(ctx)
        assertEquals(1, items.size)
        assertEquals("زيت", items.first().title)
    }
}

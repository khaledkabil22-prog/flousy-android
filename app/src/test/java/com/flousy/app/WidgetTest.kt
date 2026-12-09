package com.flousy.app

import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WidgetTest {

    @Test
    fun houseWidgetShowsItemsAndHidesEmptySlots() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "زيت", 180)
        Store.addItem(ctx, "أرز", 150)
        val first = Store.items(ctx).first()
        Store.toggleItem(ctx, first.id)

        val root = HouseWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))

        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.row0).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.row1).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.row2).visibility)
        // the ticked one sinks to the bottom, so the still-wanted item comes first
        assertTrue(root.findViewById<TextView>(R.id.txt0).text.toString().contains("أرز"))
        assertTrue(root.findViewById<TextView>(R.id.txt1).text.toString().contains("زيت"))
        assertEquals("\u25CB", root.findViewById<TextView>(R.id.tick0).text.toString())
        assertEquals("\u2713", root.findViewById<TextView>(R.id.tick1).text.toString())
        assertTrue(root.findViewById<TextView>(R.id.price0).text.toString().contains("150"))
        assertEquals(View.GONE, root.findViewById<View>(R.id.widget_empty).visibility)
    }

    @Test
    fun anItemStillWaitingOnItsPriceSaysSo() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "كيس لبن بخيره نص لتر")
        Store.addItem(ctx, "كيلو طماطم", 22)
        val root = HouseWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("بيتسعّر...", root.findViewById<TextView>(R.id.price0).text.toString())
        assertTrue(root.findViewById<TextView>(R.id.price1).text.toString().contains("22"))
    }

    @Test
    fun aRowThatOwesNoPriceStaysEmpty() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf(Item(1L, "كيس لبن", 0L, false, false)))
        val root = HouseWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("", root.findViewById<TextView>(R.id.price0).text.toString())
    }

    @Test
    fun aLongerListSwitchesToTheScrollableCard() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        for (t in listOf("زيت", "أرز", "شاي", "سكر", "لبن")) Store.addItem(ctx, t, 100)
        // five items in a space that fits four: the widget scrolls instead of cutting them off
        assertTrue(HouseWidgetProvider.scrolls(5, 4))
        assertFalse(HouseWidgetProvider.scrolls(4, 4))
        // and every one of them is in the list the widget scrolls through
        val f = HouseWidgetService.Factory(ctx)
        f.onDataSetChanged()
        assertEquals(5, f.count)
        assertNotNull(f.getViewAt(4))
    }

    @Test
    fun theScrolledRowCarriesItsItemAndItsActions() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "كيس لبن بخيره نص لتر", 0)
        val f = HouseWidgetService.Factory(ctx)
        f.onDataSetChanged()
        val row = f.getViewAt(0)!!.apply(ctx, FrameLayout(ctx))
        assertTrue(row.findViewById<TextView>(R.id.txt).text.toString().contains("لبن"))
        assertEquals("بيتسعّر...", row.findViewById<TextView>(R.id.price).text.toString())
        assertNotNull(row.findViewById<View>(R.id.tick))
        assertNotNull(row.findViewById<View>(R.id.del))
    }

    @Test
    fun theQuickAddTileIsOneTapToTheAddScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        val root = QuickAddWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("زوّد طلب", root.findViewById<TextView>(R.id.quick_label).text.toString())
        // a single cell keeps only the +, and it fills the tile
        val square = QuickAddWidgetProvider.lookFor(40, 40)
        assertFalse(square.showLabel)
        assertTrue(square.plusSp >= 26f)
        val tiny = QuickAddWidgetProvider.build(ctx, 40, 40).apply(ctx, FrameLayout(ctx))
        assertEquals(View.GONE, tiny.findViewById<View>(R.id.quick_label).visibility)
        // the type grows with the tile
        val two = QuickAddWidgetProvider.lookFor(110, 40)
        val wide = QuickAddWidgetProvider.lookFor(250, 60)
        assertTrue(two.showLabel && wide.showLabel)
        assertTrue(wide.plusSp > two.plusSp)
        assertTrue(wide.labelSp > two.labelSp)
        assertTrue(two.plusSp > 26f && two.labelSp > 15f)
    }

    @Test
    fun theHeaderCarriesTheMoneyTotal() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        Store.addItem(ctx, "زيت", 180)
        Store.addItem(ctx, "أرز", 150)
        val root = HouseWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        val total = root.findViewById<TextView>(R.id.widget_total).text.toString()
        assertTrue(total.contains("330"))
    }

    @Test
    fun aSmallWidgetShowsFewerRows() {
        assertEquals(2, HouseWidgetProvider.rowsFor(100))
        assertEquals(4, HouseWidgetProvider.rowsFor(200))
        assertEquals(6, HouseWidgetProvider.rowsFor(320))
    }
}

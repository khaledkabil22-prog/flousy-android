package com.flousy.app

import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.junit.Assert.assertEquals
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
    fun houseWidgetKeepsWhatFitsAndSaysHowManyMore() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        for (t in listOf("زيت", "أرز", "شاي", "سكر")) Store.addItem(ctx, t, 100)
        val root = HouseWidgetProvider.build(ctx, R.layout.widget_house, 2).apply(ctx, FrameLayout(ctx))
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.row1).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.row2).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.widget_more).visibility)
        assertTrue(root.findViewById<TextView>(R.id.widget_more).text.toString().contains("2"))
    }

    @Test
    fun houseWidgetEmptyState() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        val root = HouseWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.widget_empty).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.row0).visibility)
    }

    @Test
    fun budgetWidgetWithBudget() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveExpenses(ctx, mutableListOf())
        Store.setBudget(ctx, 4500)
        Store.addExpense(ctx, "ساندوتش", 405)
        val root = BudgetWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("\u200F4,095\u00A0ج.م", root.findViewById<TextView>(R.id.budget_big).text.toString())
        assertTrue(root.findViewById<TextView>(R.id.budget_spent).text.toString().contains("405"))
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.budget_bar).visibility)
        val bar = root.findViewById<ProgressBar>(R.id.budget_bar)
        assertEquals(9, bar.progress)
    }

    @Test
    fun budgetWidgetWithoutBudget() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveExpenses(ctx, mutableListOf())
        Store.setBudget(ctx, 0)
        val root = BudgetWidgetProvider.build(ctx).apply(ctx, FrameLayout(ctx))
        assertEquals("—", root.findViewById<TextView>(R.id.budget_big).text.toString())
        assertEquals(View.GONE, root.findViewById<View>(R.id.budget_bar).visibility)
    }
}

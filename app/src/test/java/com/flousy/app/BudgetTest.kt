package com.flousy.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BudgetTest {

    private fun ctx() = RuntimeEnvironment.getApplication()

    @Test
    fun theLimitForAMonthIsThatMonthsRowOrTheNewestEarlierOne() {
        val c = ctx()
        Store.saveBudgets(c, emptyList())
        assertNull(Store.limitOrNull(c, "fuel", "2026-12"))
        Store.setBudgetRow(c, "fuel", 800L, "2026-11", 1000L)
        assertEquals(800L, Store.limitOrNull(c, "fuel", "2026-11"))
        // a later month with no row of its own keeps the last one set
        assertEquals(800L, Store.limitOrNull(c, "fuel", "2026-12"))
        // a change writes a new row and leaves the old month alone
        Store.setBudgetRow(c, "fuel", 900L, "2026-12", 2000L)
        assertEquals(800L, Store.limitOrNull(c, "fuel", "2026-11"))
        assertEquals(900L, Store.limitOrNull(c, "fuel", "2026-12"))
        // clearing this month is a real zero, not a fallback to November
        Store.setBudgetRow(c, "fuel", 0L, "2026-12", 3000L)
        assertEquals(0L, Store.limitOrNull(c, "fuel", "2026-12"))
        // an older change never overwrites a newer one
        Store.setBudgetRow(c, "fuel", 5000L, "2026-12", 2500L)
        assertEquals(0L, Store.limitOrNull(c, "fuel", "2026-12"))
        // types keep their own limits
        assertNull(Store.limitOrNull(c, "food", "2026-12"))
    }

    @Test
    fun lastMonthIsComparedOnlyUpToTheSameDay() {
        val now = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026); set(Calendar.MONTH, Calendar.DECEMBER); set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val (from, to) = Store.lastMonthSameSpan(now)
        val f = Calendar.getInstance().apply { timeInMillis = from }
        assertEquals(2026, f.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, f.get(Calendar.MONTH))
        assertEquals(1, f.get(Calendar.DAY_OF_MONTH))
        assertEquals(0, f.get(Calendar.HOUR_OF_DAY))
        // 8 days and 18 hours into the month, so the window ends on the same point in November
        val t = Calendar.getInstance().apply { timeInMillis = to }
        assertEquals(Calendar.NOVEMBER, t.get(Calendar.MONTH))
        assertEquals(9, t.get(Calendar.DAY_OF_MONTH))
        assertEquals(18, t.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun spendInsideAWindowCountsOnlyThatWindow() {
        val c = ctx()
        val base = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026); set(Calendar.MONTH, Calendar.NOVEMBER); set(Calendar.DAY_OF_MONTH, 5)
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        Store.saveExpenses(c, mutableListOf(
            Expense(1L, "قديم", 100L, base - 40L * 86400000L, "fuel", ""),
            Expense(2L, "جوّه", 200L, base, "fuel", ""),
            Expense(3L, "بعد", 300L, base + 40L * 86400000L, "fuel", "")
        ))
        assertEquals(200L, Store.spentBetween(c, base - 86400000L, base + 86400000L))
    }
}

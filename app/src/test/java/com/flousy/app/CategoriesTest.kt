package com.flousy.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CategoriesTest {

    @Test
    fun theStarterSetLoadsWithParentsAndSubs() {
        val ctx = RuntimeEnvironment.getApplication()
        Categories.invalidate()
        val all = Categories.all(ctx)
        assertTrue(all.size >= 8)
        val food = all.first { it.id == "food" }
        assertEquals("أكل وشرب", food.name)
        assertTrue(food.subs.any { it.id == "coffee" })
        assertEquals("قهوة", Categories.subNameOf(ctx, "coffee"))
        assertEquals("food", Categories.parentOfSub(ctx, "coffee")?.id)
    }

    @Test
    fun anUnknownIdFallsToOtherAndNothingIsInvented() {
        val ctx = RuntimeEnvironment.getApplication()
        Categories.invalidate()
        assertEquals("other", Categories.parentOf(ctx, "", ""))
        assertEquals("other", Categories.parentOf(ctx, "no_such_cat", ""))
        assertEquals("حاجات تانية", Categories.nameOf(ctx, "no_such_cat"))
        assertEquals("", Categories.label(ctx, "", ""))
    }

    @Test
    fun spendIsTotalledByParentAndBySub() {
        val ctx = RuntimeEnvironment.getApplication()
        Store.saveItems(ctx, mutableListOf())
        val now = System.currentTimeMillis()
        Store.addExpense(ctx, "قهوة", 35, "food", "coffee")
        Store.addExpense(ctx, "بقالة", 200, "food", "grocery")
        Store.addExpense(ctx, "تاكسي", 60, "transport", "taxi")
        Store.addExpense(ctx, "حاجة غريبة", 10)
        val from = now - 60_000
        val to = now + 60_000
        val byParent = Store.spendByParent(ctx, from, to).toMap()
        assertEquals(235L, byParent["food"])
        assertEquals(60L, byParent["transport"])
        // an expense with no category is counted, never dropped and never guessed
        assertEquals(10L, byParent["other"])
        val bySub = Store.spendBySub(ctx, "food", from, to).toMap()
        assertEquals(35L, bySub["coffee"])
        assertEquals(200L, bySub["grocery"])
    }

    @Test
    fun aCategoryWrittenBySyncIsMergedOverTheStarterSet() {
        val ctx = RuntimeEnvironment.getApplication()
        Categories.invalidate()
        Store.setCategoriesRaw(ctx, "[{\"id\":\"gym\",\"name\":\"جيم\",\"subs\":[]}]")
        assertEquals("جيم", Categories.nameOf(ctx, "gym"))
        // the starter set is still there
        assertEquals("أكل وشرب", Categories.nameOf(ctx, "food"))
        Store.setCategoriesRaw(ctx, "")
    }
}

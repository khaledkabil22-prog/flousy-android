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
    @org.junit.Before fun before() { Sync.enabled = false }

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

    private fun remoteWith(price: Int, at: Long?, by: String): JSONObject {
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        val ro = remote.getJSONArray("items").getJSONObject(0)
        ro.put("price", price).put("needs_price", false).put("price_source", "متوسط السوق").put("price_by", by)
        if (at != null) ro.put("price_updated_at", at) else ro.remove("price_updated_at")
        return remote
    }

    @Test fun instinctPriceBeatsOldPhonePrice() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addItem(ctx, "رز")
        val id = Store.items(ctx)[0].id
        Store.saveItemsRaw(ctx, listOf(Store.items(ctx)[0].copy(price = 25, needsPrice = false, source = "old", priceBy = "instinct", priceAt = 1000L)))
        Sync.merge(ctx, remoteWith(35, 2000L, "instinct"))
        assertEquals(35L, Store.items(ctx).first { it.id == id }.price)
        // remote without timestamp also wins over a non-manual local price
        Sync.merge(ctx, remoteWith(40, null, "instinct"))
        assertEquals(40L, Store.items(ctx)[0].price)
    }

    @Test fun newerManualPriceBeatsOlderInstinctPrice() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addItem(ctx, "سكر")
        Store.setItemPrice(ctx, Store.items(ctx)[0].id, 50)
        Sync.merge(ctx, remoteWith(35, 1000L, "instinct"))
        assertEquals(50L, Store.items(ctx)[0].price)
        Sync.merge(ctx, remoteWith(35, null, "instinct"))
        assertEquals(50L, Store.items(ctx)[0].price)
        Sync.merge(ctx, remoteWith(60, System.currentTimeMillis() + 10_000, "instinct"))
        assertEquals(60L, Store.items(ctx)[0].price)
    }

    @Test fun weekStartsSundayAndWeeklyBudgetSyncs() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        val wed = Calendar.getInstance().apply { set(2026, 11, 9, 15, 0, 0) }.timeInMillis // Wed Dec 9 2026
        val start = Calendar.getInstance().apply { timeInMillis = Store.weekStart(wed) }
        assertEquals(Calendar.SUNDAY, start.get(Calendar.DAY_OF_WEEK))
        assertEquals(6, start.get(Calendar.DAY_OF_MONTH))
        Store.setWeeklyBudget(ctx, 800)
        assertEquals(800L, Sync.snapshot(ctx).getLong("weekly_budget"))
        Store.addExpense(ctx, "x", 120)
        assertEquals(120L, Store.spentThisWeek(ctx))
    }

    @Test fun quickParse() {
        assertEquals(Pair("بقالة", 50L), Store.parseQuick("بقالة 50"))
        assertEquals(Pair("بقالة", 50L), Store.parseQuick("50 بقالة"))
        assertEquals(Pair("بقالة", 50L), Store.parseQuick("بقالة ٥٠ ج.م"))
        assertEquals(Pair("زيت", 1250L), Store.parseQuick("زيت 1,250 جنيه"))
        assertEquals(Pair("سكر", 0L), Store.parseQuick("سكر"))
        assertEquals(Pair("", 75L), Store.parseQuick("٧٥"))
    }

    @Test fun instinctAllowanceWinsOverOlderAndManualBeatsOlderInstinct() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        remote.put("weekly_budget", 600).put("allowance_by", "instinct").put("allowance_set_at", 1000L).put("allowance_note", "سبب")
        Sync.merge(ctx, remote)
        assertEquals(600L, Store.weeklyBudget(ctx)); assertEquals("instinct", Store.allowanceBy(ctx)); assertEquals("سبب", Store.allowanceNote(ctx))
        Store.setWeeklyBudget(ctx, 450)
        assertEquals("user", Store.allowanceBy(ctx))
        Sync.merge(ctx, remote)
        assertEquals(450L, Store.weeklyBudget(ctx))
        remote.put("weekly_budget", 700).put("allowance_set_at", System.currentTimeMillis() + 5000)
        Sync.merge(ctx, remote)
        assertEquals(700L, Store.weeklyBudget(ctx)); assertEquals("instinct", Store.allowanceBy(ctx))
    }

    @Test fun categoryFromInstinctIsKept() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addExpense(ctx, "قهوة", 40)
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        remote.getJSONArray("expenses").getJSONObject(0).put("category", "مش ضروري")
        Sync.merge(ctx, remote)
        assertEquals("مش ضروري", Store.expenses(ctx)[0].category)
        assertEquals(1, Store.expenses(ctx).size)
    }

    private fun cal(y: Int, mo: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { set(y, mo, d, h, 0, 0) }.timeInMillis

    @Test fun weeklyLeftoverRollsIntoSavingsOnce() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.rollover(ctx, cal(2026, 11, 7))
        Store.setWeeklyBudget(ctx, 800)
        Store.saveExpenses(ctx, listOf(Expense(1, "a", 300, cal(2026, 11, 8))))
        val w2 = cal(2026, 11, 14)
        Store.rollover(ctx, w2)
        assertEquals(500L, Store.savingsBalance(ctx))
        Store.rollover(ctx, w2)
        Store.rollover(ctx, cal(2026, 11, 15))
        assertEquals(500L, Store.savingsBalance(ctx))
        Store.rollover(ctx, cal(2026, 11, 29))
        assertEquals(500L + 800L + 800L, Store.savingsBalance(ctx))
        val rate = Store.savingsRate(ctx)!!
        assertEquals(3, rate.first)
        assertEquals(700L, rate.second)
    }

    @Test fun overspentWeekAddsNothingAndManualWorks() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.rollover(ctx, cal(2026, 11, 7))
        Store.setWeeklyBudget(ctx, 800)
        Store.saveExpenses(ctx, listOf(Expense(1, "a", 1000, cal(2026, 11, 8))))
        Store.rollover(ctx, cal(2026, 11, 14))
        assertEquals(0L, Store.savingsBalance(ctx))
        Store.addSavingsManual(ctx, 200)
        Store.addSavingsManual(ctx, -50)
        assertEquals(150L, Store.savingsBalance(ctx))
        assertEquals(150L, Sync.snapshot(ctx).getLong("savings"))
    }

    @Test fun goalComesFromTheFileAndStaleLocalNeverWins() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(Store.goalShown(ctx))
        assertEquals("", Store.goalName(ctx))
        assertEquals(0L, Store.goalTarget(ctx))
        val snap = Sync.snapshot(ctx)
        assertEquals("", snap.optString("savings_goal_name"))
        assertEquals(0L, snap.getLong("savings_goal_target"))
        // the file carries the real goal
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        remote.put("savings_goal_name", "عجلة").put("savings_goal_target", 10000)
            .put("savings_goal_by", "instinct").put("savings_goal_set_at", 1796764030823L)
        Sync.merge(ctx, remote)
        assertTrue(Store.goalShown(ctx))
        assertEquals("عجلة", Store.goalName(ctx))
        assertEquals(10000L, Store.goalTarget(ctx))
        // a phone still holding the old phone goal with no set time cannot win or come back
        val stale = JSONObject().put("savings_goal_name", "تليفون جديد").put("savings_goal_target", 35000).put("savings_goal_set_at", 0L)
        Sync.merge(ctx, stale)
        assertEquals("عجلة", Store.goalName(ctx))
        assertEquals(10000L, Store.goalTarget(ctx))
        // his own edit wins until something newer arrives
        Store.setGoal(ctx, "لابتوب", 20000)
        Sync.merge(ctx, remote)
        assertEquals("لابتوب", Store.goalName(ctx))
    }

    @Test fun legacyAllowanceIsKeptButNeverLabelledInstinct() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        remote.put("weekly_budget", 1000).put("allowance_by", "").put("allowance_set_at", 0)
        Sync.merge(ctx, remote)
        assertEquals(1000L, Store.weeklyBudget(ctx))
        assertEquals("", Store.allowanceBy(ctx))
        assertEquals(0L, Store.allowanceAt(ctx))
        assertEquals(0L, Sync.snapshot(ctx).getLong("weekly_budget"))
        assertFalse(Store.allowanceShown(ctx))
        remote.put("weekly_budget", 800).put("allowance_by", "instinct").put("allowance_set_at", 9000L).put("allowance_note", "سبب")
        Sync.merge(ctx, remote)
        assertEquals(800L, Store.weeklyBudget(ctx))
        assertEquals("instinct", Store.allowanceBy(ctx))
        Store.setWeeklyBudget(ctx, 650)
        remote.put("weekly_budget", 700).put("allowance_set_at", 1000L)
        Sync.merge(ctx, remote)
        assertEquals(650L, Store.weeklyBudget(ctx))
        assertEquals("user", Store.allowanceBy(ctx))
    }

    @Test fun sourcedRemoteAllowanceShowsAndStaleLocalCannotWin() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.setAllowanceRaw(ctx, 1000, "", 0L, "")
        assertFalse(Store.allowanceShown(ctx))
        val remote = JSONObject(Sync.snapshot(ctx).toString())
        remote.put("weekly_budget", 12000).put("allowance_by", "instinct")
            .put("allowance_set_at", 1796762346168L).put("allowance_note", "الحد الأسبوعي")
        Sync.merge(ctx, remote)
        assertTrue(Store.allowanceShown(ctx))
        assertEquals(12000L, Store.weeklyBudget(ctx))
        assertEquals("instinct", Store.allowanceBy(ctx))
        assertEquals("الحد الأسبوعي", Store.allowanceNote(ctx))
        assertEquals(1796762346168L, Store.allowanceAt(ctx))
        assertEquals(12000L, Sync.snapshot(ctx).getLong("weekly_budget"))
        val stale = JSONObject().put("weekly_budget", 1000).put("allowance_by", "").put("allowance_set_at", 0L)
        Sync.merge(ctx, stale)
        assertEquals(12000L, Store.weeklyBudget(ctx))
        assertTrue(Store.allowanceShown(ctx))
    }

    @Test fun clearedAllowanceStaysCleared() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        // phone still holds the old unsourced 1000, the other side says 0 with no timestamp
        Store.setAllowanceRaw(ctx, 1000, "", 0L, "")
        Sync.merge(ctx, JSONObject().put("weekly_budget", 0).put("allowance_by", "").put("allowance_set_at", 0L))
        assertEquals(0L, Store.weeklyBudget(ctx))
        assertFalse(Store.allowanceShown(ctx))
        assertEquals(0L, Sync.snapshot(ctx).getLong("weekly_budget"))
        // and it can never render as a limit of zero: nothing moves in savings either
        Store.rollover(ctx, System.currentTimeMillis())
        assertEquals(0L, Store.savingsBalance(ctx))
        // a sourced allowance cleared later by a newer timestamp also stays cleared
        Store.setAllowanceRaw(ctx, 9000, "instinct", 1000L, "note")
        assertTrue(Store.allowanceShown(ctx))
        Sync.merge(ctx, JSONObject().put("weekly_budget", 0).put("allowance_by", "").put("allowance_set_at", 5000L))
        assertEquals(0L, Store.weeklyBudget(ctx))
        assertFalse(Store.allowanceShown(ctx))
    }

    @Test fun snapshotNeverUploadsAnUnsourcedAllowance() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.setAllowanceRaw(ctx, 1000, "instinct", 0L, "قديم")
        val s = Sync.snapshot(ctx)
        assertEquals(0L, s.getLong("weekly_budget"))
        assertEquals("", s.optString("allowance_by"))
        assertEquals("", s.optString("allowance_note"))
        Store.setAllowanceRaw(ctx, 1000, "instinct", 5000L, "سبب")
        val s2 = Sync.snapshot(ctx)
        assertEquals(1000L, s2.getLong("weekly_budget"))
        assertEquals("instinct", s2.optString("allowance_by"))
        assertEquals("سبب", s2.optString("allowance_note"))
    }

    @Test fun unsourcedGoalIsNeverUploaded() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.setGoalRaw(ctx, "تليفون جديد", 35000L, 0L, "")
        assertFalse(Store.goalShown(ctx))
        val s = Sync.snapshot(ctx)
        assertEquals("", s.optString("savings_goal_name"))
        assertEquals(0L, s.getLong("savings_goal_target"))
        assertEquals("", s.optString("savings_goal_by"))
    }

    @Test fun savingsBalanceSurvivesGoalChanges() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Store.addSavingsManual(ctx, 2500, "تحويش")
        assertEquals(2500L, Store.savingsBalance(ctx))
        val bike = JSONObject().put("savings_goal_name", "عجلة").put("savings_goal_target", 10000)
            .put("savings_goal_by", "instinct").put("savings_goal_set_at", 1796764030823L)
        Sync.merge(ctx, bike)
        assertEquals(2500L, Store.savingsBalance(ctx))
        assertEquals(1, Store.savingsLog(ctx).size)
        assertEquals("عجلة", Store.goalName(ctx))
        Store.setGoal(ctx, "لابتوب", 20000)
        assertEquals(2500L, Store.savingsBalance(ctx))
        assertEquals(1, Store.savingsLog(ctx).size)
        val snap = Sync.snapshot(ctx)
        assertEquals(2500L, snap.getLong("savings"))
        assertEquals(1, snap.getJSONArray("savings_log").length())
        // a sync that brings the same log back must not double it
        Sync.merge(ctx, JSONObject(snap.toString()))
        assertEquals(2500L, Store.savingsBalance(ctx))
        assertEquals(1, Store.savingsLog(ctx).size)
    }
}

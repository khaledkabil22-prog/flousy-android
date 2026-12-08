package com.flousy.app

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

data class Item(val id: Long, val title: String, val price: Long, val done: Boolean, val needsPrice: Boolean = false, val source: String = "", val priceBy: String = "", val priceAt: Long = 0L)
data class Expense(val id: Long, val title: String, val amount: Long, val at: Long, val category: String = "")
data class Saving(val id: Long, val at: Long, val amount: Long, val kind: String, val note: String, val weekStart: Long)
data class Income(val id: Long, val title: String, val amount: Long, val at: Long, val period: String)

object Store {
    private const val PREFS = "flousy_store"
    private const val K_ITEMS = "items"
    private const val K_EXPENSES = "expenses"
    private const val K_INCOMES = "incomes"
    private const val K_BUDGET = "budget"

    private fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun newId(ids: List<Long>): Long = maxOf(System.currentTimeMillis(), (ids.maxOrNull() ?: 0L) + 1L)

    // ---- budget ----
    fun budget(c: Context): Long = p(c).getLong(K_BUDGET, 0L)

    fun setBudget(c: Context, value: Long) {
        p(c).edit().putLong(K_BUDGET, value).putBoolean("dirty", true).apply()
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    fun setBudgetRaw(c: Context, value: Long) {
        p(c).edit().putLong(K_BUDGET, value).apply()
    }

    // ---- weekly allowance (own limit, week starts Sunday) ----
    fun weeklyBudget(c: Context): Long = p(c).getLong("weekly", 0L)

    /** Manual change by the user: clearly marked so Instinct can tell it from its own number. */
    fun setWeeklyBudget(c: Context, value: Long) {
        p(c).edit().putLong("weekly", value).putString("allow_by", "user").putLong("allow_at", System.currentTimeMillis()).putString("allow_note", "").apply()
        Sync.touch(c)
    }

    fun setWeeklyRaw(c: Context, value: Long) { p(c).edit().putLong("weekly", value).apply() }

    fun allowanceBy(c: Context): String = p(c).getString("allow_by", "") ?: ""
    fun allowanceAt(c: Context): Long = p(c).getLong("allow_at", 0L)
    fun allowanceNote(c: Context): String = p(c).getString("allow_note", "") ?: ""

    /** A number only counts as the allowance when it says when it was set. Unsourced numbers are ignored. */
    fun allowanceShown(c: Context): Boolean = weeklyBudget(c) > 0L && allowanceAt(c) > 0L

    fun setAllowanceRaw(c: Context, weekly: Long, by: String, at: Long, note: String) {
        p(c).edit().putLong("weekly", weekly).putString("allow_by", by).putLong("allow_at", at).putString("allow_note", note).apply()
    }

    fun weekStart(now: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val back = cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
        cal.add(Calendar.DAY_OF_YEAR, -back)
        return cal.timeInMillis
    }

    fun spentThisWeek(c: Context, now: Long = System.currentTimeMillis()): Long {
        val start = weekStart(now)
        return expenses(c).filter { it.at >= start }.sumOf { it.amount }
    }

    // ---- savings pot (balance = sum of log entries; weekly leftovers roll in once per week) ----
    fun savingsLog(c: Context): MutableList<Saving> {
        val raw = p(c).getString("sav_log", "") ?: ""
        val out = mutableListOf<Saving>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Saving(o.optLong("id"), o.optLong("at"), o.optLong("amount"), o.optString("kind", "manual"), o.optString("note"), o.optLong("week_start")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveSavingsLog(c: Context, list: List<Saving>) {
        val arr = JSONArray()
        for (e in list) arr.put(JSONObject().put("id", e.id).put("at", e.at).put("amount", e.amount).put("kind", e.kind).put("note", e.note).put("week_start", e.weekStart))
        p(c).edit().putString("sav_log", arr.toString()).apply()
    }

    fun savingsBalance(c: Context): Long = savingsLog(c).sumOf { it.amount }

    fun rolledUpTo(c: Context): Long = p(c).getLong("rolled", 0L)
    fun setRolledUpTo(c: Context, v: Long) { p(c).edit().putLong("rolled", v).apply() }

    // ---- savings goal (defaults to the phone goal; Instinct or the user can change it) ----
    fun goalName(c: Context): String = p(c).getString("goal_name", "") ?: ""
    fun goalTarget(c: Context): Long = p(c).getLong("goal_target", 0L)
    fun goalAt(c: Context): Long = p(c).getLong("goal_at", 0L)
    fun goalBy(c: Context): String = p(c).getString("goal_by", "") ?: ""

    fun setGoalRaw(c: Context, name: String, target: Long, at: Long, by: String) {
        p(c).edit().putString("goal_name", name).putLong("goal_target", target).putLong("goal_at", at).putString("goal_by", by).apply()
    }

    /** A goal only counts when it came with a set time, so a stale local copy can never win. */
    fun goalShown(c: Context): Boolean = goalAt(c) > 0L && goalName(c).isNotEmpty() && goalTarget(c) > 0L

    fun setGoal(c: Context, name: String, target: Long) {
        setGoalRaw(c, name, target, System.currentTimeMillis(), "user")
        Sync.touch(c)
    }

    /** Honest rate: average of the last up to 4 finished weeks (zero weeks count). Null with fewer than 2 finished weeks. */
    fun savingsRate(c: Context): Pair<Int, Long>? {
        val first = p(c).getLong("rolled_first", 0L)
        val upTo = rolledUpTo(c)
        if (first <= 0L || upTo <= first) return null
        val weeks = Math.round((upTo - first) / (7.0 * 86400000.0)).toInt()
        if (weeks < 2) return null
        val n = minOf(4, weeks)
        val from = upTo - n * 7L * 86400000L - 3600000L * 12
        val sum = savingsLog(c).filter { it.kind == "week" && it.weekStart >= from }.sumOf { it.amount }
        return Pair(n, sum / n)
    }

    fun addSavingsManual(c: Context, amount: Long, note: String = "") {
        if (amount == 0L) return
        val list = savingsLog(c)
        var id = System.currentTimeMillis()
        while (list.any { it.id == id }) id += 1
        list.add(Saving(id, System.currentTimeMillis(), amount, "manual", note, 0L))
        saveSavingsLog(c, list)
        Sync.touch(c)
    }

    private fun nextWeek(start: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = start }
        cal.add(Calendar.DAY_OF_YEAR, 7)
        return cal.timeInMillis
    }

    /** Adds the unspent part of every finished week to savings, once per week. Safe to call any time. */
    const val SAVINGS_ON = true

    fun rollover(c: Context, now: Long = System.currentTimeMillis()) {
        if (!SAVINGS_ON) return
        synchronized(this) {
            val cur = weekStart(now)
            var upTo = rolledUpTo(c)
            if (upTo <= 0L) { setRolledUpTo(c, cur); p(c).edit().putLong("rolled_first", cur).apply(); return }
            if (upTo >= cur) return
            val weekly = if (allowanceAt(c) > 0L) weeklyBudget(c) else 0L
            val log = savingsLog(c)
            val ex = expenses(c)
            var guard = 0
            var changed = false
            while (upTo < cur && guard < 520) {
                val end = nextWeek(upTo)
                if (weekly > 0L && log.none { it.kind == "week" && it.weekStart == upTo }) {
                    val spent = ex.filter { it.at >= upTo && it.at < end }.sumOf { it.amount }
                    val left = weekly - spent
                    if (left > 0L) {
                        log.add(Saving(upTo, end, left, "week", "", upTo))
                        changed = true
                    }
                }
                upTo = end
                guard++
            }
            if (changed) saveSavingsLog(c, log)
            setRolledUpTo(c, upTo)
            if (changed) Sync.touch(c)
        }
    }

    fun isDirty(c: Context): Boolean = p(c).getBoolean("dirty", false)
    fun clearDirty(c: Context) { p(c).edit().putBoolean("dirty", false).apply() }

    // ---- reminder settings ----
    fun reminderMinutes(c: Context): Int = p(c).getInt("rem_min", 180)
    fun reminderRandom(c: Context): Boolean = p(c).getBoolean("rem_rand", false)
    fun reminderFrom(c: Context): String = p(c).getString("rem_from", "10:00") ?: "10:00"
    fun reminderTo(c: Context): String = p(c).getString("rem_to", "00:00") ?: "00:00"

    fun setSettingsRaw(c: Context, minutes: Int, random: Boolean, from: String, to: String) {
        p(c).edit().putInt("rem_min", minutes).putBoolean("rem_rand", random).putString("rem_from", from).putString("rem_to", to).apply()
    }

    fun setSettings(c: Context, minutes: Int, random: Boolean, from: String, to: String) {
        setSettingsRaw(c, minutes, random, from, to)
        p(c).edit().putBoolean("dirty", true).apply()
        Sync.touch(c)
    }

    // ---- advice from Instinct ----
    fun advice(c: Context): String = p(c).getString("advice", "") ?: ""
    fun setAdvice(c: Context, s: String) { p(c).edit().putString("advice", s).apply() }

    // ---- deleted ids (so synced deletions do not come back) ----
    fun tombstones(c: Context): Set<Long> {
        val raw = p(c).getString("tomb", "") ?: ""
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()
    }
    fun saveTombstones(c: Context, s: Set<Long>) { p(c).edit().putString("tomb", s.joinToString(",")).apply() }
    private fun tomb(c: Context, id: Long) { saveTombstones(c, tombstones(c) + id) }

    // ---- household items ----
    fun items(c: Context): MutableList<Item> {
        val raw = p(c).getString(K_ITEMS, "") ?: ""
        val out = mutableListOf<Item>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Item(o.optLong("id"), o.optString("title"), o.optLong("price"), o.optBoolean("done"), o.optBoolean("needs_price"), o.optString("source"), o.optString("price_by"), o.optLong("price_at")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveItems(c: Context, list: List<Item>) {
        val arr = JSONArray()
        for (it in list) {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("price", it.price)
                    .put("done", it.done)
                    .put("needs_price", it.needsPrice)
                    .put("source", it.source)
                    .put("price_by", it.priceBy)
                    .put("price_at", it.priceAt)
            )
        }
        p(c).edit().putString(K_ITEMS, arr.toString()).apply()
    }

    fun saveItemsRaw(c: Context, list: List<Item>) = saveItems(c, list)
    fun saveExpensesRaw(c: Context, list: List<Expense>) = saveExpenses(c, list)
    fun saveIncomesRaw(c: Context, list: List<Income>) = saveIncomes(c, list)

    /** Name-only by default: price 0 means Instinct will price it. */
    fun addItem(c: Context, title: String, price: Long = 0L) {
        val list = items(c)
        list.add(Item(newId(list.map { it.id }), title, price, false, price <= 0L, if (price > 0L) "manual" else "", if (price > 0L) "manual" else "", if (price > 0L) System.currentTimeMillis() else 0L))
        saveItems(c, list)
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    fun setItemPrice(c: Context, id: Long, price: Long) {
        val list = items(c)
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) {
            list[i] = list[i].copy(price = price, needsPrice = price <= 0L, source = if (price > 0L) "manual" else "", priceBy = if (price > 0L) "manual" else "", priceAt = System.currentTimeMillis())
            saveItems(c, list)
            Widgets.refreshAll(c)
            Sync.touch(c)
        }
    }

    fun pricing(i: Item): Boolean = i.needsPrice && i.price <= 0L

    fun toggleItem(c: Context, id: Long) {
        val list = items(c)
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) {
            list[i] = list[i].copy(done = !list[i].done)
            saveItems(c, list)
            Widgets.refreshAll(c)
            Sync.touch(c)
        }
    }

    fun deleteItem(c: Context, id: Long) {
        saveItems(c, items(c).filter { it.id != id })
        tomb(c, id)
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    // ---- expenses ----
    fun expenses(c: Context): MutableList<Expense> {
        val raw = p(c).getString(K_EXPENSES, "") ?: ""
        val out = mutableListOf<Expense>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Expense(o.optLong("id"), o.optString("title"), o.optLong("amount"), o.optLong("at"), o.optString("category")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveExpenses(c: Context, list: List<Expense>) {
        val arr = JSONArray()
        for (it in list) {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount).put("at", it.at).put("category", it.category))
        }
        p(c).edit().putString(K_EXPENSES, arr.toString()).apply()
    }

    fun addExpense(c: Context, title: String, amount: Long) {
        val list = expenses(c)
        list.add(Expense(newId(list.map { it.id }), title, amount, System.currentTimeMillis()))
        saveExpenses(c, list)
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    fun deleteExpense(c: Context, id: Long) {
        saveExpenses(c, expenses(c).filter { it.id != id })
        tomb(c, id)
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    fun spentThisMonth(c: Context): Long {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH)
        return expenses(c).filter {
            val k = Calendar.getInstance().apply { timeInMillis = it.at }
            k.get(Calendar.YEAR) == y && k.get(Calendar.MONTH) == m
        }.sumOf { it.amount }
    }

    // ---- incomes ----
    fun incomes(c: Context): MutableList<Income> {
        val raw = p(c).getString(K_INCOMES, "") ?: ""
        val out = mutableListOf<Income>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Income(o.optLong("id"), o.optString("title"), o.optLong("amount"), o.optLong("at"), o.optString("period")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveIncomes(c: Context, list: List<Income>) {
        val arr = JSONArray()
        for (it in list) {
            arr.put(
                JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount)
                    .put("at", it.at).put("period", it.period)
            )
        }
        p(c).edit().putString(K_INCOMES, arr.toString()).apply()
    }

    fun addIncome(c: Context, title: String, amount: Long, period: String) {
        val list = incomes(c)
        list.add(Income(newId(list.map { it.id }), title, amount, System.currentTimeMillis(), period))
        saveIncomes(c, list)
        Sync.touch(c)
    }

    fun deleteIncome(c: Context, id: Long) {
        saveIncomes(c, incomes(c).filter { it.id != id })
        tomb(c, id)
        Sync.touch(c)
    }

    // ---- formatting helpers ----
    const val CUR = "\u00A0ج.م"

    fun money(n: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

    /** Amount plus the currency drawn smaller but on the same baseline, so the two read as one number. */
    fun amountSpan(n: Long, frac: Float = 0.6f, prefix: String = ""): CharSequence {
        val num = prefix + money(n)
        val full = num + CUR
        val sp = SpannableString(full)
        sp.setSpan(RelativeSizeSpan(frac), num.length, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return sp
    }

    /** "بقالة 50", "50 بقالة", "بقالة ٥٠ ج.م", "بقالة" -> (name, price). Price 0 when none. */
    fun parseQuick(raw: String): Pair<String, Long> {
        val map = "٠١٢٣٤٥٦٧٨٩"
        val sb = StringBuilder()
        for (ch in raw) {
            val idx = map.indexOf(ch)
            sb.append(if (idx >= 0) ('0' + idx) else if (ch == '٫') '.' else if (ch == '٬') ',' else ch)
        }
        var t = sb.toString().replace(Regex("(ج\\.?\\s?م\\.?|جنيها|جنيه|جم|EGP|LE)", RegexOption.IGNORE_CASE), " ").trim()
        val end = Regex("(\\d[\\d,]*(?:\\.\\d+)?)\\s*$").find(t)
        if (end != null) {
            val num = end.groupValues[1].replace(",", "").substringBefore(".").toLongOrNull() ?: 0L
            return Pair(t.substring(0, end.range.first).trim(), num)
        }
        val start = Regex("^\\s*(\\d[\\d,]*(?:\\.\\d+)?)").find(t)
        if (start != null) {
            val num = start.groupValues[1].replace(",", "").substringBefore(".").toLongOrNull() ?: 0L
            return Pair(t.substring(start.range.last + 1).trim(), num)
        }
        return Pair(t.trim(), 0L)
    }

    fun parseNum(raw: String): Long {
        val map = "٠١٢٣٤٥٦٧٨٩"
        val sb = StringBuilder()
        for (ch in raw) {
            val idx = map.indexOf(ch)
            when {
                ch.isDigit() -> sb.append(ch)
                idx >= 0 -> sb.append(idx)
            }
        }
        return sb.toString().toLongOrNull() ?: 0L
    }
}

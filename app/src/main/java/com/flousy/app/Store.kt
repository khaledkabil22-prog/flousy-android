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

data class Item(val id: Long, val title: String, val price: Long, val done: Boolean, val needsPrice: Boolean = false, val source: String = "", val priceBy: String = "", val priceAt: Long = 0L, val prevPrice: Long = 0L, val prevAt: Long = 0L)
data class BudgetRow(val category: String, val limit: Long, val month: String, val setAt: Long)
data class ExpenseLine(val name: String, val qty: Double, val unit: String, val price: Double)
data class Expense(val id: Long, val title: String, val amount: Long, val at: Long, val category: String = "", val sub: String = "", val lines: List<ExpenseLine> = emptyList())
data class Saving(val id: Long, val at: Long, val amount: Long, val kind: String, val note: String, val weekStart: Long)
data class Income(val id: Long, val title: String, val amount: Long, val at: Long, val period: String)

object Store {
    private const val PREFS = "flousy_store"
    private const val K_ITEMS = "items"
    private const val K_EXPENSES = "expenses"
    private const val K_INCOMES = "incomes"
    private const val K_BUDGET = "budget"
    private const val K_SNAP = "widget_items_snapshot"

    private fun p(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun newId(ids: List<Long>): Long = maxOf(System.currentTimeMillis(), (ids.maxOrNull() ?: 0L) + 1L)

    // ---- budget ----
    fun budget(c: Context): Long =
        limitOrNull(c, "", monthKeyOf(System.currentTimeMillis())) ?: p(c).getLong(K_BUDGET, 0L)

    fun setBudget(c: Context, value: Long) {
        p(c).edit().putLong(K_BUDGET, value).putBoolean("dirty", true).apply()
        setBudgetRow(c, "", value, monthKeyOf(System.currentTimeMillis()))
    }

    // ---- limits per type, one row per change (see docs/data-format.md) ----
    private const val K_BUDGETS = "budgets"

    fun budgets(c: Context): MutableList<BudgetRow> {
        val raw = p(c).getString(K_BUDGETS, "") ?: ""
        val out = mutableListOf<BudgetRow>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val month = o.optString("month", "")
                if (month.isEmpty()) continue
                out.add(BudgetRow(o.optString("category", ""), o.optLong("limit", 0L), month, o.optLong("set_at", 0L)))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveBudgets(c: Context, list: List<BudgetRow>) {
        val arr = JSONArray()
        for (b in list) arr.put(JSONObject().put("category", b.category).put("limit", b.limit).put("month", b.month).put("set_at", b.setAt))
        p(c).edit().putString(K_BUDGETS, arr.toString()).apply()
    }

    /** One row per type per month; a newer change replaces the older one for that month. */
    fun setBudgetRow(c: Context, category: String, limit: Long, month: String, setAt: Long = System.currentTimeMillis()) {
        val list = budgets(c)
        val i = list.indexOfFirst { it.category == category && it.month == month }
        if (i >= 0) {
            if (setAt < list[i].setAt) return
            list[i] = BudgetRow(category, limit, month, setAt)
        } else {
            list.add(BudgetRow(category, limit, month, setAt))
        }
        saveBudgets(c, list)
        p(c).edit().putBoolean("dirty", true).apply()
        Widgets.refreshAll(c)
        Sync.touch(c)
    }

    fun monthKeyOf(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    /** The limit in force for a type in a month: that month's row, else the newest earlier one. Null when none. */
    fun limitOrNull(c: Context, category: String, month: String): Long? {
        val rows = budgets(c).filter { it.category == category }
        if (rows.isEmpty()) return null
        rows.firstOrNull { it.month == month }?.let { return it.limit }
        return rows.filter { it.month < month }.maxByOrNull { it.month }?.limit
    }

    /** Spend inside a window. */
    fun spentBetween(c: Context, from: Long, to: Long): Long = expenses(c).filter { it.at in from..to }.sumOf { it.amount }

    /** The same stretch of last month, so a month is compared only up to the same day. */
    fun lastMonthSameSpan(now: Long): Pair<Long, Long> {
        val thisStart = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val elapsed = (now - thisStart).coerceAtLeast(0L)
        val lastStart = Calendar.getInstance().apply { timeInMillis = thisStart; add(Calendar.MONTH, -1) }.timeInMillis
        val lastEnd = Calendar.getInstance().apply { timeInMillis = lastStart; add(Calendar.MONTH, 1) }.timeInMillis - 1L
        return lastStart to minOf(lastStart + elapsed, lastEnd)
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

    // ---- sync credential: kept encrypted on this phone, never in the build ----
    fun syncToken(c: Context): String = Secret.get(c)
    fun setSyncToken(c: Context, v: String) {
        Secret.put(c, v.trim())
        if (v.isBlank()) setSyncStatus(c, "none")
    }
    fun syncStatus(c: Context): String = p(c).getString("sync_status", "none") ?: "none"
    fun setSyncStatus(c: Context, v: String) {
        p(c).edit().putString("sync_status", v).putLong("sync_checked", System.currentTimeMillis()).apply()
    }
    fun syncChecked(c: Context): Long = p(c).getLong("sync_checked", 0L)

    /** When the next reminder is due. The watchdog uses it to notice a lost alarm. */
    fun reminderPlanAt(c: Context): Long = p(c).getLong("rem_plan_at", 0L)
    fun setReminderPlanAt(c: Context, v: Long) { p(c).edit().putLong("rem_plan_at", v).apply() }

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
        val stored = p(c).getString(K_ITEMS, "") ?: ""
        // if the list itself is gone (a widget redrawn before the store is readable), fall back to the
        // last thing the widget showed rather than going blank
        val raw = if (stored.isEmpty()) p(c).getString(K_SNAP, "") ?: "" else stored
        val out = mutableListOf<Item>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Item(o.optLong("id"), o.optString("title"), o.optLong("price"), o.optBoolean("done"), o.optBoolean("needs_price"), o.optString("source"), o.optString("price_by"), o.optLong("price_at"), o.optLong("prev_price"), o.optLong("prev_at")))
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
                    .put("prev_price", it.prevPrice)
                    .put("prev_at", it.prevAt)
            )
        }
        val json = arr.toString()
        p(c).edit().putString(K_ITEMS, json).putString(K_SNAP, json).apply()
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
            val old = list[i]
            val moved = old.price > 0L && price > 0L && old.price != price
            list[i] = old.copy(
                price = price, needsPrice = price <= 0L,
                source = if (price > 0L) "manual" else "", priceBy = if (price > 0L) "manual" else "",
                priceAt = System.currentTimeMillis(),
                prevPrice = if (moved) old.price else old.prevPrice,
                prevAt = if (moved) (if (old.priceAt > 0L) old.priceAt else System.currentTimeMillis()) else old.prevAt
            )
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
                out.add(Expense(o.optLong("id"), o.optString("title"), o.optLong("amount"), o.optLong("at"), o.optString("category"), o.optString("subcategory"), readLines(o.optJSONArray("lines"))))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun linesJson(lines: List<ExpenseLine>): JSONArray {
        val a = JSONArray()
        for (l in lines) a.put(JSONObject().put("name", l.name).put("quantity", l.qty).put("unit", l.unit).put("price", l.price))
        return a
    }

    fun readLines(arr: JSONArray?): List<ExpenseLine> {
        if (arr == null) return emptyList()
        val out = mutableListOf<ExpenseLine>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").trim()
            if (name.isEmpty()) continue
            out.add(ExpenseLine(name, if (o.has("quantity")) o.optDouble("quantity", 1.0) else 1.0, o.optString("unit", ""), o.optDouble("price", 0.0)))
        }
        return out
    }

    /** A price with piastres only when it has them: 27 not 27.00, and 27.5 when it does. */
    fun num(v: Double): String {
        val f = NumberFormat.getNumberInstance(Locale.US)
        f.maximumFractionDigits = 2
        f.minimumFractionDigits = 0
        return f.format(v)
    }

    fun saveExpenses(c: Context, list: List<Expense>) {
        val arr = JSONArray()
        for (it in list) {
            val o = JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount).put("at", it.at).put("category", it.category).put("subcategory", it.sub)
            if (it.lines.isNotEmpty()) o.put("lines", linesJson(it.lines))
            arr.put(o)
        }
        p(c).edit().putString(K_EXPENSES, arr.toString()).apply()
    }

    fun addExpense(c: Context, title: String, amount: Long, category: String = "", sub: String = "") {
        val list = expenses(c)
        list.add(Expense(newId(list.map { it.id }), title, amount, System.currentTimeMillis(), category, sub))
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

    fun setExpenseCategory(c: Context, id: Long, category: String, sub: String) {
        val list = expenses(c)
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(category = category, sub = sub)
        saveExpenses(c, list)
        markCatAt(c, id)
        Sync.touch(c)
    }

    // ---- who owns a category tag: the file, unless this phone changed it after the last sync ----
    fun lastSyncAt(c: Context): Long = p(c).getLong("last_sync_at", 0L)
    fun setLastSyncAt(c: Context, at: Long) { p(c).edit().putLong("last_sync_at", at).apply() }

    private fun catAtMap(c: Context): MutableMap<Long, Long> {
        val out = mutableMapOf<Long, Long>()
        val raw = p(c).getString("cat_at", "") ?: ""
        if (raw.isEmpty()) return out
        try {
            val o = JSONObject(raw)
            for (k in o.keys()) {
                val id = k.toLongOrNull() ?: continue
                out[id] = o.optLong(k, 0L)
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun catAt(c: Context, id: Long): Long = catAtMap(c)[id] ?: 0L

    /** Record that the tag was set on this phone, so a sync never overwrites it with an older file value. */
    fun markCatAt(c: Context, id: Long, at: Long = System.currentTimeMillis()) {
        val m = catAtMap(c)
        if (at <= 0L) m.remove(id) else m[id] = at
        val o = JSONObject()
        for ((k, v) in m) o.put(k.toString(), v)
        p(c).edit().putString("cat_at", o.toString()).apply()
    }

    // ---- his own edits to the type-suggestion table ----
    private fun hintsList(c: Context, key: String): MutableList<Hints.Rule> {
        val out = mutableListOf<Hints.Rule>()
        val raw = p(c).getString(key, "") ?: ""
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val kw = o.optString("kw", "").trim()
                val cat = o.optString("category", "").trim()
                if (kw.isEmpty()) continue
                out.add(Hints.Rule(kw, cat, o.optString("sub", "").trim()))
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun saveHints(c: Context, key: String, list: List<Hints.Rule>) {
        val arr = JSONArray()
        for (r in list) arr.put(JSONObject().put("kw", r.kw).put("category", r.category).put("sub", r.sub))
        p(c).edit().putString(key, arr.toString()).apply()
        Hints.invalidate()
    }

    fun hintsAdded(c: Context): MutableList<Hints.Rule> = hintsList(c, "hints_added")
    fun setHintsAdded(c: Context, list: List<Hints.Rule>) = saveHints(c, "hints_added", list)

    fun hintsRemoved(c: Context): MutableList<String> {
        val out = mutableListOf<String>()
        val raw = p(c).getString("hints_removed", "") ?: ""
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) out.add(arr.optString(i, ""))
        } catch (e: Exception) {
        }
        return out
    }

    fun setHintsRemoved(c: Context, list: List<String>) {
        val arr = JSONArray()
        for (k in list) arr.put(k)
        p(c).edit().putString("hints_removed", arr.toString()).apply()
        Hints.invalidate()
    }

    fun categoriesRaw(c: Context): String = p(c).getString("categories", "") ?: ""

    fun setCategoriesRaw(c: Context, json: String) {
        p(c).edit().putString("categories", json).apply()
        Categories.invalidate()
    }

    /** Spend per parent category id inside a window, in one pass. */
    fun spendByParent(c: Context, from: Long, to: Long): List<Pair<String, Long>> {
        val out = LinkedHashMap<String, Long>()
        for (e in expenses(c)) {
            if (e.at < from || e.at > to) continue
            val parent = Categories.parentOf(c, e.category, e.sub)
            out[parent] = (out[parent] ?: 0L) + e.amount
        }
        return out.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    /** Spend inside one parent, broken down by sub id ("" means the parent itself). */
    fun spendBySub(c: Context, parent: String, from: Long, to: Long): List<Pair<String, Long>> {
        val out = LinkedHashMap<String, Long>()
        for (e in expenses(c)) {
            if (e.at < from || e.at > to) continue
            if (Categories.parentOf(c, e.category, e.sub) != parent) continue
            out[e.sub] = (out[e.sub] ?: 0L) + e.amount
        }
        return out.entries.sortedByDescending { it.value }.map { it.key to it.value }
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

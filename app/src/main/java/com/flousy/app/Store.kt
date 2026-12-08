package com.flousy.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

data class Item(val id: Long, val title: String, val price: Long, val done: Boolean, val needsPrice: Boolean = false, val source: String = "", val priceBy: String = "", val priceAt: Long = 0L)
data class Expense(val id: Long, val title: String, val amount: Long, val at: Long)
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

    fun setWeeklyBudget(c: Context, value: Long) {
        p(c).edit().putLong("weekly", value).putBoolean("dirty", true).apply()
        Sync.touch(c)
    }

    fun setWeeklyRaw(c: Context, value: Long) { p(c).edit().putLong("weekly", value).apply() }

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
                out.add(Expense(o.optLong("id"), o.optString("title"), o.optLong("amount"), o.optLong("at")))
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun saveExpenses(c: Context, list: List<Expense>) {
        val arr = JSONArray()
        for (it in list) {
            arr.put(JSONObject().put("id", it.id).put("title", it.title).put("amount", it.amount).put("at", it.at))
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

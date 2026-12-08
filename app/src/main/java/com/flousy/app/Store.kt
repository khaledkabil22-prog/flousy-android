package com.flousy.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

data class Item(val id: Long, val title: String, val price: Long, val done: Boolean)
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

    private fun newId(ids: List<Long>): Long = (ids.maxOrNull() ?: 0L) + 1L

    // ---- budget ----
    fun budget(c: Context): Long = p(c).getLong(K_BUDGET, 0L)

    fun setBudget(c: Context, value: Long) {
        p(c).edit().putLong(K_BUDGET, value).apply()
        Widgets.refreshAll(c)
    }

    // ---- household items ----
    fun items(c: Context): MutableList<Item> {
        val raw = p(c).getString(K_ITEMS, "") ?: ""
        val out = mutableListOf<Item>()
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Item(o.optLong("id"), o.optString("title"), o.optLong("price"), o.optBoolean("done")))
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
            )
        }
        p(c).edit().putString(K_ITEMS, arr.toString()).apply()
    }

    fun addItem(c: Context, title: String, price: Long) {
        val list = items(c)
        list.add(Item(newId(list.map { it.id }), title, price, false))
        saveItems(c, list)
        Widgets.refreshAll(c)
    }

    fun toggleItem(c: Context, id: Long) {
        val list = items(c)
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) {
            list[i] = list[i].copy(done = !list[i].done)
            saveItems(c, list)
            Widgets.refreshAll(c)
        }
    }

    fun deleteItem(c: Context, id: Long) {
        saveItems(c, items(c).filter { it.id != id })
        Widgets.refreshAll(c)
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
    }

    fun deleteExpense(c: Context, id: Long) {
        saveExpenses(c, expenses(c).filter { it.id != id })
        Widgets.refreshAll(c)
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
    }

    fun deleteIncome(c: Context, id: Long) {
        saveIncomes(c, incomes(c).filter { it.id != id })
    }

    // ---- formatting helpers ----
    fun money(n: Long): String = NumberFormat.getIntegerInstance(Locale.US).format(n)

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

package com.flousy.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What type a movement probably belongs to, worked out on the phone from the words in its name.
 * A plain lookup table: no model, no network. The table ships with the app and he can add to it or
 * delete from it in الإعدادات; his changes are stored beside it and never touch the shipped list.
 */
object Hints {
    data class Rule(val kw: String, val category: String, val sub: String)

    @Volatile private var cache: List<Rule>? = null

    fun invalidate() {
        cache = null
    }

    /** Arabic spellings vary with ة/ه, أ/ا and ى/ي, so both sides are compared after this. */
    fun norm(s: String): String {
        val b = StringBuilder()
        for (ch in s) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> b.append('ا')
                'ى' -> b.append('ي')
                'ة' -> b.append('ه')
                'ـ' -> {}
                in '\u064B'..'\u0652' -> {}
                else -> b.append(ch)
            }
        }
        return b.toString().lowercase().replace(Regex("\\s+"), " ").trim()
    }

    private fun shipped(c: Context): List<Rule> {
        val out = mutableListOf<Rule>()
        try {
            val raw = c.assets.open("hints.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONObject(raw).optJSONArray("rules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val kw = o.optString("kw", "").trim()
                val cat = o.optString("category", "").trim()
                if (kw.isEmpty() || cat.isEmpty()) continue
                out.add(Rule(kw, cat, o.optString("sub", "").trim()))
            }
        } catch (e: Exception) {
        }
        return out
    }

    /** The shipped table plus his own additions, minus the words he deleted. */
    fun all(c: Context): List<Rule> {
        cache?.let { return it }
        val removed = Store.hintsRemoved(c).map { norm(it) }.toSet()
        val merged = LinkedHashMap<String, Rule>()
        for (r in shipped(c)) merged[norm(r.kw)] = r
        for (r in Store.hintsAdded(c)) merged[norm(r.kw)] = r
        val out = merged.values.filter { norm(it.kw) !in removed }
        cache = out
        return out
    }

    /** The longest keyword found inside the text wins, so "فاتورة مياه" beats "مياه". */
    fun suggest(c: Context, text: String): Rule? {
        val t = norm(text)
        if (t.isEmpty()) return null
        var best: Rule? = null
        for (r in all(c)) {
            val k = norm(r.kw)
            if (k.isEmpty() || !t.contains(k)) continue
            if (best == null || k.length > norm(best.kw).length) best = r
        }
        return best
    }

    fun add(c: Context, kw: String, category: String, sub: String) {
        val k = kw.trim()
        if (k.isEmpty() || category.isEmpty()) return
        val list = Store.hintsAdded(c).filter { norm(it.kw) != norm(k) }.toMutableList()
        list.add(Rule(k, category, sub))
        Store.setHintsAdded(c, list)
        Store.setHintsRemoved(c, Store.hintsRemoved(c).filter { norm(it) != norm(k) })
        invalidate()
    }

    fun remove(c: Context, kw: String) {
        val k = norm(kw)
        if (k.isEmpty()) return
        Store.setHintsAdded(c, Store.hintsAdded(c).filter { norm(it.kw) != k })
        val removed = Store.hintsRemoved(c).filter { norm(it) != k }.toMutableList()
        removed.add(kw.trim())
        Store.setHintsRemoved(c, removed)
        invalidate()
    }

    /** Every rule that decides the type, so he can see and prune the table. */
    fun count(c: Context): Int = all(c).size
}

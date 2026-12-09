package com.flousy.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SubCat(val id: String, val name: String)
data class Cat(val id: String, val name: String, val subs: List<SubCat>)

/**
 * One list for both sides: the starter set bundled with the app, plus anything data.json adds.
 * Ids are the truth; the Arabic names are only what we show.
 */
object Categories {

    const val OTHER = "other"

    private var cache: List<Cat>? = null

    fun all(c: Context): List<Cat> {
        cache?.let { return it }
        val out = mutableListOf<Cat>()
        val seen = mutableSetOf<String>()
        for (raw in listOf(asset(c), Store.categoriesRaw(c))) {
            if (raw.isEmpty()) continue
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id").trim()
                    if (id.isEmpty() || !seen.add(id)) continue
                    val subs = mutableListOf<SubCat>()
                    val sa = o.optJSONArray("subs")
                    if (sa != null) for (k in 0 until sa.length()) {
                        val s = sa.getJSONObject(k)
                        val sid = s.optString("id").trim()
                        if (sid.isNotEmpty()) subs.add(SubCat(sid, s.optString("name", sid)))
                    }
                    out.add(Cat(id, o.optString("name", id), subs))
                }
            } catch (e: Exception) {
            }
        }
        if (out.none { it.id == OTHER }) out.add(Cat(OTHER, "حاجات تانية", emptyList()))
        cache = out
        return out
    }

    private fun asset(c: Context): String = try {
        val text = c.assets.open("categories.json").bufferedReader().use { it.readText() }
        JSONObject(text).optJSONArray("categories")?.toString() ?: ""
    } catch (e: Exception) {
        ""
    }

    fun nameOf(c: Context, id: String): String =
        all(c).firstOrNull { it.id == id }?.name ?: "حاجات تانية"

    fun subNameOf(c: Context, id: String): String =
        all(c).firstNotNullOfOrNull { cat -> cat.subs.firstOrNull { it.id == id }?.name } ?: ""

    fun parentOfSub(c: Context, subId: String): Cat? =
        all(c).firstOrNull { cat -> cat.subs.any { it.id == subId } }

    /** The parent id an expense belongs to, falling back to حاجات تانية rather than inventing one. */
    fun parentOf(c: Context, category: String, sub: String): String = when {
        category.isNotEmpty() && all(c).any { it.id == category } -> category
        sub.isNotEmpty() -> parentOfSub(c, sub)?.id ?: OTHER
        else -> OTHER
    }

    /** A label like "أكل وشرب · قهوة", or nothing when the expense carries no category at all. */
    fun label(c: Context, category: String, sub: String): String {
        if (category.isEmpty() && sub.isEmpty()) return ""
        val parent = if (category.isNotEmpty()) all(c).firstOrNull { it.id == category } else parentOfSub(c, sub)
        val parentName = parent?.name ?: "حاجات تانية"
        val subName = if (sub.isNotEmpty()) subNameOf(c, sub) else ""
        return if (subName.isEmpty()) parentName else parentName + " · " + subName
    }

    fun invalidate() {
        cache = null
    }
}

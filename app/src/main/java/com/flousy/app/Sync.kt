package com.flousy.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Local-first sync with the private flousy-data repo. Fails quietly; the app always works offline. */
object Sync {
    @Volatile var enabled: Boolean = true
    private const val BASE = "https://api.github.com/repos/khaledkabil22-prog/flousy-data/contents/"
    private val lock = Any()
    @Volatile private var pending = false

    private fun token(c: Context): String = Store.syncToken(c)

    fun active(c: Context): Boolean = enabled && token(c).isNotBlank()

    /** Called after any local change: push soon, debounced. */
    fun touch(c: Context) {
        if (!active(c)) return
        val ctx = c.applicationContext
        if (pending) return
        pending = true
        Thread {
            try {
                Thread.sleep(2500)
            } catch (e: Exception) {
            }
            pending = false
            syncNow(ctx)
        }.start()
    }

    fun syncAsync(c: Context, done: (() -> Unit)? = null) {
        if (!active(c)) return
        val ctx = c.applicationContext
        Thread {
            val ok = syncNow(ctx)
            if (ok) done?.invoke()
        }.start()
    }

    private class Remote(val json: JSONObject?, val sha: String?)

    private fun request(method: String, path: String, body: String?, tok: String): Pair<Int, String> {
        val conn = URL(BASE + path).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Authorization", "Bearer " + tok)
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "flousy-android")
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
        conn.disconnect()
        return Pair(code, text)
    }

    private fun fetch(path: String, tok: String): Remote? {
        val (code, text) = request("GET", path, null, tok)
        if (code == 404) return Remote(null, null)
        if (code !in 200..299) return null
        val o = JSONObject(text)
        val raw = String(Base64.decode(o.getString("content").replace("\n", ""), Base64.DEFAULT), Charsets.UTF_8)
        return Remote(JSONObject(raw), o.optString("sha"))
    }

    fun syncNow(c: Context): Boolean {
        if (!enabled) return false
        val tok = token(c)
        if (tok.isBlank()) {
            Store.setSyncStatus(c, "none")
            return false
        }
        synchronized(lock) {
            try {
                val remote = fetch("data.json", tok)
                if (remote == null) {
                    Store.setSyncStatus(c, "fail")
                    return false
                }
                if (remote.json != null) merge(c, remote.json)
                val body = JSONObject()
                    .put("message", "sync from phone")
                    .put("content", Base64.encodeToString(snapshot(c, remote.json).toString(2).toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
                if (remote.sha != null) body.put("sha", remote.sha)
                val (code, _) = request("PUT", "data.json", body.toString(), tok)
                if (code in 200..299) {
                    Store.clearDirty(c)
                    Store.setSyncStatus(c, "ok")
                } else {
                    Store.setSyncStatus(c, "fail")
                }
                try {
                    val adv = fetch("advice.json", tok)
                    val card = adv?.json?.optString("card", "") ?: ""
                    if (card.isNotEmpty()) Store.setAdvice(c, card)
                } catch (e: Exception) {
                }
                Widgets.refreshAll(c)
                return code in 200..299
            } catch (e: Exception) {
                Store.setSyncStatus(c, "fail")
                return false
            }
        }
    }

    /** Does the saved token really reach the data repo? Used by the settings status line. */
    fun check(c: Context): Boolean {
        if (!enabled) return false
        val tok = token(c)
        if (tok.isBlank()) {
            Store.setSyncStatus(c, "none")
            return false
        }
        return try {
            val (code, _) = request("GET", "data.json", null, tok)
            val ok = code in 200..299
            Store.setSyncStatus(c, if (ok) "ok" else "fail")
            ok
        } catch (e: Exception) {
            Store.setSyncStatus(c, "fail")
            false
        }
    }

    private fun iso(): String {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(Date())
    }

    /** The row the file already holds for this id, so a field the phone does not own is never dropped. */
    private fun baseRow(base: JSONObject?, key: String, id: Long): JSONObject? {
        val arr = base?.optJSONArray(key) ?: return null
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            if (o.optLong("id", -1L) == id) return o
        }
        return null
    }

    /**
     * The whole file as this phone would write it. When the file we just read is passed as [base],
     * every row starts from that copy, so a key the phone never writes (the item breakdown inside an
     * expense, anything added later) survives the push instead of being erased by it.
     */
    fun snapshot(c: Context, base: JSONObject? = null): JSONObject {
        val items = JSONArray()
        for (i in Store.items(c)) {
            val o = JSONObject(baseRow(base, "items", i.id)?.toString() ?: "{}").put("id", i.id).put("title", i.title)
                .put("price", if (i.needsPrice && i.price <= 0L) JSONObject.NULL else i.price)
                .put("needs_price", i.needsPrice && i.price <= 0L)
                .put("price_source", i.source).put("price_by", i.priceBy).put("price_updated_at", i.priceAt).put("done", i.done)
                .put("prev_price", i.prevPrice).put("prev_price_at", i.prevAt)
            items.put(o)
        }
        val ex = JSONArray()
        for (e in Store.expenses(c)) {
            val held = baseRow(base, "expenses", e.id)
            val eo = JSONObject(held?.toString() ?: "{}").put("id", e.id).put("title", e.title).put("amount", e.amount).put("at", e.at)
                .put("category", e.category).put("subcategory", e.sub)
                .put("category_at", Store.catAt(c, e.id))
            // the item breakdown belongs to the file: keep the row's own copy unless the phone has one
            if (e.lines.isNotEmpty()) eo.put("lines", Store.linesJson(e.lines))
            ex.put(eo)
        }
        val inc = JSONArray()
        for (e in Store.incomes(c)) inc.put(JSONObject().put("id", e.id).put("title", e.title).put("amount", e.amount).put("at", e.at).put("period", e.period))
        val del = JSONArray()
        for (d in Store.tombstones(c)) del.put(d)
        val sl = JSONArray()
        for (e in Store.savingsLog(c)) sl.put(JSONObject().put("id", e.id).put("at", e.at).put("amount", e.amount).put("kind", e.kind).put("note", e.note).put("week_start", e.weekStart))
        val st = JSONObject().put("reminder_minutes", Store.reminderMinutes(c))
            .put("reminder_random", Store.reminderRandom(c))
            .put("reminder_from", Store.reminderFrom(c))
            .put("reminder_to", Store.reminderTo(c))
        val bud = JSONArray()
        for (b in Store.budgets(c)) bud.put(JSONObject().put("category", b.category).put("limit", b.limit).put("month", b.month).put("set_at", b.setAt))
        return JSONObject().put("version", 2).put("updated_at", iso()).put("budgets", bud)
            .put("budget", Store.budget(c))
            // never upload an allowance that has no source: no timestamp means there is no allowance
            .put("weekly_budget", if (Store.allowanceAt(c) > 0L) Store.weeklyBudget(c) else 0L)
            .put("allowance_note", if (Store.allowanceAt(c) > 0L) Store.allowanceNote(c) else "")
            .put("allowance_set_at", Store.allowanceAt(c))
            .put("allowance_by", if (Store.allowanceAt(c) > 0L) Store.allowanceBy(c) else "")
            .put("savings", Store.savingsBalance(c)).put("rolled_up_to", Store.rolledUpTo(c))
            .put("expenses", ex).put("incomes", inc)
            .put("items", items).put("savings_log", sl).put("deleted", del).put("settings", st)
    }

    internal fun merge(c: Context, r: JSONObject) {
        val tomb = Store.tombstones(c).toMutableSet()
        val rd = r.optJSONArray("deleted")
        if (rd != null) for (i in 0 until rd.length()) tomb.add(rd.optLong(i))
        Store.saveTombstones(c, tomb)

        // items
        val items = Store.items(c)
        val ri = r.optJSONArray("items")
        if (ri != null) {
            for (k in 0 until ri.length()) {
                val o = ri.getJSONObject(k)
                val id = o.optLong("id")
                if (id in tomb) continue
                val price = if (o.isNull("price")) 0L else o.optLong("price")
                val needs = o.optBoolean("needs_price", false) && price <= 0L
                val idx = items.indexOfFirst { it.id == id }
                val rBy = o.optString("price_by", "")
                val rAt = o.optLong("price_updated_at", 0L)
                val rSrc = o.optString("price_source", "")
                if (idx >= 0) {
                    val l = items[idx]
                    if (price > 0L) {
                        val take = when {
                            l.price <= 0L -> true
                            price == l.price -> false
                            rAt > 0L -> rAt > l.priceAt
                            else -> l.priceBy != "manual"
                        }
                        if (take) {
                            val moved = l.price > 0L && l.price != price
                            items[idx] = l.copy(
                                price = price, needsPrice = false, source = rSrc,
                                priceBy = if (rBy.isNotEmpty()) rBy else "instinct",
                                priceAt = if (rAt > 0L) rAt else System.currentTimeMillis(),
                                prevPrice = if (moved) l.price else l.prevPrice,
                                prevAt = if (moved) (if (l.priceAt > 0L) l.priceAt else System.currentTimeMillis()) else l.prevAt
                            )
                        } else if (price == l.price && l.source.isEmpty() && rSrc.isNotEmpty()) {
                            items[idx] = l.copy(source = rSrc)
                        }
                    }
                } else {
                    items.add(Item(id, o.optString("title"), price, o.optBoolean("done"), needs, rSrc, rBy, rAt, o.optLong("prev_price", 0L), o.optLong("prev_price_at", 0L)))
                }
            }
        }
        Store.saveItemsRaw(c, items.filter { it.id !in tomb })

        val rc = r.optJSONArray("categories")
        if (rc != null && rc.length() > 0) Store.setCategoriesRaw(c, rc.toString())

        val ex = Store.expenses(c)
        val re = r.optJSONArray("expenses")
        val lastSync = Store.lastSyncAt(c)
        if (re != null) for (k in 0 until re.length()) {
            val o = re.getJSONObject(k)
            val id = o.optLong("id")
            if (id in tomb) continue
            val cat = o.optString("category", "")
            val sub = o.optString("subcategory", "")
            val lines = if (o.has("lines")) Store.readLines(o.optJSONArray("lines")) else null
            val ei = ex.indexOfFirst { it.id == id }
            if (ei < 0) {
                ex.add(Expense(id, o.optString("title"), o.optLong("amount"), o.optLong("at", System.currentTimeMillis()), cat, sub, lines ?: emptyList()))
            } else if (lines != null && lines != ex[ei].lines) {
                // the item breakdown is written on the other side; the phone only ever reads it
                ex[ei] = ex[ei].copy(lines = lines, category = cat, sub = sub)
            } else if (ex[ei].category != cat || ex[ei].sub != sub) {
                // The file owns the tag unless this phone set it after the last sync. A phone that
                // only remembers an older value never writes it back over a newer one.
                if (Store.catAt(c, id) <= lastSync) {
                    ex[ei] = ex[ei].copy(category = cat, sub = sub)
                    Store.markCatAt(c, id, 0L)
                }
            }
        }
        Store.saveExpensesRaw(c, ex.filter { it.id !in tomb })
        Store.setLastSyncAt(c, System.currentTimeMillis())

        val inc = Store.incomes(c)
        val rn = r.optJSONArray("incomes")
        if (rn != null) for (k in 0 until rn.length()) {
            val o = rn.getJSONObject(k)
            val id = o.optLong("id")
            if (id !in tomb && inc.none { it.id == id }) inc.add(Income(id, o.optString("title"), o.optLong("amount"), o.optLong("at", System.currentTimeMillis()), o.optString("period", "month")))
        }
        Store.saveIncomesRaw(c, inc.filter { it.id !in tomb })

        val rs = r.optJSONArray("savings_log")
        if (rs != null) {
            val log = Store.savingsLog(c)
            var ch = false
            for (k in 0 until rs.length()) {
                val o = rs.getJSONObject(k)
                val id = o.optLong("id")
                if (log.none { it.id == id }) {
                    log.add(Saving(id, o.optLong("at", System.currentTimeMillis()), o.optLong("amount"), o.optString("kind", "manual"), o.optString("note"), o.optLong("week_start")))
                    ch = true
                }
            }
            if (ch) Store.saveSavingsLog(c, log)
        }
        val rr = r.optLong("rolled_up_to", 0L)
        if (rr > Store.rolledUpTo(c)) Store.setRolledUpTo(c, rr)
        // An allowance only counts when it says who set it and when. A number with no source is
        // kept so a sync never wipes it, but it is never labelled as mine.
        val rAt = r.optLong("allowance_set_at", 0L)
        val rW = r.optLong("weekly_budget", 0L)
        val rBy = r.optString("allowance_by", "")
        val localAt = Store.allowanceAt(c)
        val localW = Store.weeklyBudget(c)
        // A number only counts when it says when it was set. A newer timestamp wins even when it
        // clears the allowance (0), so a deliberate clear is never undone by an older phone value.
        if (rAt > localAt) {
            Store.setAllowanceRaw(c, rW, rBy, rAt, r.optString("allowance_note", ""))
        } else if (rW == 0L && localAt == 0L && localW > 0L) {
            // the other side says there is no allowance and our number has no source: drop it
            Store.setAllowanceRaw(c, 0L, "", 0L, "")
        } else if (rW > 0L && localAt == 0L && localW == 0L && rAt == 0L) {
            // unsourced legacy number: keep it so a sync never wipes it, but it stays invisible
            Store.setAllowanceRaw(c, rW, rBy, 0L, "")
        }

        val rb = r.optJSONArray("budgets")
        if (rb != null) {
            val local = Store.budgets(c)
            var changed = false
            for (k in 0 until rb.length()) {
                val o = rb.getJSONObject(k)
                val cat = o.optString("category", "")
                val m = o.optString("month", "")
                if (m.isEmpty()) continue
                val lim = o.optLong("limit", 0L)
                val at = o.optLong("set_at", 0L)
                val i = local.indexOfFirst { it.category == cat && it.month == m }
                if (i < 0) { local.add(BudgetRow(cat, lim, m, at)); changed = true }
                else if (at > local[i].setAt) { local[i] = BudgetRow(cat, lim, m, at); changed = true }
            }
            if (changed) Store.saveBudgets(c, local)
        }

        if (!Store.isDirty(c)) {
            Store.setBudgetRaw(c, r.optLong("budget", Store.budget(c)))
            val s = r.optJSONObject("settings")
            if (s != null) Store.setSettingsRaw(
                c, s.optInt("reminder_minutes", Store.reminderMinutes(c)), s.optBoolean("reminder_random", Store.reminderRandom(c)),
                s.optString("reminder_from", Store.reminderFrom(c)), s.optString("reminder_to", Store.reminderTo(c))
            )
        }
    }
}

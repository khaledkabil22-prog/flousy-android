package com.flousy.app

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var content: LinearLayout
    private lateinit var tabBar: LinearLayout
    private var tab = 0

    private val tabLabels = listOf("النهاردة", "الشهر", "طلبات البيت", "الدخل", "الإعدادات")

    private var bg = 0xFFF2F4F7.toInt()
    private var cardColor = 0xFFFFFFFF.toInt()
    private var accent = 0xFF1F9D63.toInt()
    private var accentSoft = 0xFFE6F4EC.toInt()
    private var textMain = 0xFF14181F.toInt()
    private var textMut = 0xFF6B7280.toInt()
    private var line = 0xFFE5E8ED.toInt()
    private var field = 0xFFF4F6F8.toInt()
    private var danger = 0xFFC0392B.toInt()
    private var expandedCat: String? = null
    private var openDay: Long? = null
    private var openExpense: Long? = null
    private var draftCat: String = ""
    private var draftSub: String = ""
    private var draftPicked: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySkin()
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.textDirection = View.TEXT_DIRECTION_RTL
        root.setBackgroundColor(bg)

        root.addView(header())

        tabBar = LinearLayout(this)
        tabBar.orientation = LinearLayout.HORIZONTAL
        tabBar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        tabBar.setBackgroundColor(cardColor)
        tabBar.setPadding(dp(4), dp(4), dp(4), dp(4))
        root.addView(tabBar)
        val divider = View(this)
        divider.setBackgroundColor(line)
        root.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)))


        content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.layoutDirection = View.LAYOUT_DIRECTION_RTL
        content.setPadding(dp(14), dp(6), dp(14), dp(24))

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))


        rootView = root
        setContentView(root)
        // the channel has to exist before the screen decides whether a banner is needed
        Reminders.ensureChannel(this)
        renderTabs()
        render()
        Reminders.schedule(this)
        Reminders.scheduleSync(this)
    }

    private var askedNotif = false
    private var quickName: EditText? = null
    private var wantAdd = false
    private lateinit var rootView: View

    private fun applyFont(v: View) {
        if (v is TextView) {
            val bold = v.typeface?.isBold == true
            v.typeface = Fonts.get(this, bold)
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) applyFont(v.getChildAt(i))
    }

    /** Takes the palette from Skin so every screen, dialog and bar follows the same choice. */
    private fun applySkin() {
        val pal = Skin.palette(this)
        bg = pal.bg
        cardColor = pal.card
        accent = pal.accent
        accentSoft = pal.accentSoft
        textMain = pal.text
        textMut = pal.textMut
        line = pal.line
        field = pal.field
        danger = pal.danger
        window.statusBarColor = pal.card
        window.navigationBarColor = pal.bg
        val v = window.decorView
        var flags = v.systemUiVisibility
        flags = if (pal.dark) flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        else flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        v.systemUiVisibility = flags
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOpenAdd()
        handleOpenTab()
    }

    /** The widget opens straight on the requests page, not wherever the app was left. */
    private fun handleOpenTab() {
        val wanted = intent?.getIntExtra(EXTRA_TAB, -1) ?: -1
        if (wanted in tabLabels.indices) {
            intent.removeExtra(EXTRA_TAB)
            tab = wanted
            renderTabs()
            render()
        }
    }

    companion object { const val EXTRA_TAB = "tab" }

    private fun handleOpenAdd() {
        if (intent?.getBooleanExtra("open_add", false) == true) {
            intent.removeExtra("open_add")
            tab = 0
            renderTabs()
            render()
            quickName?.let { f ->
                f.requestFocus()
                f.postDelayed({
                    (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(f, 0)
                }, 250)
            }
        }
    }
    private var downX = 0f
    private var downY = 0f

    // Swipe between tabs. Tabs are laid out right to left, so dragging left-to-right goes to the next tab.
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y }
            android.view.MotionEvent.ACTION_UP -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (Math.abs(dx) > dp(90) && Math.abs(dx) > Math.abs(dy) * 2) {
                    val next = if (dx > 0) tab + 1 else tab - 1
                    if (next in tabLabels.indices) {
                        tab = next
                        renderTabs()
                        render()
                    }
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        handleOpenAdd()
        handleOpenTab()
        if (android.os.Build.VERSION.SDK_INT >= 33 && !askedNotif &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askedNotif = true
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 5)
        }
        Sync.syncAsync(this) { runOnUiThread { render() } }
    }

    // ---------- chrome ----------
    private fun header(): View {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.HORIZONTAL
        wrap.layoutDirection = View.LAYOUT_DIRECTION_RTL
        wrap.setBackgroundColor(cardColor)
        wrap.setPadding(dp(16), dp(14), dp(16), dp(12))
        wrap.gravity = Gravity.CENTER_VERTICAL

        val logo = android.widget.ImageView(this)
        logo.setImageResource(R.drawable.logo_mark)
        logo.contentDescription = "فلوسي"
        wrap.addView(logo, LinearLayout.LayoutParams(dp(32), dp(32)))

        val name = TextView(this)
        name.text = "فلوسي"
        name.textSize = 19f
        name.setTextColor(textMain)
        name.setTypeface(null, Typeface.BOLD)
        name.setPadding(dp(8), 0, 0, 0)
        wrap.addView(name)

        val spacer = View(this)
        wrap.addView(spacer, LinearLayout.LayoutParams(0, 1, 1f))

        val month = TextView(this)
        month.text = monthName()
        month.textSize = 11f
        month.setTextColor(textMut)
        month.background = rounded(field, 8)
        month.setPadding(dp(8), dp(4), dp(8), dp(4))
        wrap.addView(month)

        return wrap
    }

    private fun renderTabs() {
        tabBar.removeAllViews()
        tabLabels.forEachIndexed { i, label ->
            val tv = TextView(this)
            tv.text = label
            tv.textSize = 11f
            tv.gravity = Gravity.CENTER
            tv.setPadding(0, dp(9), 0, dp(9))
            tv.maxLines = 1
            tv.setTypeface(null, Typeface.BOLD)
            tv.setTextColor(if (i == tab) accent else textMut)
            tv.background = rounded(if (i == tab) accentSoft else cardColor, 10)
            tv.setOnClickListener {
                tab = i
                renderTabs()
                render()
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(2), 0, dp(2), 0)
            tabBar.addView(tv, lp)
        }
    }

    private fun render() {
        renderInner()
        applyFont(rootView)
    }

    private fun renderInner() {
        content.removeAllViews()
        val oid = openExpense
        if (oid != null) {
            val e = Store.expenses(this).firstOrNull { it.id == oid }
            if (e != null) {
                expenseScreen(e)
                return
            }
            openExpense = null
        }
        val od = openDay
        if (od != null) {
            dayScreen(od)
            return
        }
        when (tab) {
            0 -> todayScreen()
            1 -> monthScreen()
            2 -> houseScreen()
            3 -> incomeScreen()
            else -> settingsScreen()
        }
    }

    // ---------- screens ----------
    private fun todayScreen() {
        val now = System.currentTimeMillis()
        val today = Store.expenses(this).filter { sameDay(it.at, now) }.sortedByDescending { it.at }
        val total = today.sumOf { it.amount }

        val notifProblem = Reminders.problem(this)
        if (notifProblem != null) content.addView(notifBanner(notifProblem))
        if (Store.allowanceShown(this)) content.addView(allowanceCard())
        content.addView(lastThreeCard())

        val adv = Store.advice(this)
        if (adv.isNotEmpty()) {
            val ca = card()
            ca.addView(label("نصيحة اليوم"))
            ca.addView(label(adv, true))
            content.addView(ca)
        }

        val c1 = card()
        c1.addView(label("مصاريف النهاردة"))
        val big = TextView(this)
        big.text = Store.amountSpan(total, 0.5f)
        big.textSize = 30f
        big.setTextColor(textMain)
        big.setTypeface(null, Typeface.BOLD)
        c1.addView(big)
        c1.addView(label(today.size.toString() + " مصاريف · " + dateLabel(now), true))
        c1.addView(label("دوس تشوف مصاريف اليوم بالتفصيل", true))
        c1.setOnClickListener { openDay = dayStart(now); render() }
        content.addView(c1)

        val c2 = card()
        c2.addView(label("سجّل مصروف"))
        val name = edit("")
        val amount = edit("المبلغ", true)
        quickName = name
        draftCat = ""
        draftSub = ""
        draftPicked = false
        val typeLine = TextView(this)
        typeLine.textSize = 12f
        typeLine.setPadding(0, dp(4), 0, dp(4))
        fun showType() {
            val cat = Categories.label(this, draftCat, draftSub)
            if (cat.isNotEmpty()) {
                typeLine.text = "\u200Fالنوع: " + cat + " · غيّره"
                typeLine.setTextColor(accent)
            } else {
                typeLine.text = "\u200Fلسه من غير نوع، دوس تختار"
                typeLine.setTextColor(textMut)
            }
        }
        fun suggest() {
            if (draftPicked) return
            val r = Hints.suggest(this, name.text.toString())
            draftCat = r?.category ?: ""
            draftSub = r?.sub ?: ""
            showType()
        }
        name.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                draftPicked = false
                suggest()
            }
        })
        showType()
        typeLine.setOnClickListener {
            askNewExpenseType { category, sub ->
                draftCat = category
                draftSub = sub
                draftPicked = true
                showType()
            }
        }
        c2.addView(name)
        c2.addView(amount)
        c2.addView(typeLine)
        c2.addView(primary("سجّل") {
            var t = name.text.toString().trim()
            var a = Store.parseNum(amount.text.toString())
            if (a <= 0L) {
                val q = Store.parseQuick(t)
                t = q.first
                a = q.second
            }
            if (t.isEmpty() || a <= 0L) {
                Toast.makeText(this, "اكتب الاسم والمبلغ", Toast.LENGTH_SHORT).show()
            } else {
                Store.addExpense(this, t, a, draftCat, draftSub)
                render()
            }
        })
        content.addView(c2)

        val c3 = card()
        c3.addView(label("الحركة"))
        if (today.isEmpty()) {
            c3.addView(emptyBlock("مفيش مصاريف النهاردة", "سجّل أول مصروف من الفوق"))
        } else {
            today.forEach { c3.addView(expenseRow(it)) }
        }
        content.addView(c3)
    }

    /** Shown on the today screen when a reminder could not be delivered at all. */
    private fun notifBanner(why: String): LinearLayout {
        val c = card()
        c.addView(label("التذكير مش هيوصلك"))
        c.addView(label(why + ". من غير كده التذكير بيتبعت ومبيظهرش.", true))
        c.addView(primary("فعّل الإشعارات") { openNotifSettings() })
        return c
    }

    private fun openNotifSettings() {
        val i = if (Reminders.channelMuted(this) && android.os.Build.VERSION.SDK_INT >= 26) {
            android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, Reminders.CHANNEL)
        } else {
            android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "افتح إعدادات التليفون واختار فلوسي", Toast.LENGTH_LONG).show()
        }
    }

    private fun lastThreeCard(): LinearLayout {
        val c = card()
        c.addView(label("آخر الحركات"))
        data class Tx(val title: String, val amount: Long, val at: Long, val income: Boolean)
        val all = Store.expenses(this).map { Tx(it.title, it.amount, it.at, false) } +
            Store.incomes(this).map { Tx(it.title, it.amount, it.at, true) }
        val last = all.sortedByDescending { it.at }.take(3)
        if (last.isEmpty()) {
            c.addView(label("مفيش حركات لسه", true))
        } else {
            last.forEach { tx ->
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(6), 0, dp(6))
                val t = TextView(this)
                t.text = tx.title
                t.textSize = 13f
                t.setTextColor(textMain)
                row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val v = TextView(this)
                v.text = Store.amountSpan(tx.amount, 0.65f, if (tx.income) "+" else "-")
                v.textSize = 13f
                v.setTextColor(if (tx.income) accent else danger)
                v.setTypeface(null, Typeface.BOLD)
                row.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = dp(12) })
                c.addView(row)
            }
        }
        return c
    }

    private fun allowanceCard(): LinearLayout {
        val c = card()
        val weekly = Store.weeklyBudget(this)
        val spentW = Store.spentThisWeek(this)
        val by = Store.allowanceBy(this)
        c.addView(label("المصروف الأسبوعي"))
        if (!Store.allowanceShown(this)) {
            c.addView(label("لسه متحددش. هحدده بعد ما أشوف مصاريفك.", true))
        } else {
            val over = spentW > weekly
            val big = TextView(this)
            big.text = if (over) android.text.TextUtils.concat("عديت بـ ", Store.amountSpan(spentW - weekly, 0.5f)) else Store.amountSpan(weekly - spentW, 0.5f)
            big.textSize = 28f
            big.setTextColor(if (over) danger else accent)
            big.setTypeface(null, Typeface.BOLD)
            c.addView(big)
            val bar = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
            bar.max = 100
            bar.progress = ((spentW.toDouble() / weekly.toDouble()) * 100).toInt().coerceIn(0, 100)
            c.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8)).also { it.topMargin = dp(6); it.bottomMargin = dp(6) })
            val facts = LinearLayout(this)
            facts.orientation = LinearLayout.HORIZONTAL
            facts.layoutDirection = View.LAYOUT_DIRECTION_RTL
            facts.addView(fact("الحد", Store.money(weekly)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            facts.addView(fact("صرفت", Store.money(spentW)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            facts.addView(fact("متبقي", Store.money((weekly - spentW).coerceAtLeast(0L))), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            c.addView(facts)
            val note = Store.allowanceNote(this)
            if (by == "user") c.addView(label("الرقم ده عدلته إنت بإيدك", true))
            else if (note.isNotEmpty()) c.addView(label(note, true))
        }
        val edit = label("تعديل يدوي", true)
        edit.setTextColor(accent)
        edit.setOnClickListener { askWeekly() }
        c.addView(edit)
        val budget = Store.budget(this)
        val line = View(this)
        line.setBackgroundColor(this.line)
        c.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).also { it.topMargin = dp(10); it.bottomMargin = dp(8) })
        if (budget > 0L) {
            val spentM = Store.spentThisMonth(this)
            c.addView(label("ميزانية الشهر: متبقي " + Store.money((budget - spentM).coerceAtLeast(0L)) + " من " + Store.money(budget) + Store.CUR, true))
        } else {
            c.addView(label("ميزانية الشهر: لسه متحددتش (من الإعدادات)", true))
        }
        return c
    }

    private fun askWeekly() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.hint = "مثلا 800"
        if (Store.weeklyBudget(this) > 0L) input.setText(Store.weeklyBudget(this).toString())
        android.app.AlertDialog.Builder(this)
            .setTitle("تعديل يدوي للمصروف الأسبوعي (هيتسجل إنه منك)")
            .setView(input)
            .setPositiveButton("احفظ") { _, _ ->
                Store.setWeeklyBudget(this, Store.parseNum(input.text.toString()))
                render()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun askPrice(item: Item) {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.hint = "السعر بالجنيه"
        android.app.AlertDialog.Builder(this)
            .setTitle(item.title)
            .setView(input)
            .setPositiveButton("احفظ") { _, _ ->
                Store.setItemPrice(this, item.id, Store.parseNum(input.text.toString()))
                render()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun monthScreen() {
        val expenses = Store.expenses(this)
        val spent = Store.spentThisMonth(this)
        val budget = Store.budget(this)

        val c1 = card()
        c1.addView(label(monthName()))
        if (budget <= 0L) {
            c1.addView(label("مفيش ميزانية للشهر لسه", true))
            c1.addView(label("حدد ميزانية الشهر وأنا أحسبلك الباقي أول بأول", true))
        } else {
            val left = (budget - spent).coerceAtLeast(0L)
            val big = TextView(this)
            big.text = Store.amountSpan(left, 0.5f)
            big.textSize = 28f
            big.setTextColor(accent)
            big.setTypeface(null, Typeface.BOLD)
            c1.addView(big)
            val facts = LinearLayout(this)
            facts.orientation = LinearLayout.HORIZONTAL
            facts.layoutDirection = View.LAYOUT_DIRECTION_RTL
            facts.addView(fact("الميزانية", Store.money(budget)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            facts.addView(fact("صرفت", Store.money(spent)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            facts.addView(fact("متبقي", Store.money(left)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            c1.addView(facts)
        }
        content.addView(c1)

        val cc = card()
        cc.addView(label("فلوسك رايحة فين"))
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val from = cal.timeInMillis
        val catRows = Store.spendByParent(this, from, System.currentTimeMillis())
        if (catRows.isEmpty()) {
            cc.addView(label("لسه مفيش مصاريف الشهر ده", true))
        } else {
            val catTotal = catRows.sumOf { it.second }
            cc.addView(label("إجمالي " + Store.money(catTotal) + Store.CUR, true))
            for ((cid, camount) in catRows) {
                val line = LinearLayout(this)
                line.orientation = LinearLayout.HORIZONTAL
                line.layoutDirection = View.LAYOUT_DIRECTION_RTL
                line.gravity = Gravity.CENTER_VERTICAL
                line.setPadding(0, dp(7), 0, dp(4))
                val lim = Store.limitOrNull(this, cid, Store.monthKeyOf(System.currentTimeMillis()))
                line.addView(label(Categories.nameOf(this, cid)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val amt = TextView(this)
                amt.text = if (lim != null && lim > 0L) "\u200F" + Store.money(camount) + " من " + Store.money(lim) + Store.CUR
                            else Store.money(camount) + Store.CUR
                amt.textSize = 12f
                amt.setTextColor(if (lim != null && lim > 0L && camount > lim) danger else textMut)
                line.addView(amt)
                line.setOnClickListener {
                    expandedCat = if (expandedCat == cid) null else cid
                    render()
                }
                cc.addView(line)
                if (lim != null && lim > 0L) {
                    cc.addView(shareBar(camount.toFloat() / lim.toFloat(), if (camount > lim) danger else 0))
                } else {
                    cc.addView(shareBar(if (catTotal > 0L) camount.toFloat() / catTotal.toFloat() else 0f))
                }
                if (expandedCat == cid) {
                    for ((subId, subAmount) in Store.spendBySub(this, cid, from, System.currentTimeMillis())) {
                        val subName = if (subId.isEmpty()) "من غير نوع فرعي" else Categories.subNameOf(this, subId).ifEmpty { subId }
                        val srow = LinearLayout(this)
                        srow.orientation = LinearLayout.HORIZONTAL
                        srow.layoutDirection = View.LAYOUT_DIRECTION_RTL
                        srow.setPadding(dp(12), dp(5), 0, dp(5))
                        val st = TextView(this)
                        st.text = subName
                        st.textSize = 12f
                        st.setTextColor(textMut)
                        srow.addView(st, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        val sa = TextView(this)
                        sa.text = Store.money(subAmount) + Store.CUR
                        sa.textSize = 12f
                        sa.setTextColor(textMut)
                        srow.addView(sa)
                        cc.addView(srow)
                    }
                    val setLim = TextView(this)
                    setLim.text = if (lim != null && lim > 0L) "\u200Fالحد " + Store.money(lim) + Store.CUR + " · غيّره" else "حدد حد للنوع ده"
                    setLim.textSize = 12f
                    setLim.setTextColor(accent)
                    setLim.setTypeface(null, Typeface.BOLD)
                    setLim.setPadding(dp(12), dp(6), 0, dp(6))
                    setLim.setOnClickListener { askCatLimit(cid) }
                    cc.addView(setLim)
                }
            }
            cc.addView(label("دوس على النوع تشوف تفاصيله", true))
        }
        content.addView(cc)

        val cmp = card()
        cmp.addView(label("الشهر ده مقابل اللي فات"))
        val (lFrom, lTo) = Store.lastMonthSameSpan(System.currentTimeMillis())
        val thisSpent = Store.spentBetween(this, from, System.currentTimeMillis())
        val lastSpent = Store.spentBetween(this, lFrom, lTo)
        val cmpRow = LinearLayout(this)
        cmpRow.orientation = LinearLayout.HORIZONTAL
        cmpRow.layoutDirection = View.LAYOUT_DIRECTION_RTL
        cmpRow.addView(fact("الشهر ده", Store.money(thisSpent)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cmpRow.addView(fact("نفس اليوم من اللي فات", Store.money(lastSpent)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        cmp.addView(cmpRow)
        val diff = thisSpent - lastSpent
        val verdict = TextView(this)
        verdict.text = when {
            lastSpent == 0L && thisSpent == 0L -> "مفيش مصاريف في الشهرين"
            lastSpent == 0L -> "\u200Fمفيش مصاريف الشهر اللي فات لنفس اليوم"
            diff > 0L -> "\u200Fأكتر بـ " + Store.money(diff) + Store.CUR
            diff < 0L -> "\u200Fأقل بـ " + Store.money(-diff) + Store.CUR
            else -> "زي الشهر اللي فات"
        }
        verdict.textSize = 13f
        verdict.setTypeface(null, Typeface.BOLD)
        verdict.setTextColor(if (diff > 0L && lastSpent > 0L) danger else accent)
        verdict.setPadding(0, dp(6), 0, 0)
        cmp.addView(verdict)
        cmp.addView(label("المقارنة لحد نفس اليوم من الشهر، مش الشهر كامل", true))
        content.addView(cmp)

        val daysCard = card()
        daysCard.addView(label("أيام الشهر"))
        val byDay = expenses.filter { sameMonth(it.at, System.currentTimeMillis()) }
            .groupBy { dayStart(it.at) }
            .map { it.key to it.value.sumOf { e -> e.amount } }
            .sortedByDescending { it.first }
        if (byDay.isEmpty()) {
            daysCard.addView(label("لسه مفيش أيام فيها مصاريف", true))
        } else {
            for ((day, dayTotal) in byDay) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(9), 0, dp(9))
                val nm = TextView(this)
                nm.text = if (sameDay(day, System.currentTimeMillis())) "النهاردة" else dateLabel(day)
                nm.textSize = 13f
                nm.setTextColor(textMain)
                row.addView(nm, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val tot = TextView(this)
                tot.text = Store.money(dayTotal) + Store.CUR
                tot.textSize = 13f
                tot.setTextColor(accent)
                tot.setTypeface(null, Typeface.BOLD)
                row.addView(tot)
                row.setOnClickListener { openDay = day; render() }
                daysCard.addView(row)
            }
            daysCard.addView(label("دوس على أي يوم تشوف مصاريفه", true))
        }
        content.addView(daysCard)

        val c2 = card()
        c2.addView(label("مصاريف الشهر"))
        val monthList = expenses.filter { sameMonth(it.at, System.currentTimeMillis()) }.sortedByDescending { it.at }
        if (monthList.isEmpty()) {
            c2.addView(emptyBlock("مفيش مصاريف الشهر ده", "أي مصروف بتسجله بيظهر هنا"))
        } else {
            monthList.forEach { c2.addView(expenseRow(it)) }
        }
        content.addView(c2)
    }

    private fun houseScreen() {
        val items = Store.items(this)

        val c1 = card()
        c1.addView(label("ضيف حاجة للبيت"))
        val name = edit("")
        c1.addView(name)
        c1.addView(label("اكتب الاسم بس، والسعر بيتحط لوحده.", true))
        c1.addView(primary("ضيف") {
            val t = name.text.toString().trim()
            if (t.isEmpty()) {
                Toast.makeText(this, "اكتب اسم الحاجة", Toast.LENGTH_SHORT).show()
            } else {
                val q = Store.parseQuick(t)
                if (q.first.isEmpty()) {
                    Toast.makeText(this, "اكتب اسم الحاجة", Toast.LENGTH_SHORT).show()
                } else {
                    Store.addItem(this, q.first, q.second)
                    render()
                }
            }
        })
        content.addView(c1)

        val c2 = card()
        val total = items.sumOf { it.price }
        c2.addView(label("طلبات البيت"))
        if (items.isEmpty()) {
            c2.addView(emptyBlock("مفيش طلبات لسه", "ضيف أول حاجة، أو من الودجت على الشاشة الرئيسية"))
        } else {
            items.forEach { item ->
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(8), 0, dp(8))

                val cb = CheckBox(this)
                cb.isChecked = item.done
                cb.buttonTintList = android.content.res.ColorStateList.valueOf(accent)
                cb.text = item.title + if (item.price > 0) " · " + Store.money(item.price) + Store.CUR else if (Store.pricing(item)) " · بيتسعّر..." else ""
                cb.textSize = 13f
                cb.setTextColor(if (item.done) textMut else textMain)
                if (item.done) cb.paintFlags = cb.paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                cb.setOnCheckedChangeListener { _, _ -> Store.toggleItem(this, item.id); render() }
                row.addView(cb, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                val edit = TextView(this)
                edit.text = "سعر"
                edit.textSize = 12f
                edit.setTextColor(accent)
                edit.setPadding(dp(10), dp(2), dp(10), dp(2))
                edit.setOnClickListener { askPrice(item) }
                row.addView(edit)

                val del = TextView(this)
                del.text = "×"
                del.textSize = 18f
                del.setTextColor(danger)
                del.setPadding(dp(10), dp(2), dp(10), dp(2))
                del.setOnClickListener { Store.deleteItem(this, item.id); render() }
                row.addView(del)

                c2.addView(row)
                if (item.price > 0L && item.prevPrice > 0L && item.prevPrice != item.price) {
                    val moved = TextView(this)
                    moved.text = "بقى " + Store.money(item.price) + Store.CUR + " بعد ما كان " + Store.money(item.prevPrice) + Store.CUR
                    moved.textSize = 12f
                    moved.setTextColor(accent)
                    moved.setPadding(0, 0, dp(6), dp(6))
                    c2.addView(moved)
                }
                if (item.source.isNotEmpty() && item.source != "manual" && item.price > 0) {
                    c2.addView(label(item.source, true))
                }
            }
            c2.addView(label("إجمالي " + Store.money(total) + Store.CUR, true))
        }
        content.addView(c2)
    }

    private fun incomeScreen() {
        val incomes = Store.incomes(this)
        val c1 = card()
        c1.addView(label("سجّل دخل"))
        val name = edit("مصدر الدخل")
        val amount = edit("المبلغ", true)
        c1.addView(name)
        c1.addView(amount)

        val spinner = Spinner(this)
        val periods = listOf("يوم", "أسبوع", "شهر")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, periods)
        spinner.adapter = adapter
        spinner.layoutDirection = View.LAYOUT_DIRECTION_RTL
        c1.addView(spinner)

        c1.addView(primary("سجّل الدخل") {
            val t = name.text.toString().trim()
            val a = Store.parseNum(amount.text.toString())
            if (t.isEmpty() || a <= 0L) {
                Toast.makeText(this, "اكتب المصدر والمبلغ", Toast.LENGTH_SHORT).show()
            } else {
                val key = listOf("day", "week", "month")[spinner.selectedItemPosition]
                Store.addIncome(this, t, a, key)
                render()
            }
        })
        content.addView(c1)

        val now = System.currentTimeMillis()
        val c2 = card()
        c2.addView(label("إجمالي الدخل"))
        val facts = LinearLayout(this)
        facts.orientation = LinearLayout.HORIZONTAL
        facts.layoutDirection = View.LAYOUT_DIRECTION_RTL
        facts.addView(fact("النهاردة", Store.money(incomes.filter { sameDay(it.at, now) }.sumOf { it.amount })), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        facts.addView(fact("الأسبوع", Store.money(incomes.filter { sameWeek(it.at, now) }.sumOf { it.amount })), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        facts.addView(fact("الشهر", Store.money(incomes.filter { sameMonth(it.at, now) }.sumOf { it.amount })), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c2.addView(facts)
        content.addView(c2)

        val c3 = card()
        c3.addView(label("الدخل المسجل"))
        if (incomes.isEmpty()) {
            c3.addView(emptyBlock("مفيش دخل مسجل", "سجّل أول دخل من الفوق"))
        } else {
            incomes.sortedByDescending { it.at }.forEach { inc ->
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                row.setPadding(0, dp(8), 0, dp(8))
                val t = TextView(this)
                t.text = inc.title
                t.textSize = 13f
                t.setTextColor(textMain)
                row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val v = TextView(this)
                v.text = Store.amountSpan(inc.amount, 0.65f)
                v.textSize = 13f
                v.setTextColor(accent)
                v.setTypeface(null, Typeface.BOLD)
                row.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = dp(12) })
                val del = TextView(this)
                del.text = "×"
                del.textSize = 18f
                del.setTextColor(danger)
                del.setPadding(dp(10), dp(2), dp(10), dp(2))
                del.setOnClickListener { Store.deleteIncome(this, inc.id); render() }
                row.addView(del)
                c3.addView(row)
            }
        }
        content.addView(c3)
    }

    private fun settingsScreen() {
        val ct = card()
        ct.addView(label("الشكل"))
        val rowT = LinearLayout(this)
        rowT.orientation = LinearLayout.HORIZONTAL
        rowT.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val currentMode = Skin.mode(this)
        for (pair in listOf("تلقائي" to Skin.SYSTEM, "فاتح" to Skin.LIGHT, "غامق" to Skin.DARK)) {
            val b = TextView(this)
            b.text = pair.first
            b.textSize = 12f
            b.gravity = Gravity.CENTER
            b.setTypeface(null, Typeface.BOLD)
            val on = currentMode == pair.second
            b.setTextColor(if (on) accent else textMut)
            b.background = rounded(if (on) accentSoft else field, 10)
            b.setPadding(0, dp(9), 0, dp(9))
            b.setOnClickListener {
                Skin.setMode(this, pair.second)
                recreate()
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(3), dp(2), dp(3), dp(2))
            rowT.addView(b, lp)
        }
        ct.addView(rowT)
        ct.addView(label("تلقائي معناها إنه يمشي ورا إعداد الموبايل.", true))
        content.addView(ct)

        val c1 = card()
        c1.addView(label("ميزانية الشهر"))
        val current = Store.budget(this)
        val field = edit("اكتب المبلغ", true)
        if (current > 0L) field.setText(current.toString())
        c1.addView(field)
        c1.addView(primary("احفظ الميزانية") {
            val v = Store.parseNum(field.text.toString())
            Store.setBudget(this, v)
            Toast.makeText(this, if (v > 0L) "اتحفظت" else "الميزانية اتشالت", Toast.LENGTH_SHORT).show()
            render()
        })
        content.addView(c1)

        val cw = card()
        cw.addView(label("المصروف الأسبوعي"))
        cw.addView(label(
            if (Store.allowanceShown(this)) "الحد الحالي " + Store.money(Store.weeklyBudget(this)) + Store.CUR + (if (Store.allowanceBy(this) == "user") " (منك)" else "")
            else "لسه متحددش، ومفيش حد بيحسبه لك. تقدر تحدده بنفسك من هنا.", true))
        cw.addView(primary("حدد بنفسك") { askWeekly() })
        content.addView(cw)

        val cr = card()
        cr.addView(label("التذكير"))
        val hrs = edit("كل كام ساعة (مثلا 3)", true)
        hrs.setText(((Store.reminderMinutes(this) + 30) / 60).coerceAtLeast(1).toString())
        val from = edit("من الساعة (مثلا 10)", true)
        from.setText((Store.reminderFrom(this).substringBefore(":").toIntOrNull() ?: 10).toString())
        val to = edit("لحد الساعة (0 = نص الليل)", true)
        to.setText((Store.reminderTo(this).substringBefore(":").toIntOrNull() ?: 0).toString())
        val rnd = CheckBox(this)
        rnd.text = "مواعيد عشوائية شوية"
        rnd.isChecked = Store.reminderRandom(this)
        cr.addView(hrs); cr.addView(from); cr.addView(to); cr.addView(rnd)
        cr.addView(primary("احفظ التذكير") {
            val h = Store.parseNum(hrs.text.toString()).coerceIn(1L, 24L).toInt()
            val f = Store.parseNum(from.text.toString()).coerceIn(0L, 23L).toInt()
            val t = Store.parseNum(to.text.toString()).coerceIn(0L, 23L).toInt()
            Store.setSettings(this, h * 60, rnd.isChecked, "%02d:00".format(f), "%02d:00".format(t))
            Reminders.schedule(this)
            Toast.makeText(this, "اتحفظ", Toast.LENGTH_SHORT).show()
        })
        val notifIssue = Reminders.problem(this)
        cr.addView(label(if (notifIssue == null) "الإشعارات: شغالة" else "الإشعارات: " + notifIssue, true))
        cr.addView(primary("فعّل الإشعارات") { openNotifSettings() })
        cr.addView(primary("جرّب إشعار دلوقتي") {
            val why = Reminders.notifyNow(this)
            Toast.makeText(
                this,
                if (why == null) "الإشعار طلع، شوفه في شريط الإشعارات" else "مش قادر أبعت إشعار: " + why,
                Toast.LENGTH_LONG
            ).show()
        })
        cr.addView(primary("إعدادات البطارية (خليها بدون قيود)") {
            try {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (e: Exception) {
            }
        })
        content.addView(cr)

        val c2 = card()
        c2.addView(label("الودجت"))
        c2.addView(label("طلبات البيت وميزانية الشهر ليهم ودجت على الشاشة الرئيسية. ضغط مطول على الشاشة، اختار ودجت، وبعدين فلوسي.", true))
        content.addView(c2)

        val cs = card()
        cs.addView(label("المزامنة"))
        val hasTok = Store.syncToken(this).isNotBlank()
        val st = Store.syncStatus(this)
        val checked = Store.syncChecked(this)
        val when_ = if (checked > 0L) " · آخر محاولة " + dateLabel(checked) else ""
        if (!hasTok) {
            cs.addView(label("مفيش توكن جوه التطبيق خالص، وكل حاجة بتتسجل على تليفونك. لو عايز مزامنة مع ملفك، اعمل توكن GitHub للريبو بتاعك والصقه هنا مرة واحدة، وهيفضل متشفر على الجهاز.", true))
            val f = edit("الصق التوكن هنا")
            f.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            cs.addView(f)
            cs.addView(primary("احفظ وشغّل المزامنة") {
                val v = f.text.toString().trim()
                if (v.isEmpty()) {
                    Toast.makeText(this, "الصق التوكن الأول", Toast.LENGTH_SHORT).show()
                } else {
                    Store.setSyncToken(this, v)
                    f.setText("")
                    val app = applicationContext
                    Thread {
                        val ok = Sync.check(app)
                        runOnUiThread {
                            render()
                            Toast.makeText(this, if (ok) "المزامنة شغالة" else "التوكن مش شغال، اتأكد من صلاحياته", Toast.LENGTH_LONG).show()
                        }
                    }.start()
                }
            })
        } else {
            cs.addView(label(
                if (st == "ok") "متزامن، والملف متوصل" + when_
                else "المزامنة واقفة، آخر محاولة فشلت" + when_, true))
            cs.addView(primary("جرّب تاني") {
                val app = applicationContext
                Thread {
                    val ok = Sync.check(app)
                    runOnUiThread {
                        render()
                        Toast.makeText(this, if (ok) "المزامنة شغالة" else "لسه مش شغالة", Toast.LENGTH_SHORT).show()
                    }
                }.start()
            })
            cs.addView(primary("امسح التوكن") {
                Store.setSyncToken(this, "")
                render()
                Toast.makeText(this, "التوكن اتشال", Toast.LENGTH_SHORT).show()
            })
        }
        content.addView(cs)

        val ch = card()
        ch.addView(label("اقتراح النوع"))
        ch.addView(label("لما تكتب اسم مصروف، التطبيق بيقترح نوعه من الكلمة نفسها قبل ما تحفظ، وتقدر تغيّره. الجدول كله على التليفون، مفيش نت ولا حاجة بتفكر بدالك. فيه " + Hints.count(this) + " كلمة.", true))
        val addKw = edit("كلمة جديدة")
        ch.addView(addKw)
        ch.addView(primary("ضيف كلمة") {
            val k = addKw.text.toString().trim()
            if (k.isEmpty()) {
                Toast.makeText(this, "اكتب الكلمة", Toast.LENGTH_SHORT).show()
            } else {
                askNewExpenseType { category, sub ->
                    if (category.isEmpty()) {
                        Toast.makeText(this, "اختار النوع", Toast.LENGTH_SHORT).show()
                    } else {
                        Hints.add(this, k, category, sub)
                        Toast.makeText(this, "اتضافت", Toast.LENGTH_SHORT).show()
                        render()
                    }
                }
            }
        })
        val mine = Store.hintsAdded(this)
        if (mine.isNotEmpty()) {
            ch.addView(label("كلماتك", true))
            for (r in mine) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                val t = TextView(this)
                t.text = r.kw + " ← " + Categories.label(this, r.category, r.sub)
                t.textSize = 12f
                t.setTextColor(textMain)
                row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val x = TextView(this)
                x.text = "×"
                x.textSize = 18f
                x.setTextColor(danger)
                x.setPadding(dp(10), dp(2), dp(10), dp(2))
                x.setOnClickListener { Hints.remove(this, r.kw); render() }
                row.addView(x)
                ch.addView(row)
            }
        }
        val gone = Store.hintsRemoved(this)
        if (gone.isNotEmpty()) {
            ch.addView(label("كلمات شلتها", true))
            for (k in gone) {
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.gravity = Gravity.CENTER_VERTICAL
                val t = TextView(this)
                t.text = k
                t.textSize = 12f
                t.setTextColor(textMut)
                row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val back = TextView(this)
                back.text = "رجّع"
                back.textSize = 12f
                back.setTextColor(accent)
                back.setTypeface(null, Typeface.BOLD)
                back.setPadding(dp(10), dp(2), dp(10), dp(2))
                back.setOnClickListener { Store.setHintsRemoved(this, Store.hintsRemoved(this).filter { it != k }); render() }
                row.addView(back)
                ch.addView(row)
            }
        }
        content.addView(ch)

        val c3 = card()
        c3.addView(label("عن التطبيق"))
        c3.addView(label("فلوسي · نسخة " + BuildConfig.VERSION_NAME + if (hasTok && st == "ok") " · متزامن" else "", true))
        content.addView(c3)
    }

    // ---------- helpers ----------
    private fun card(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.layoutDirection = View.LAYOUT_DIRECTION_RTL
        c.background = rounded(cardColor, 14)
        c.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(10), 0, 0)
        c.layoutParams = lp
        return c
    }

    private fun label(text: String, muted: Boolean = false): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = if (muted) 11f else 14f
        t.setTextColor(if (muted) textMut else textMain)
        if (!muted) t.setTypeface(null, Typeface.BOLD)
        t.setPadding(0, dp(2), 0, dp(4))
        return t
    }

    private fun emptyBlock(title: String, sub: String): LinearLayout {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setPadding(0, dp(18), 0, dp(18))
        val t = TextView(this)
        t.text = title
        t.textSize = 13f
        t.setTextColor(textMain)
        t.setTypeface(null, Typeface.BOLD)
        box.addView(t)
        val s = TextView(this)
        s.text = sub
        s.textSize = 11f
        s.setTextColor(textMut)
        s.gravity = Gravity.CENTER
        s.setPadding(0, dp(4), 0, 0)
        box.addView(s)
        return box
    }

    private fun fact(title: String, value: String): LinearLayout {
        val v = LinearLayout(this)
        v.orientation = LinearLayout.VERTICAL
        v.gravity = Gravity.CENTER
        val t = TextView(this)
        t.text = title
        t.textSize = 10f
        t.setTextColor(textMut)
        v.addView(t)
        val b = TextView(this)
        b.text = value
        b.textSize = 13f
        b.setTextColor(textMain)
        b.setTypeface(null, Typeface.BOLD)
        v.addView(b)
        return v
    }

    /** Opening a movement is how a wrong type gets fixed; no chip, no extra card. */
    private fun backRow(): TextView {
        val b = TextView(this)
        b.text = "\u200Fرجوع"
        b.textSize = 13f
        b.setTextColor(accent)
        b.setTypeface(null, Typeface.BOLD)
        b.setPadding(0, dp(6), 0, dp(6))
        b.setOnClickListener {
            if (openExpense != null) openExpense = null else openDay = null
            render()
        }
        return b
    }

    /** One movement, opened: what it was, when, its type, and the items inside it. */
    private fun expenseScreen(e: Expense) {
        content.addView(backRow())

        val c1 = card()
        c1.addView(label(e.title))
        val big = TextView(this)
        big.text = Store.amountSpan(e.amount, 0.5f)
        big.textSize = 30f
        big.setTextColor(textMain)
        big.setTypeface(null, Typeface.BOLD)
        c1.addView(big)
        val whenText = SimpleDateFormat("EEEE، d MMMM · h:mm a", Locale("ar", "EG")).format(Date(e.at))
        c1.addView(label(whenText, true))
        val cat = Categories.label(this, e.category, e.sub)
        c1.addView(label(if (cat.isEmpty()) "النوع: حاجات تانية" else "النوع: " + cat, true))
        content.addView(c1)

        if (e.lines.isEmpty()) {
            val c2 = card()
            c2.addView(label("تفاصيل الأصناف"))
            c2.addView(label("المصروف ده متسجلش بأصناف. لو جالك من فاتورة، هتلاقي كل صنف وسعره هنا.", true))
            content.addView(c2)
        } else {
            val c2 = card()
            c2.addView(label("اللي اشتريته"))
            var sum = 0.0
            for (l in e.lines) {
                val lineTotal = l.price * l.qty
                sum += lineTotal
                val row = LinearLayout(this)
                row.orientation = LinearLayout.HORIZONTAL
                row.layoutDirection = View.LAYOUT_DIRECTION_RTL
                row.setPadding(0, dp(7), 0, dp(7))
                val left = LinearLayout(this)
                left.orientation = LinearLayout.VERTICAL
                left.layoutDirection = View.LAYOUT_DIRECTION_RTL
                val nm = TextView(this)
                nm.text = l.name
                nm.textSize = 13f
                nm.setTextColor(textMain)
                left.addView(nm)
                val detail = TextView(this)
                val qtyText = Store.num(l.qty) + (if (l.unit.isEmpty()) "" else " × " + l.unit)
                detail.text = Store.num(l.price) + " ج.م للواحدة · " + qtyText
                detail.textSize = 11f
                detail.setTextColor(textMut)
                left.addView(detail)
                row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val tot = TextView(this)
                tot.text = Store.num(lineTotal) + Store.CUR
                tot.textSize = 13f
                tot.setTextColor(accent)
                tot.setTypeface(null, Typeface.BOLD)
                row.addView(tot)
                c2.addView(row)
            }
            c2.addView(label("مجموع الأصناف " + Store.num(sum) + Store.CUR, true))
            if (Math.abs(sum - e.amount.toDouble()) >= 0.5) {
                c2.addView(label("المسجل في المصروف " + Store.money(e.amount) + Store.CUR + "، والمجموع اللي فوق من الفاتورة", true))
            }
            content.addView(c2)
        }

        val c3 = card()
        c3.addView(primary("غيّر النوع") { askCategory(e) })
        content.addView(c3)
    }

    /** One day: everything spent in it, with each movement's type, and the day's total. */
    private fun dayScreen(day: Long) {
        content.addView(backRow())
        val list = Store.expenses(this).filter { sameDay(it.at, day) }.sortedByDescending { it.at }
        val total = list.sumOf { it.amount }

        val c1 = card()
        c1.addView(label(dateLabel(day)))
        val big = TextView(this)
        big.text = Store.amountSpan(total, 0.5f)
        big.textSize = 30f
        big.setTextColor(textMain)
        big.setTypeface(null, Typeface.BOLD)
        c1.addView(big)
        c1.addView(label(if (list.isEmpty()) "مفيش مصاريف اليوم ده" else list.size.toString() + " مصاريف", true))
        content.addView(c1)

        if (list.isNotEmpty()) {
            val c2 = card()
            c2.addView(label("مصاريف اليوم"))
            list.forEach { c2.addView(expenseRow(it, showType = true)) }
            content.addView(c2)
        }
    }

    /** A limit for one type, for this month. Instinct writes these too, from his messages. */
    private fun askCatLimit(cid: String) {
        val field = edit("اكتب المبلغ", true)
        val current = Store.limitOrNull(this, cid, Store.monthKeyOf(System.currentTimeMillis()))
        if (current != null && current > 0L) field.setText(current.toString())
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(18), dp(6), dp(18), dp(6))
        box.addView(field)
        android.app.AlertDialog.Builder(this)
            .setTitle("حد " + Categories.nameOf(this, cid) + " في الشهر")
            .setView(box)
            .setPositiveButton("احفظ") { _, _ ->
                val v = Store.parseNum(field.text.toString())
                Store.setBudgetRow(this, cid, v, Store.monthKeyOf(System.currentTimeMillis()))
                Toast.makeText(this, if (v > 0L) "اتحفظ" else "الحد اتشال", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    /** The same picker, but it reports the choice back so the entry form can carry it. */
    private fun askNewExpenseType(onPick: (String, String) -> Unit) {
        val cats = Categories.all(this)
        val names = (listOf("من غير نوع") + cats.map { it.name }).toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("نوع المصروف")
            .setItems(names) { _, which ->
                if (which == 0) {
                    onPick("", "")
                    return@setItems
                }
                val parent = cats[which - 1]
                if (parent.subs.isEmpty()) {
                    onPick(parent.id, "")
                } else {
                    val subs = parent.subs
                    val subNames = (listOf("من غير نوع فرعي") + subs.map { it.name }).toTypedArray()
                    android.app.AlertDialog.Builder(this)
                        .setTitle(parent.name)
                        .setItems(subNames) { _, pick ->
                            onPick(parent.id, if (pick == 0) "" else subs[pick - 1].id)
                        }
                        .show()
                }
            }
            .show()
    }

    private fun askCategory(e: Expense) {
        val cats = Categories.all(this)
        val names = cats.map { it.name }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("نوع المصروف")
            .setItems(names) { _, which ->
                val parent = cats[which]
                if (parent.subs.isEmpty()) {
                    Store.setExpenseCategory(this, e.id, parent.id, "")
                    render()
                } else {
                    val subs = parent.subs
                    val subNames = (listOf("من غير نوع فرعي") + subs.map { it.name }).toTypedArray()
                    android.app.AlertDialog.Builder(this)
                        .setTitle(parent.name)
                        .setItems(subNames) { _, pick ->
                            Store.setExpenseCategory(this, e.id, parent.id, if (pick == 0) "" else subs[pick - 1].id)
                            render()
                        }
                        .show()
                }
            }
            .show()
    }

    private fun expenseRow(e: Expense, showType: Boolean = false): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8), 0, dp(8))
        row.setOnClickListener { openExpense = e.id; render() }

        val cat = Categories.label(this, e.category, e.sub)
        if (showType) {
            val left = LinearLayout(this)
            left.orientation = LinearLayout.VERTICAL
            left.layoutDirection = View.LAYOUT_DIRECTION_RTL
            val t = TextView(this)
            t.text = e.title
            t.textSize = 13f
            t.setTextColor(textMain)
            left.addView(t)
            val ty = TextView(this)
            ty.text = if (cat.isEmpty()) "حاجات تانية" else cat
            ty.textSize = 11f
            ty.setTextColor(textMut)
            left.addView(ty)
            row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        } else {
            val t = TextView(this)
            val catPart = cat.split(" · ").lastOrNull() ?: ""
            t.text = if (cat.isNotEmpty() && !e.title.contains(catPart)) e.title + " · " + cat else e.title
            t.textSize = 13f
            t.setTextColor(textMain)
            row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        val v = TextView(this)
        v.text = Store.amountSpan(e.amount, 0.65f)
        v.textSize = 13f
        v.setTextColor(accent)
        v.setTypeface(null, Typeface.BOLD)
        row.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = dp(12) })

        val del = TextView(this)
        del.text = "×"
        del.textSize = 18f
        del.setTextColor(danger)
        del.setPadding(dp(10), dp(2), dp(10), dp(2))
        del.setOnClickListener { Store.deleteExpense(this, e.id); render() }
        row.addView(del)
        return row
    }

    private fun edit(hint: String, numeric: Boolean = false): EditText {
        val e = EditText(this)
        e.hint = hint
        e.textSize = 13f
        e.setSingleLine(true)
        if (numeric) e.inputType = InputType.TYPE_CLASS_NUMBER
        e.background = rounded(field, 10)
        e.setPadding(dp(12), dp(8), dp(12), dp(8))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(6), 0, 0)
        e.layoutParams = lp
        return e
    }

    private fun primary(text: String, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = text
        b.textSize = 13f
        b.gravity = Gravity.CENTER
        b.setTextColor(0xFFFFFFFF.toInt())
        b.setTypeface(null, Typeface.BOLD)
        b.background = rounded(accent, 12)
        b.setPadding(0, dp(11), 0, dp(11))
        b.setOnClickListener { onClick() }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(10), 0, 0)
        b.layoutParams = lp
        return b
    }

    private fun shareBar(frac: Float, color: Int = 0): View {
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.HORIZONTAL
        holder.layoutDirection = View.LAYOUT_DIRECTION_RTL
        holder.background = rounded(field, 6)
        val f = frac.coerceIn(0.02f, 1f)
        val fill = View(this)
        fill.background = rounded(if (color == 0) accent else color, 6)
        holder.addView(fill, LinearLayout.LayoutParams(0, dp(6), f))
        holder.addView(View(this), LinearLayout.LayoutParams(0, dp(6), 1f - f))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6))
        lp.topMargin = dp(2)
        lp.bottomMargin = dp(2)
        holder.layoutParams = lp
        return holder
    }

    private fun rounded(color: Int, radiusDp: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radiusDp).toFloat()
        return g
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun monthName(): String {
        val cal = Calendar.getInstance()
        val m = cal.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale("ar", "EG")) ?: ""
        return m + " " + cal.get(Calendar.YEAR)
    }

    private fun dateLabel(ms: Long): String =
        SimpleDateFormat("EEEE، d MMMM", Locale("ar", "EG")).format(Date(ms))

    private fun dayStart(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun sameDay(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) &&
            x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR)
    }

    private fun sameMonth(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.MONTH) == y.get(Calendar.MONTH)
    }

    private fun sameWeek(a: Long, b: Long): Boolean {
        val x = Calendar.getInstance().apply { timeInMillis = a }
        val y = Calendar.getInstance().apply { timeInMillis = b }
        val wx = x.get(Calendar.WEEK_OF_YEAR)
        val wy = y.get(Calendar.WEEK_OF_YEAR)
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && wx == wy
    }
}

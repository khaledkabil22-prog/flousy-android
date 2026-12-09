package com.flousy.app

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class AddItemActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(dp(18), dp(18), dp(18), dp(12))
        val pal = Skin.palette(this)
        root.setBackgroundColor(pal.card)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(pal.card))
        window.statusBarColor = pal.card
        window.navigationBarColor = pal.card

        val title = TextView(this)
        title.text = "حاجة جديدة للبيت"
        title.textSize = 16f
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        title.setTextColor(pal.text)
        root.addView(title)

        val name = EditText(this)
        name.hint = "الطلب"
        name.setTextColor(pal.text)
        name.setHintTextColor(pal.textMut)
        root.addView(name)

        val note = TextView(this)
        note.text = "اكتب الاسم بس، والسعر بيتحط لوحده."
        note.textSize = 12f
        note.setTextColor(pal.textMut)
        root.addView(note)

        val save = Button(this)
        save.text = "ضيف"
        save.setBackgroundColor(pal.accent)
        save.setTextColor(0xFFFFFFFF.toInt())
        root.addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).also { it.topMargin = dp(6) })

        save.setOnClickListener {
            val t = name.text.toString().trim()
            if (t.isEmpty()) {
                Toast.makeText(this, "اكتب اسم الحاجة", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val q = Store.parseQuick(t)
            if (q.first.isEmpty()) {
                Toast.makeText(this, "اكتب اسم الحاجة", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Store.addItem(this, q.first, q.second)
            Toast.makeText(this, "اتضافت", Toast.LENGTH_SHORT).show()
            finish()
        }

        setContentView(root)
        fun walk(v: View) { if (v is TextView) v.typeface = Fonts.get(this, v.typeface?.isBold == true); if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i)) }
        walk(root)
        name.requestFocus()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}

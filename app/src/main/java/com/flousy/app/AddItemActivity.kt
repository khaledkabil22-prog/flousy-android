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
        root.setBackgroundColor(0xFFFFFFFF.toInt())

        val title = TextView(this)
        title.text = "حاجة جديدة للبيت"
        title.textSize = 16f
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        title.setTextColor(0xFF14181F.toInt())
        root.addView(title)

        val name = EditText(this)
        name.hint = "اسم الحاجة"
        root.addView(name)

        val price = EditText(this)
        price.hint = "السعر (اختياري)"
        price.inputType = InputType.TYPE_CLASS_NUMBER
        root.addView(price)

        val save = Button(this)
        save.text = "ضيف"
        save.setBackgroundColor(0xFF1F9D63.toInt())
        save.setTextColor(0xFFFFFFFF.toInt())
        root.addView(save, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)).also { it.topMargin = dp(6) })

        save.setOnClickListener {
            val t = name.text.toString().trim()
            if (t.isEmpty()) {
                Toast.makeText(this, "اكتب اسم الحاجة", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Store.addItem(this, t, Store.parseNum(price.text.toString()))
            Toast.makeText(this, "اتضافت", Toast.LENGTH_SHORT).show()
            finish()
        }

        setContentView(root)
        name.requestFocus()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}

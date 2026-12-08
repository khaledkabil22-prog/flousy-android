package com.flousy.app

import android.content.Context
import android.graphics.Typeface

/** One font (Tajawal) for Arabic text and digits, so numbers never switch typeface. */
object Fonts {
    private var regular: Typeface? = null
    private var bold: Typeface? = null

    fun get(c: Context, isBold: Boolean): Typeface {
        try {
            if (regular == null) {
                regular = Typeface.createFromAsset(c.applicationContext.assets, "fonts/Tajawal-Regular.ttf")
                bold = Typeface.createFromAsset(c.applicationContext.assets, "fonts/Tajawal-Bold.ttf")
            }
            return (if (isBold) bold else regular) ?: Typeface.DEFAULT
        } catch (e: Exception) {
            return if (isBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }
}

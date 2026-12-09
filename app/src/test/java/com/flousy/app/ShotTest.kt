package com.flousy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.FileOutputStream
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ar-rEG-w364dp-h789dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotTest {

    private fun dayStart(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun shot(name: String, dark: Boolean, day: Long?, expense: Long?) {
        val app = RuntimeEnvironment.getApplication()
        Skin.setMode(app, if (dark) Skin.DARK else Skin.LIGHT)
        val act = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val fd = MainActivity::class.java.getDeclaredField("openDay"); fd.isAccessible = true; fd.set(act, day)
        val fe = MainActivity::class.java.getDeclaredField("openExpense"); fe.isAccessible = true; fe.set(act, expense)
        val m = MainActivity::class.java.getDeclaredMethod("render"); m.isAccessible = true; m.invoke(act)
        val root = act.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(728, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1578, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 728, 1578)
        val bmp = Bitmap.createBitmap(728, 1578, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        FileOutputStream("/tmp/$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun dayAndExpense() {
        val c = RuntimeEnvironment.getApplication()
        val now = System.currentTimeMillis()
        val grocery = listOf(
            ExpenseLine("لبن بخيره", 1.0, "500 مل", 27.0),
            ExpenseLine("مرقة كنور", 5.0, "8 جم", 1.0),
            ExpenseLine("شيبسي تايجر", 1.0, "قطعة", 10.0),
            ExpenseLine("جبنة عبور لاند", 1.0, "500 جم", 55.0),
            ExpenseLine("زبادي جهينة", 2.0, "180 جم", 14.0)
        )
        Store.saveExpenses(c, mutableListOf(
            Expense(900L, "بقالة", 125L, now - 3600_000L, "food", "grocery", grocery),
            Expense(901L, "بنزين", 1130L, now - 7200_000L, "fuel", ""),
            Expense(902L, "كارتة", 15L, now - 5400_000L, "", "")
        ))
        val day = dayStart(now)
        shot("v11_day_light", false, day, null)
        shot("v11_day_dark", true, day, null)
        shot("v11_expense_light", false, null, 900L)
        shot("v11_expense_dark", true, null, 900L)
    }
}

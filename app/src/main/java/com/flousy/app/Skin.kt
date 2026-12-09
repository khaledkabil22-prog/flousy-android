package com.flousy.app

import android.content.Context
import android.content.res.Configuration

/**
 * One place that decides what the app looks like. The phone's own setting leads, and the switch in
 * الإعدادات can pin it to light or dark. Widgets ask the same question, so they follow too.
 */
object Skin {

    private const val PREFS = "flousy_store"
    private const val K_MODE = "theme_mode"

    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    data class Palette(
        val dark: Boolean,
        val bg: Int,
        val card: Int,
        val field: Int,
        val text: Int,
        val textMut: Int,
        val line: Int,
        val accent: Int,
        val accentSoft: Int,
        val danger: Int,
        val del: Int,
        val tickIdle: Int,
        val doneText: Int
    )

    fun mode(c: Context): String =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(K_MODE, SYSTEM) ?: SYSTEM

    fun setMode(c: Context, m: String) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(K_MODE, m).apply()
        Widgets.refreshAll(c)
    }

    fun dark(c: Context): Boolean = when (mode(c)) {
        LIGHT -> false
        DARK -> true
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(c: Context): Palette = if (dark(c)) Palette(
        dark = true,
        bg = 0xFF0E1116.toInt(),
        card = 0xFF171C23.toInt(),
        field = 0xFF212832.toInt(),
        text = 0xFFF2F5F8.toInt(),
        textMut = 0xFF9AA4B2.toInt(),
        line = 0xFF232A33.toInt(),
        accent = 0xFF35B87E.toInt(),
        accentSoft = 0xFF17301F.toInt(),
        danger = 0xFFE06C5B.toInt(),
        del = 0xFF5A6472.toInt(),
        tickIdle = 0xFF5A6472.toInt(),
        doneText = 0xFF6B7480.toInt()
    ) else Palette(
        dark = false,
        bg = 0xFFF2F4F7.toInt(),
        card = 0xFFFFFFFF.toInt(),
        field = 0xFFF4F6F8.toInt(),
        text = 0xFF14181F.toInt(),
        textMut = 0xFF6B7280.toInt(),
        line = 0xFFE5E8ED.toInt(),
        accent = 0xFF1F9D63.toInt(),
        accentSoft = 0xFFE6F4EC.toInt(),
        danger = 0xFFC0392B.toInt(),
        del = 0xFFD3D8DE.toInt(),
        tickIdle = 0xFFC6CCD4.toInt(),
        doneText = 0xFF9AA1AC.toInt()
    )
}

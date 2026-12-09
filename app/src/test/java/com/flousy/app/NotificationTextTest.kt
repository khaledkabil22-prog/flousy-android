package com.flousy.app

import android.content.Context
import android.text.Layout
import android.text.StaticLayout
import android.widget.TextView
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The shade draws the body in a narrow column, so the text has to wrap into whole words, never a lone mark. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ar-rEG-w411dp-h1100dp-xxhdpi")
class NotificationTextTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun lines(text: String, widthPx: Int): List<String> {
        val tv = TextView(ctx)
        tv.textSize = 14f
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tv.paint, widthPx).build()
        return (0 until layout.lineCount).map {
            text.substring(layout.getLineStart(it), layout.getLineEnd(it)).trim()
        }
    }

    @Test fun noLineIsJustAPunctuationMark() {
        val marks = setOf("،", ",", ".", "؟", "!", "؛", ":", "…")
        for (text in listOf(Reminders.MSG, Reminders.MSG_LONG)) {
            for (width in listOf(220, 300, 380, 520)) {
                val ls = lines(text, width)
                assertTrue("empty layout for " + text, ls.isNotEmpty())
                for (l in ls) assertTrue("lone mark '" + l + "' in " + text + " at " + width + "px", l !in marks)
            }
        }
    }

    @Test fun theBodyDoesNotEndWithPunctuation() {
        for (text in listOf(Reminders.MSG, Reminders.MSG_LONG)) {
            val last = text.trim().last()
            assertTrue("ends with punctuation: " + text, last !in "،,.؟!؛:…")
        }
    }

    @Test fun theCollapsedLineStaysOnOneLineAtPhoneWidth() {
        // the shade's collapsed row is roughly 240dp wide at xxhdpi
        assertTrue(lines(Reminders.MSG, 720).size == 1)
    }
}

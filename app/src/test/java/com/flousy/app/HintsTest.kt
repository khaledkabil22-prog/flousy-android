package com.flousy.app

import android.content.Context
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HintsTest {

    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Before fun before() {
        Sync.enabled = false
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        Hints.invalidate()
    }

    @Test fun aWordInTheNamePicksTheType() {
        assertEquals("food", Hints.suggest(ctx, "نسكويك")?.category)
        assertEquals("grocery", Hints.suggest(ctx, "نسكويك")?.sub)
        assertEquals("fuel", Hints.suggest(ctx, "بنزين العربية")?.category)
        assertEquals("pharmacy", Hints.suggest(ctx, "دوا للبرد")?.sub)
    }

    @Test fun arabicSpellingsAreTreatedAsTheSameWord() {
        // ة and ه, and the same word written with a different ending
        assertEquals("grocery", Hints.suggest(ctx, "جبنه")?.sub)
        assertEquals("grocery", Hints.suggest(ctx, "جبنة")?.sub)
        assertEquals("public", Hints.suggest(ctx, "أتوبيس")?.sub)
        assertEquals("public", Hints.suggest(ctx, "اتوبيس")?.sub)
    }

    @Test fun theLongerPhraseWins() {
        // مياه alone is bottled water, but فاتورة مياه is the water bill
        assertEquals("grocery", Hints.suggest(ctx, "مياه")?.sub)
        assertEquals("bills", Hints.suggest(ctx, "فاتورة مياه")?.category)
        assertEquals("water", Hints.suggest(ctx, "فاتورة مياه")?.sub)
    }

    @Test fun aNameItDoesNotKnowGetsNoGuess() {
        assertNull(Hints.suggest(ctx, "حاجة غريبة"))
        assertNull(Hints.suggest(ctx, ""))
    }

    @Test fun heCanAddAWordAndDeleteOne() {
        Hints.add(ctx, "كشري التحرير", "food", "outside")
        Hints.invalidate()
        assertEquals("outside", Hints.suggest(ctx, "كشري التحرير")?.sub)
        val before = Hints.count(ctx)
        Hints.remove(ctx, "نسكويك")
        Hints.invalidate()
        assertNull(Hints.suggest(ctx, "نسكويك"))
        assertTrue(Hints.count(ctx) < before)
        // and putting it back works
        Store.setHintsRemoved(ctx, Store.hintsRemoved(ctx).filter { it != "نسكويك" })
        Hints.invalidate()
        assertEquals("grocery", Hints.suggest(ctx, "نسكويك")?.sub)
    }
}

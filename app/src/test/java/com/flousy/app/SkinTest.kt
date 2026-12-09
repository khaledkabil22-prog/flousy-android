package com.flousy.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SkinTest {

    @Test
    fun theSwitchCanPinLightOrDark() {
        val ctx = RuntimeEnvironment.getApplication()
        Skin.setMode(ctx, Skin.DARK)
        assertTrue(Skin.dark(ctx))
        assertTrue(Skin.palette(ctx).dark)
        Skin.setMode(ctx, Skin.LIGHT)
        assertFalse(Skin.dark(ctx))
        assertFalse(Skin.palette(ctx).dark)
    }

    @Test
    fun systemFollowsThePhone() {
        val ctx = RuntimeEnvironment.getApplication()
        Skin.setMode(ctx, Skin.SYSTEM)
        assertFalse(Skin.dark(ctx))
    }

    @Test
    @Config(qualifiers = "night")
    fun systemGoesDarkWhenThePhoneIsDark() {
        val ctx = RuntimeEnvironment.getApplication()
        Skin.setMode(ctx, Skin.SYSTEM)
        assertTrue(Skin.dark(ctx))
    }
}

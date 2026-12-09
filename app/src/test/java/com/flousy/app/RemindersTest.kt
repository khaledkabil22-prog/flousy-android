package com.flousy.app

import android.app.NotificationManager
import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RemindersTest {
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    @Test fun aReminderIsOnlyOverdueAfterTheGracePeriod() {
        assertFalse(Reminders.overdue(0L, 9_000_000L))
        assertFalse(Reminders.overdue(1_000L, 1_000L + 60_000L))
        assertTrue(Reminders.overdue(1_000L, 1_000L + 120_000L))
    }

    @Test fun schedulingRecordsThePlannedTime() {
        ctx.getSharedPreferences("flousy_store", Context.MODE_PRIVATE).edit().clear().commit()
        assertEquals(0L, Store.reminderPlanAt(ctx))
        Reminders.schedule(ctx)
        assertTrue(Store.reminderPlanAt(ctx) > System.currentTimeMillis())
    }

    @Test fun theProblemIsReportedWhenThePhoneBlocksNotifications() {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        Reminders.ensureChannel(ctx)
        // the runtime permission is granted on a phone where he allowed notifications
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertNull(Reminders.problem(ctx))
        shadowOf(nm).setNotificationsEnabled(false)
        assertNotNull(Reminders.problem(ctx))
        assertTrue(Reminders.problem(ctx)!!.isNotEmpty())
    }
}

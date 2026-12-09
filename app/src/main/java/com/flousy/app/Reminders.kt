package com.flousy.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import java.util.Calendar
import java.util.Random
import java.util.concurrent.TimeUnit

object Reminders {
    /** Collapsed line: one short sentence, no punctuation at either end, so nothing dangles when it wraps. */
    internal const val MSG = "سجل مصروفك دلوقتي"
    /** Expanded line for the shade, also with no trailing punctuation. */
    internal const val MSG_LONG = "صرفت حاجة النهاردة؟ سجلها في فلوسي عشان تعرف فلوسك راحت فين"
    const val CHANNEL = "flousy_reminder_coin3"
    private const val REQ_REMINDER = 701
    private const val REQ_SYNC = 702

    private fun hm(s: String, fallback: Int): Int {
        val p = s.split(":")
        val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return fallback
        val m = p.getOrNull(1)?.trim()?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun inWindow(minuteOfDay: Int, fromMin: Int, toMinRaw: Int): Boolean {
        val to = if (toMinRaw == 0) 24 * 60 else toMinRaw
        return if (fromMin < to) minuteOfDay in fromMin until to else (minuteOfDay >= fromMin || minuteOfDay < to)
    }

    /** Pure function so it can be tested: next reminder time in millis. */
    fun nextTime(now: Long, minutes: Int, random: Boolean, from: String, to: String, rnd: Random = Random()): Long {
        val interval = maxOf(minutes, 15)
        val f = hm(from, 10 * 60)
        val t = hm(to, 0)
        var delay = interval.toLong()
        if (random) delay = (interval * (0.5 + rnd.nextDouble())).toLong().coerceAtLeast(15)
        var cand = now + delay * 60_000L
        val cal = Calendar.getInstance().apply { timeInMillis = cand }
        val m = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (!inWindow(m, f, t)) {
            cal.set(Calendar.HOUR_OF_DAY, f / 60)
            cal.set(Calendar.MINUTE, f % 60)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= cand) cal.add(Calendar.DAY_OF_YEAR, 1)
            cand = cal.timeInMillis
            if (random) cand += rnd.nextInt(30) * 60_000L
        }
        return cand
    }

    private fun pi(c: Context, req: Int, cls: Class<*>): PendingIntent =
        PendingIntent.getBroadcast(c, req, Intent(c, cls), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Books the next reminder and records its time so a lost alarm can be noticed. */
    fun schedule(c: Context) {
        val ctx = c.applicationContext
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = nextTime(System.currentTimeMillis(), Store.reminderMinutes(ctx), Store.reminderRandom(ctx), Store.reminderFrom(ctx), Store.reminderTo(ctx))
        Store.setReminderPlanAt(ctx, at)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, REQ_REMINDER, ReminderReceiver::class.java))
        ensureWatchdog(ctx)
    }

    /** A planned reminder that is more than this far past its time was never delivered. */
    private const val GRACE = 120_000L

    /** Pure: is a reminder overdue and undelivered? */
    fun overdue(plan: Long, now: Long): Boolean = plan > 0L && now >= plan + GRACE

    /** The alarm fired: show it, then book the next one. */
    fun fire(c: Context) {
        notifyNow(c)
        schedule(c)
    }

    /** Safety net for a lost alarm: if the planned time has passed, deliver now and rebook. */
    fun watchdog(c: Context) {
        val plan = Store.reminderPlanAt(c)
        if (overdue(plan, System.currentTimeMillis())) {
            notifyNow(c)
            schedule(c)
        }
    }

    /** WorkManager periodic job under the alarm. Survives app updates and reboots; it is re-created on both. */
    fun ensureWatchdog(c: Context) {
        try {
            val req = PeriodicWorkRequestBuilder<ReminderWatchdogWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(c.applicationContext)
                .enqueueUniquePeriodicWork("flousy_reminder_watchdog", ExistingPeriodicWorkPolicy.KEEP, req)
        } catch (e: Exception) {
        }
    }

    fun scheduleSync(c: Context) {
        val ctx = c.applicationContext
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi(ctx, REQ_SYNC, SyncReceiver::class.java)
        )
    }

    fun soundUri(c: Context): android.net.Uri =
        android.net.Uri.parse("android.resource://" + c.packageName + "/raw/flousy_chime")

    fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            for (old in listOf("flousy_reminder", "flousy_reminder_v2", "flousy_reminder_chime")) nm.deleteNotificationChannel(old)
            val ch = NotificationChannel(CHANNEL, "تذكير المصاريف", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(soundUri(c), android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            nm.createNotificationChannel(ch)
        }
    }

    /** Null when notifications can be delivered, otherwise the reason, in his words. */
    fun problem(c: Context): String? {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return "الإشعارات مقفولة للتطبيق من إعدادات التليفون"
        if (Build.VERSION.SDK_INT >= 33 &&
            c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED
        ) return "التطبيق مالوش إذن إشعارات"
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = nm.getNotificationChannel(CHANNEL)
            if (ch != null && ch.importance == NotificationManager.IMPORTANCE_NONE) return "تذكير المصروف مكتوم في إعدادات التليفون"
        }
        return null
    }

    /** True when the reminder channel itself was silenced, so the fix is the channel page, not the app page. */
    fun channelMuted(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 26) return false
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = nm.getNotificationChannel(CHANNEL) ?: return false
        return ch.importance == NotificationManager.IMPORTANCE_NONE
    }

    /** Shows a reminder now. Returns null on success, or why it could not be shown. */
    fun notifyNow(c: Context): String? {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(c)
        problem(c)?.let { return it }
        val open = PendingIntent.getActivity(
            c, 703, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_wallet)
            .setColor(0xFF1F9D63.toInt())
            .setContentTitle("فلوسي")
            .setContentText(MSG)
            .setStyle(Notification.BigTextStyle().bigText(MSG_LONG))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_stat_wallet), "صرفت",
                    PendingIntent.getActivity(
                        c, 704, Intent(c, MainActivity::class.java).putExtra("open_add", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_stat_wallet), "مصرفت",
                    PendingIntent.getBroadcast(c, 705, Intent(c, DismissReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                ).build()
            )
        if (Build.VERSION.SDK_INT < 26) b.setSound(soundUri(c))
        return try {
            nm.notify(1, b.build())
            if (Build.VERSION.SDK_INT >= 23 && nm.activeNotifications.none { it.id == 1 }) "التليفون رفض الإشعار" else null
        } catch (e: Exception) {
            e.message ?: "التليفون رفض الإشعار"
        }
    }
}

/** The WorkManager half of the reminder: it notices an alarm that never fired. */
class ReminderWatchdogWorker(appContext: Context, params: WorkerParameters) : Worker(appContext, params) {
    override fun doWork(): Result {
        try {
            Reminders.watchdog(applicationContext)
        } catch (e: Exception) {
        }
        return Result.success()
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.fire(context)
    }
}

class SyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pr = goAsync()
        Thread {
            try {
                Sync.syncNow(context)
            } finally {
                pr.finish()
            }
        }.start()
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // boot, app update, clock or timezone change: any of these can drop a pending alarm
        Reminders.schedule(context)
        Reminders.ensureWatchdog(context)
        Reminders.scheduleSync(context)
        Widgets.refreshAll(context)
        try {
            val req = androidx.work.OneTimeWorkRequestBuilder<WidgetWarmWorker>()
                .setInitialDelay(20, TimeUnit.SECONDS).build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("flousy_widget_warm", androidx.work.ExistingWorkPolicy.REPLACE, req)
        } catch (e: Exception) {
        }
    }
}

class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(1)
    }
}

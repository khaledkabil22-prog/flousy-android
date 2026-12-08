package com.flousy.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import java.util.Random

object Reminders {
    private const val MSG = "\u200Fصرفت حاجة؟ سجلها دلوقتي"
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

    fun schedule(c: Context) {
        val ctx = c.applicationContext
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = nextTime(System.currentTimeMillis(), Store.reminderMinutes(ctx), Store.reminderRandom(ctx), Store.reminderFrom(ctx), Store.reminderTo(ctx))
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, REQ_REMINDER, ReminderReceiver::class.java))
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

    fun notifyNow(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(c)
        val open = PendingIntent.getActivity(
            c, 703, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_wallet)
            .setColor(0xFF1F9D63.toInt())
            .setContentTitle("فلوسي")
            .setContentText(MSG)
            .setStyle(Notification.BigTextStyle().bigText(MSG))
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
        try {
            nm.notify(1, b.build())
        } catch (e: Exception) {
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.rollover(context)
        Reminders.notifyNow(context)
        Reminders.schedule(context)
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
        Reminders.schedule(context)
        Reminders.scheduleSync(context)
    }
}

class DismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(1)
    }
}

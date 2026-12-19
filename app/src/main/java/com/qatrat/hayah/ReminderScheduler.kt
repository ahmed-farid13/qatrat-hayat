package com.qatrat.hayah

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

object ReminderScheduler {

    const val SNOOZE_MINUTES = 15

    private fun pending(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, 100, Intent(c, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun dayAt(hour: Int, plusDays: Int = 0): Calendar =
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, plusDays)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    /**
     * الفاصل الفعلي: لو التذكير الذكي شغال وأنت متأخر عن المعدل المتوقع
     * لهدفك في الوقت ده من اليوم، التكرار بيتضاعف (بحد أدنى 20 دقيقة).
     */
    private fun effectiveInterval(c: Context): Int {
        val base = Prefs.interval(c)
        if (!Prefs.smartReminder(c)) return base

        val now = Calendar.getInstance()
        val hourNow = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60f
        val start = Prefs.startHour(c)
        val end = Prefs.endHour(c)
        val fraction = ((hourNow - start) / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)

        val goal = Prefs.goal(c)
        val expected = goal * fraction
        val behind = Prefs.intake(c) < expected - goal * 0.15f
        return if (behind) (base / 2).coerceAtLeast(20) else base
    }

    /** يحسب موعد التذكير القادم مع احترام ساعات الاستيقاظ وساعات الهدوء وتحقيق الهدف. */
    fun nextTriggerMillis(c: Context): Long {
        val start = Prefs.startHour(c)
        val end = Prefs.endHour(c)

        // لو الهدف اتحقق النهارده، التذكير الجاي بكرة أول اليوم
        if (Prefs.goalReached(c)) return dayAt(start, 1).timeInMillis

        val t = Calendar.getInstance().apply { add(Calendar.MINUTE, effectiveInterval(c)) }
        val startToday = dayAt(start)
        if (t.before(startToday)) t.timeInMillis = startToday.timeInMillis

        // تخطي ساعات الهدوء: نتحرك لأول ساعة مش هادية
        val quiet = Prefs.quiet(c)
        var guard = 0
        while (quiet.contains(t.get(Calendar.HOUR_OF_DAY)) && guard++ < 24) {
            t.add(Calendar.HOUR_OF_DAY, 1)
            t.set(Calendar.MINUTE, 0)
            t.set(Calendar.SECOND, 0)
            t.set(Calendar.MILLISECOND, 0)
        }

        // لو عدّى نهاية اليوم، نأجل لبكرة أول اليوم
        return if (t.after(dayAt(end))) dayAt(start, 1).timeInMillis else t.timeInMillis
    }

    fun scheduleNext(c: Context) {
        if (!Prefs.enabled(c)) {
            cancel(c)
            return
        }
        scheduleAt(c, nextTriggerMillis(c))
    }

    /** جدولة لوقت محدد (تستخدم في الغفوة). */
    fun scheduleAt(c: Context, millis: Long) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // setAndAllowWhileIdle لا تحتاج إذن "المنبهات الدقيقة" وتعمل حتى في وضع توفير الطاقة
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(c))
    }

    fun cancel(c: Context) {
        (c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(c))
    }
}

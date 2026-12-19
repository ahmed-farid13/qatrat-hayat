package com.qatrat.hayah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** يُستدعى عند موعد التذكير: يعرض الإشعار (لو مناسب) ويجدول التالي. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!Prefs.enabled(context)) return
        val pending = goAsync()
        Thread {
            try {
                // تحديث درجة الحرارة مرة في اليوم (بيأثر على الهدف)
                WeatherFetcher.refreshIfStale(context)

                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val inWindow = hour >= Prefs.startHour(context) && hour <= Prefs.endHour(context)
                val isQuiet = Prefs.quiet(context).contains(hour)
                // لو شربت قبل التذكير بوقت قصير، مفيش داعي نزعجك
                val justDrank = System.currentTimeMillis() - Prefs.lastDrink(context) <
                    Prefs.interval(context) * 60_000L / 2

                if (inWindow && !isQuiet && !justDrank && !Prefs.goalReached(context)) {
                    Notifications.show(context)
                }
            } catch (_: Exception) {
            } finally {
                ReminderScheduler.scheduleNext(context)
                pending.finish()
            }
        }.start()
    }
}

/** زر "شربت كوب" من داخل الإشعار. */
class DrinkReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Prefs.addIntake(context, Prefs.glass(context))
        Notifications.cancel(context)
        // نعيد حساب التذكير من الآن
        ReminderScheduler.scheduleNext(context)
    }
}

/** زر "غفوة" من داخل الإشعار: يأجل التذكير 15 دقيقة. */
class SnoozeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Notifications.cancel(context)
        ReminderScheduler.scheduleAt(
            context,
            System.currentTimeMillis() + ReminderScheduler.SNOOZE_MINUTES * 60_000L
        )
    }
}

/** إعادة جدولة التذكيرات بعد إعادة تشغيل الجهاز أو تحديث التطبيق. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Notifications.createChannel(context)
        ReminderScheduler.scheduleNext(context)
        WaterWidget.updateAll(context)
    }
}

package com.qatrat.hayah

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Locale

object Notifications {
    const val NOTIF_ID = 1001

    /**
     * في أندرويد نغمة الإشعار والاهتزاز مربوطين بالقناة ولا يتغيرا بعد إنشائها،
     * فنعمل قناة جديدة باسم مختلف كل ما تتغير النغمة أو الاهتزاز.
     */
    private fun channelId(c: Context): String {
        val h = Math.abs(Prefs.sound(c).hashCode())
        return "water_${h}_${if (Prefs.vibrate(c)) 1 else 0}"
    }

    fun soundUri(c: Context): Uri? = when (val s = Prefs.sound(c)) {
        "" -> Uri.parse("android.resource://${c.packageName}/${R.raw.drop}")
        "silent" -> null
        else -> Uri.parse(s)
    }

    fun createChannel(c: Context) {
        val lc = Loc.wrap(c)
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = channelId(c)

        // نمسح القنوات القديمة بتاعتنا
        nm.notificationChannels
            .filter { it.id.startsWith("water_") && it.id != id }
            .forEach { nm.deleteNotificationChannel(it.id) }

        val vib = Prefs.vibrate(c)
        val ch = NotificationChannel(
            id, lc.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = lc.getString(R.string.channel_desc)
            enableVibration(vib)
            if (vib) vibrationPattern = longArrayOf(0, 250, 150, 250)
            setSound(
                soundUri(c),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        nm.createNotificationChannel(ch)
    }

    private fun liters(ml: Int) = String.format(Locale.US, "%.2f", ml / 1000f)

    fun show(c: Context) {
        createChannel(c)
        val lc = Loc.wrap(c)
        val intake = Prefs.intake(c)
        val goal = Prefs.goal(c)
        val glass = Prefs.glass(c)

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), flags)
        val drink = PendingIntent.getBroadcast(c, 1, Intent(c, DrinkReceiver::class.java), flags)
        val snooze = PendingIntent.getBroadcast(c, 4, Intent(c, SnoozeReceiver::class.java), flags)

        val msg = lc.resources.getStringArray(R.array.reminder_messages).random()
        val progress = lc.getString(R.string.notif_progress, liters(intake), liters(goal))
        val n = NotificationCompat.Builder(c, channelId(c))
            .setSmallIcon(R.drawable.ic_drop)
            .setContentTitle(lc.getString(R.string.app_name))
            .setContentText(msg)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$msg\n$progress"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(0xFF1E88E5.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, lc.getString(R.string.notif_drink, glass), drink)
            .addAction(0, lc.getString(R.string.notif_snooze, ReminderScheduler.SNOOZE_MINUTES), snooze)
            .build()

        try {
            NotificationManagerCompat.from(c).notify(NOTIF_ID, n)
        } catch (_: SecurityException) {
            // المستخدم لم يمنح إذن الإشعارات
        }
    }

    fun cancel(c: Context) = NotificationManagerCompat.from(c).cancel(NOTIF_ID)
}

package com.qatrat.hayah

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Locale

/** ودجت الشاشة الرئيسية: يعرض التقدم وزر "+ كوب". */
class WaterWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        private fun liters(ml: Int): String =
            String.format(Locale.US, "%.2f", ml / 1000f).trimEnd('0').trimEnd('.')

        fun build(c: Context): RemoteViews {
            val lc = Loc.wrap(c)
            val intake = Prefs.intake(c)
            val goal = Prefs.goal(c)
            val glass = Prefs.glass(c)
            val pct = ((intake * 100f) / goal).toInt().coerceIn(0, 100)

            val v = RemoteViews(c.packageName, R.layout.widget_water)
            v.setTextViewText(R.id.w_title, lc.getString(R.string.app_name))
            v.setTextViewText(R.id.w_amount, lc.getString(R.string.widget_amount, liters(intake), liters(goal)))
            v.setTextViewText(R.id.w_percent, "$pct%")
            v.setProgressBar(R.id.w_progress, 100, pct, false)
            v.setTextViewText(R.id.w_button, lc.getString(R.string.widget_btn, glass))

            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            v.setOnClickPendingIntent(
                R.id.w_button,
                PendingIntent.getBroadcast(c, 2, Intent(c, DrinkReceiver::class.java), flags)
            )
            v.setOnClickPendingIntent(
                R.id.w_root,
                PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java), flags)
            )
            return v
        }

        fun updateAll(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, WaterWidget::class.java))
            ids.forEach { m.updateAppWidget(it, build(c)) }
        }
    }
}

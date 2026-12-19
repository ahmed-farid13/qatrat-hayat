package com.qatrat.hayah

import android.content.Context
import java.time.LocalDate

/** تخزين كل إعدادات التطبيق وكمية المياه المشروبة اليوم. */
object Prefs {
    private fun sp(c: Context) =
        c.getSharedPreferences("qatrat_hayah", Context.MODE_PRIVATE)

    private fun today() = LocalDate.now().toString()

    const val WORKOUT_ML = 350
    const val MAX_WORKOUT_ML = 1050
    const val MAX_GOAL_ML = 6000

    // ===== الهدف =====

    /** الهدف الأساسي اللي بيحدده المستخدم (مل). */
    fun baseGoal(c: Context) = sp(c).getInt("goal", 2500)
    fun setBaseGoal(c: Context, v: Int) {
        sp(c).edit().putInt("goal", v).apply()
        WaterWidget.updateAll(c)
    }

    /** هدف ذكي: يزود الهدف حسب الحرارة والتمرين. */
    fun smart(c: Context) = sp(c).getBoolean("smart", true)
    fun setSmart(c: Context, v: Boolean) {
        sp(c).edit().putBoolean("smart", v).apply()
        WaterWidget.updateAll(c)
    }

    // درجة الحرارة العظمى لليوم (تتجدد يوميًا من الإنترنت)
    fun setTemp(c: Context, t: Float) {
        sp(c).edit().putFloat("temp", t).putString("tempDay", today()).apply()
        WaterWidget.updateAll(c)
    }
    fun tempIsFresh(c: Context) = sp(c).getString("tempDay", "") == today()
    fun temp(c: Context): Float? =
        if (tempIsFresh(c)) sp(c).getFloat("temp", 0f) else null

    // آخر موقع معروف (تقريبي) لاستخدامه في الخلفية
    fun lat(c: Context) = sp(c).getFloat("lat", 30.04f).toDouble()
    fun lon(c: Context) = sp(c).getFloat("lon", 31.24f).toDouble()
    fun setLocation(c: Context, lat: Double, lon: Double) =
        sp(c).edit().putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).apply()

    /** الزيادة بسبب الحرارة (مل). */
    fun weatherBonus(c: Context): Int {
        if (!smart(c)) return 0
        val t = temp(c) ?: return 0
        return when {
            t >= 35f -> 500
            t >= 30f -> 300
            t >= 25f -> 150
            else -> 0
        }
    }

    /** الزيادة بسبب التمارين اللي سجلها المستخدم النهارده (مل). */
    fun workoutBonus(c: Context): Int {
        if (!smart(c)) return 0
        val p = sp(c)
        return if (p.getString("workoutDay", "") == today()) p.getInt("workout", 0) else 0
    }

    fun addWorkout(c: Context) {
        val now = (workoutBonus(c) + WORKOUT_ML).coerceAtMost(MAX_WORKOUT_ML)
        sp(c).edit().putString("workoutDay", today()).putInt("workout", now).apply()
        WaterWidget.updateAll(c)
    }

    fun clearWorkout(c: Context) {
        sp(c).edit().putInt("workout", 0).apply()
        WaterWidget.updateAll(c)
    }

    /** الهدف الفعلي لليوم = الأساسي + الحرارة + التمرين. */
    fun goal(c: Context) =
        (baseGoal(c) + weatherBonus(c) + workoutBonus(c)).coerceAtMost(MAX_GOAL_ML)

    // ===== الكوب والتذكير =====

    // حجم الكوب بالمللي لتر
    fun glass(c: Context) = sp(c).getInt("glass", 250)
    fun setGlass(c: Context, v: Int) {
        sp(c).edit().putInt("glass", v).apply()
        WaterWidget.updateAll(c)
    }

    // الفاصل بين التذكيرات بالدقائق
    fun interval(c: Context) = sp(c).getInt("interval", 60)
    fun setInterval(c: Context, v: Int) = sp(c).edit().putInt("interval", v).apply()

    // ساعة البداية والنهاية (0-23)
    fun startHour(c: Context) = sp(c).getInt("startHour", 8)
    fun setStartHour(c: Context, v: Int) = sp(c).edit().putInt("startHour", v).apply()
    fun endHour(c: Context) = sp(c).getInt("endHour", 23)
    fun setEndHour(c: Context, v: Int) = sp(c).edit().putInt("endHour", v).apply()

    fun enabled(c: Context) = sp(c).getBoolean("enabled", true)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("enabled", v).apply()

    /** تذكير ذكي: يزود التكرار لو المستخدم متأخر عن المعدل المتوقع. */
    fun smartReminder(c: Context) = sp(c).getBoolean("smartReminder", true)
    fun setSmartReminder(c: Context, v: Boolean) =
        sp(c).edit().putBoolean("smartReminder", v).apply()

    /** ساعات الهدوء (صلاة / اجتماعات): ساعات لا يصل فيها تذكير. */
    fun quiet(c: Context): Set<Int> =
        (sp(c).getString("quiet", "") ?: "")
            .split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun toggleQuiet(c: Context, hour: Int): Set<Int> {
        val s = quiet(c).toMutableSet()
        if (!s.add(hour)) s.remove(hour)
        sp(c).edit().putString("quiet", s.sorted().joinToString(",")).apply()
        return s
    }

    fun vibrate(c: Context) = sp(c).getBoolean("vibrate", true)
    fun setVibrate(c: Context, v: Boolean) = sp(c).edit().putBoolean("vibrate", v).apply()

    // الوزن بالكيلو (0 = غير محدد)
    fun weight(c: Context) = sp(c).getInt("weight", 0)
    fun setWeight(c: Context, v: Int) = sp(c).edit().putInt("weight", v).apply()

    // النغمة: "" = نغمة قطرة الماء المدمجة، "silent" = صامت، أو رابط نغمة اختارها المستخدم
    fun sound(c: Context) = sp(c).getString("sound", "") ?: ""
    fun setSound(c: Context, v: String) = sp(c).edit().putString("sound", v).apply()

    // المظهر: 0 = تلقائي (حسب النظام)، 1 = فاتح، 2 = داكن
    fun theme(c: Context) = sp(c).getInt("theme", 0)
    fun setTheme(c: Context, v: Int) = sp(c).edit().putInt("theme", v).apply()

    // اللغة: "" = تلقائي، "ar" = عربي، "en" = English
    fun lang(c: Context) = sp(c).getString("lang", "") ?: ""
    fun setLang(c: Context, v: String) = sp(c).edit().putString("lang", v).apply()

    // ===== الكمية =====

    /** كمية اليوم الحالي، وتبدأ من صفر تلقائيًا مع كل يوم جديد. */
    fun intake(c: Context): Int {
        val p = sp(c)
        if (p.getString("day", "") != today()) {
            p.edit().putString("day", today()).putInt("intake", 0).apply()
            return 0
        }
        return p.getInt("intake", 0)
    }

    fun lastDrink(c: Context) = sp(c).getLong("lastDrink", 0L)

    fun addIntake(c: Context, ml: Int): Int {
        val now = (intake(c) + ml).coerceAtLeast(0)
        val e = sp(c).edit().putInt("intake", now)
        if (ml > 0) e.putLong("lastDrink", System.currentTimeMillis())
        e.apply()
        WaterWidget.updateAll(c)
        return now
    }

    fun goalReached(c: Context) = intake(c) >= goal(c)
}

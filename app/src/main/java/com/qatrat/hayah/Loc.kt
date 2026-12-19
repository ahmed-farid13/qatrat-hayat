package com.qatrat.hayah

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** تغيير لغة التطبيق (تلقائي / عربي / English) بشكل مستقل عن لغة النظام. */
object Loc {

    /** يرجّع Context بلغة التطبيق المختارة، ويصلح للاستخدام في الإشعارات والودجت. */
    fun wrap(c: Context): Context {
        val lang = Prefs.lang(c)
        if (lang.isEmpty()) return c
        val locale = Locale(lang)
        val cfg = Configuration(c.resources.configuration)
        cfg.setLocale(locale)
        cfg.setLayoutDirection(locale)
        return c.createConfigurationContext(cfg)
    }

    /** هل اللغة الحالية تُكتب من اليمين لليسار؟ */
    fun isRtl(c: Context): Boolean = wrap(c).getString(R.string.lang_code) == "ar"
}

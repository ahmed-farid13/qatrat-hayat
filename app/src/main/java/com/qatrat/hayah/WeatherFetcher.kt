package com.qatrat.hayah

import android.content.Context
import android.location.LocationManager
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * يجيب أعلى درجة حرارة متوقعة النهارده من Open-Meteo (مجاني وبدون مفتاح).
 * لازم يتنادى من thread خلفي (مش الـ UI thread).
 */
object WeatherFetcher {

    fun refreshIfStale(c: Context) {
        if (Prefs.smart(c) && !Prefs.tempIsFresh(c)) fetch(c)
    }

    fun fetch(c: Context): Boolean {
        val (lat, lon) = location(c)
        return try {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&daily=temperature_2m_max&timezone=auto&forecast_days=1"
            )
            val con = url.openConnection() as HttpURLConnection
            con.connectTimeout = 6000
            con.readTimeout = 6000
            val text = try {
                con.inputStream.bufferedReader().use { it.readText() }
            } finally {
                con.disconnect()
            }
            val t = JSONObject(text)
                .getJSONObject("daily")
                .getJSONArray("temperature_2m_max")
                .getDouble(0)
            Prefs.setTemp(c, t.toFloat())
            true
        } catch (_: Exception) {
            false
        }
    }

    /** موقع تقريبي: آخر موقع معروف لو الإذن متاح، وإلا آخر موقع محفوظ، وإلا القاهرة. */
    private fun location(c: Context): Pair<Double, Double> {
        try {
            val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                val l = lm.getLastKnownLocation(p)
                if (l != null) {
                    Prefs.setLocation(c, l.latitude, l.longitude)
                    return l.latitude to l.longitude
                }
            }
        } catch (_: Exception) {
            // لا يوجد إذن موقع أو المزوّد غير متاح
        }
        return Prefs.lat(c) to Prefs.lon(c)
    }
}

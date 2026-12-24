package app.layby

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    fun sp(c: Context): SharedPreferences = c.getSharedPreferences("carhub", Context.MODE_PRIVATE)

    /** Car screen zoom, 0.6 – 1.5. Lower = more content fits on the screen. */
    fun carScale(c: Context): Float = sp(c).getFloat("scale", 1f)
    /** Simple controls: for cars without a touchscreen, the car side uses Android Auto's own lists and buttons. */
    /** Speed and distances in miles: the user's choice, else miles where the roads use them (UK, US…). */
    fun miles(c: Context): Boolean = when (sp(c).getString("speed_unit", "auto")) {
        "mph" -> true; "kmh" -> false
        else -> autoMiles(c)
    }
    // The country only changes when you cross a border: asked at most once a minute (the cockpit reads this 20 times a second).
    private var autoMilesAt = 0L
    private var autoMilesValue = false
    private fun autoMiles(c: Context): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (autoMilesAt == 0L || now - autoMilesAt > 60_000) {
            autoMilesValue = homeCountry(c) in setOf("GB", "US", "LR", "MM", "IM", "JE", "GG", "GI", "PR")
            autoMilesAt = now
        }
        return autoMilesValue
    }
    /** Extra space Layby leaves on the car screen, in dp: left, top, right, bottom (0–160 each). */
    fun carMargins(c: Context): IntArray = listOf("l", "t", "r", "b").map { sp(c).getInt("margin_$it", 0).coerceIn(0, 160) }.toIntArray()
    fun setCarMargin(c: Context, side: Int, dp: Int) = sp(c).edit().putInt("margin_" + "ltrb"[side], dp.coerceIn(0, 160)).apply()
    fun setMiles(c: Context, on: Boolean) = sp(c).edit().putString("speed_unit", if (on) "mph" else "kmh").apply()

    fun simpleControls(c: Context): Boolean = sp(c).getBoolean("simple_controls", false)
    fun setSimpleControls(c: Context, on: Boolean) = sp(c).edit().putBoolean("simple_controls", on).apply()
    fun setCarScale(c: Context, v: Float) = sp(c).edit().putFloat("scale", v.coerceIn(0.6f, 1.5f)).apply()

    /** The country of the phone's mobile network, else its region setting. */
    private fun homeCountry(c: Context): String {
        val net = try { c.getSystemService(android.telephony.TelephonyManager::class.java)?.networkCountryIso } catch (_: Exception) { null }
        return (net?.takeIf { it.length == 2 } ?: java.util.Locale.getDefault().country).uppercase()
    }
}

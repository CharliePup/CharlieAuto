package app.layby

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** A short tick on the phone when you press something that acts on the car (remote buttons, tiles, games). */
object Haptics {
    fun on(c: Context) = Prefs.sp(c).getBoolean("haptics", true)
    fun set(c: Context, v: Boolean) = Prefs.sp(c).edit().putBoolean("haptics", v).apply()

    private fun vib(c: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    } catch (_: Exception) { null }

    /** A light click (tiles, remote buttons). */
    fun tap(c: Context) {
        if (!on(c)) return
        try {
            val v = vib(c) ?: return
            if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            else v.vibrate(VibrationEffect.createOneShot(12, 120))
        } catch (_: Exception) {}
    }

    /** A stronger pulse (game buttons, rumble from the game). */
    fun pulse(c: Context, ms: Int) {
        if (!on(c)) return
        try { vib(c)?.vibrate(VibrationEffect.createOneShot(ms.toLong(), minOf(255, 60 + ms))) } catch (_: Exception) {}
    }
}

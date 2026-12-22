package app.layby

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.TextUtils
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import app.layby.core.DriveModes
import java.util.Locale

/**
 * 5.0: the calm clock screen while driving — a big clock, the date, a tiny weather picture, the next turn from the
 * phone's navigation app, the battery on cars that charge, and a small line with what is playing. The user picks
 * the clock's style, which pieces show and the background (Layby's moving one, a flat colour or a photo).
 * Written for Layby (MIT).
 */
class ClockDriveView(
    ctx: Context,
    private val now: ((String, String, Boolean) -> Unit) -> Unit,
    private val playPause: () -> Unit,
) : FrameLayout(ctx) {
    private var active = false
    private val ambient = AmbientView(ctx) { active && bgKind == "animated" }
    private val photo = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; visibility = GONE }
    private val shade = View(ctx).apply { setBackgroundColor(0x88000000.toInt()); visibility = GONE }
    private val clock = TextClock(ctx).apply { setTextColor(Color.WHITE); gravity = Gravity.CENTER; includeFontPadding = false }
    private val date = TextClock(ctx).apply { setTextColor(0xFFCFD6E6.toInt()); gravity = Gravity.CENTER }
    private val sky = SkyGlyph(ctx)
    private val temp = TextView(ctx).apply { setTextColor(0xFFCFD6E6.toInt()); textSize = 18f }
    private val weatherRow = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
    private val navIcon = ImageView(ctx)
    private val navText = TextView(ctx).apply { setTextColor(Color.WHITE); textSize = 17f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val navRow = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
    private val battery = TextView(ctx).apply { setTextColor(0xFF9BE3B0.toInt()); textSize = 16f; gravity = Gravity.CENTER }
    private val musicText = TextView(ctx).apply { setTextColor(0xFFE6E9F2.toInt()); textSize = 15f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    private val musicBtn = ImageView(ctx).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }
    private val musicBar = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
    private var bgKind = "animated"
    private var photoShown: String? = null
    private var weatherOn = false
    private val tick = object : Runnable { override fun run() { refresh(); if (active) postDelayed(this, 2000) } }

    init {
        setBackgroundColor(DriveModes.COLORS[0])
        addView(ambient, LayoutParams(MATCH, MATCH))
        addView(photo, LayoutParams(MATCH, MATCH))
        addView(shade, LayoutParams(MATCH, MATCH))
        val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        col.addView(clock, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(date, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(2) })
        weatherRow.addView(sky, LinearLayout.LayoutParams(dp(26), dp(26)))
        weatherRow.addView(temp, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(8) })
        col.addView(weatherRow, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(12) })
        navRow.addView(navIcon, LinearLayout.LayoutParams(dp(28), dp(28)))
        navRow.addView(navText, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(10) })
        navRow.setPadding(dp(14), dp(6), dp(16), dp(6))
        navRow.background = android.graphics.drawable.GradientDrawable().apply { setColor(0x33FFFFFF); cornerRadius = dp(18).toFloat() }
        col.addView(navRow, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(12) })
        col.addView(battery, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(10) })
        addView(col, LayoutParams(MATCH, MATCH).apply { bottomMargin = dp(48) })
        musicBar.addView(musicText, LinearLayout.LayoutParams(0, WRAP, 1f))
        musicBar.addView(musicBtn, LinearLayout.LayoutParams(dp(40), dp(40)))
        musicBar.setPadding(dp(16), dp(2), dp(6), dp(2))
        musicBar.background = android.graphics.drawable.GradientDrawable().apply { setColor(0x40000000); cornerRadius = dp(22).toFloat() }
        musicBtn.setOnClickListener { playPause(); postDelayed({ refresh() }, 400) }
        addView(musicBar, LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(dp(80), 0, dp(80), dp(8)) })
    }

    /**
     * The clock's size follows the screen's height. Set before the children are measured: set later (after the size
     * was known) the change could miss the layout pass, leaving the clock measured small and drawn big, so cut off.
     */
    private var sizedFor = -1
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = MeasureSpec.getSize(heightMeasureSpec)
        if (h > 0 && h != sizedFor) {
            sizedFor = h
            clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, h * 0.30f)
            date.setTextSize(TypedValue.COMPLEX_UNIT_PX, (h * 0.065f).coerceAtLeast(dp(16).toFloat()))
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    fun setActive(on: Boolean) {
        if (on == active) { if (on) applyChoices(); return }
        active = on
        removeCallbacks(tick)
        if (on) { applyChoices(); post(tick); ambient.invalidate() }
        else if (weatherOn) { CockpitData.stop(true); weatherOn = false }
    }

    private fun widget(w: String) = Prefs.sp(context).getBoolean(DriveModes.widgetKey(w), w in DriveModes.DEFAULT_ON)

    /** Reads the user's choices (set on the phone in Settings › Car screen › Clock screen). */
    private fun applyChoices() {
        val sp = Prefs.sp(context)
        clock.typeface = when (DriveModes.style(sp.getString(DriveModes.STYLE, null))) {
            "bold" -> Typeface.create("sans-serif", Typeface.BOLD)
            "mono" -> Typeface.MONOSPACE
            "serif" -> Typeface.create("serif", Typeface.NORMAL)
            else -> Typeface.create("sans-serif-thin", Typeface.NORMAL)
        }
        clock.format24Hour = "HH:mm"; clock.format12Hour = "h:mm"
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
        date.format24Hour = pattern; date.format12Hour = pattern
        date.visibility = if (widget("date")) VISIBLE else GONE
        val wantWeather = widget("weather")
        if (wantWeather != weatherOn) { if (wantWeather) CockpitData.start(context, true) else CockpitData.stop(true); weatherOn = wantWeather }
        val photoUri = sp.getString(DriveModes.PHOTO, null)
        bgKind = DriveModes.bg(sp.getString(DriveModes.BG, null), photoUri != null)
        val color = sp.getInt(DriveModes.COLOR, DriveModes.COLORS[0])
        setBackgroundColor(if (bgKind == "color") color else DriveModes.COLORS[0])
        ambient.visibility = if (bgKind == "animated") VISIBLE else GONE
        if (bgKind == "photo") showPhoto(photoUri!!) else { photo.visibility = GONE; shade.visibility = GONE; photo.setImageDrawable(null); photoShown = null }
        refresh()
    }

    /** The user's own background photo, read small enough for the car screen, off the main thread. */
    private fun showPhoto(uri: String) {
        photo.visibility = VISIBLE; shade.visibility = VISIBLE
        if (photoShown == uri) return
        photoShown = uri
        val w = width.coerceAtLeast(800); val app = context.applicationContext
        Net.io.execute {
            val b: Bitmap? = try {
                val u = Uri.parse(uri)
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                app.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
                var s = 1; while (o.outWidth / (s * 2) >= w) s *= 2
                app.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
            } catch (_: Exception) { null }
            post { if (photoShown == uri) { if (b != null) photo.setImageBitmap(b) else { photo.visibility = GONE; shade.visibility = GONE } } }
        }
    }

    private fun refresh() {
        if (!active) return
        val c = context
        // Weather: only the picture and the temperature, when there is a reading.
        val w = if (weatherOn) CockpitData.weather else null
        if (w != null && !w.tempC.isNaN()) {
            sky.set(DriveModes.sky(w.code), w.isDay)
            temp.text = if (Prefs.miles(c)) "%d°F".format((w.tempC * 9 / 5 + 32).toInt()) else "%d°C".format(Math.round(w.tempC).toInt())
            weatherRow.visibility = VISIBLE
        } else weatherRow.visibility = GONE
        // The next turn from the navigation app on the phone (needs notification access).
        val step = if (widget("nav")) NavInfo.current else null
        if (step != null && (step.title.isNotBlank() || step.text.isNotBlank())) {
            navText.text = listOf(step.title, step.text).filter { it.isNotBlank() }.joinToString(" · ")
            if (step.icon != null) { navIcon.setImageBitmap(step.icon); navIcon.visibility = VISIBLE } else navIcon.visibility = GONE
            navRow.visibility = VISIBLE
        } else navRow.visibility = GONE
        // The battery, on cars that charge.
        val pct = if (widget("battery") && Pause.kind(c).charging) Pause.card(c).percent else null
        battery.text = pct?.let { tr("Battery %1\$s%%", it.toInt().toString()) }.orEmpty()
        battery.visibility = if (pct != null) VISIBLE else GONE
        // What is playing: one small line, title and artist.
        if (widget("music")) now { t, s, playing ->
            if (t.isBlank()) { musicBar.visibility = GONE; return@now }
            musicText.text = if (s.isBlank()) t else "$t — $s"
            musicBtn.setImageResource(if (playing) R.drawable.ms_pause else R.drawable.ms_play)
            musicBtn.contentDescription = if (playing) tr("Pause") else tr("Play")
            musicBar.visibility = VISIBLE
        } else musicBar.visibility = GONE
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private companion object { const val MATCH = LayoutParams.MATCH_PARENT; const val WRAP = LayoutParams.WRAP_CONTENT }
}

/** A minimal line drawing of the sky: sun or moon, cloud, rain, snow, fog, storm. Layby's own drawing. */
class SkyGlyph(ctx: Context) : View(ctx) {
    private var sky = DriveModes.Sky.CLEAR
    private var day = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; color = 0xFFE6E9F2.toInt() }
    private val r = RectF()

    fun set(s: DriveModes.Sky, isDay: Boolean) { if (s != sky || isDay != day) { sky = s; day = isDay; invalidate() } }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); if (w <= 0f) return
        p.strokeWidth = w * 0.08f
        fun sun(cx: Float, cy: Float, rad: Float) {
            if (day) {
                c.drawCircle(cx, cy, rad, p)
                for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); val c1 = Math.cos(a).toFloat(); val s1 = Math.sin(a).toFloat()
                    c.drawLine(cx + c1 * rad * 1.45f, cy + s1 * rad * 1.45f, cx + c1 * rad * 1.9f, cy + s1 * rad * 1.9f, p) }
            } else { r.set(cx - rad, cy - rad, cx + rad, cy + rad); c.drawArc(r, 60f, 240f, false, p) }
        }
        fun cloud(top: Float) {
            r.set(w * 0.12f, top, w * 0.88f, top + h * 0.38f); c.drawRoundRect(r, h * 0.19f, h * 0.19f, p)
            r.set(w * 0.30f, top - h * 0.16f, w * 0.66f, top + h * 0.20f); c.drawArc(r, 180f, 180f, false, p)
        }
        when (sky) {
            DriveModes.Sky.CLEAR -> sun(w / 2, h / 2, w * 0.2f)
            DriveModes.Sky.PARTLY -> { sun(w * 0.34f, h * 0.32f, w * 0.13f); cloud(h * 0.48f) }
            DriveModes.Sky.CLOUD -> cloud(h * 0.36f)
            DriveModes.Sky.FOG -> for (i in 0 until 3) c.drawLine(w * 0.15f, h * (0.3f + i * 0.2f), w * 0.85f, h * (0.3f + i * 0.2f), p)
            DriveModes.Sky.RAIN -> { cloud(h * 0.2f); for (i in 0 until 3) c.drawLine(w * (0.3f + i * 0.2f), h * 0.72f, w * (0.26f + i * 0.2f), h * 0.9f, p) }
            DriveModes.Sky.SNOW -> { cloud(h * 0.2f); for (i in 0 until 3) c.drawPoint(w * (0.3f + i * 0.2f), h * 0.82f, p) }
            DriveModes.Sky.STORM -> { cloud(h * 0.2f); c.drawLine(w * 0.55f, h * 0.64f, w * 0.44f, h * 0.8f, p); c.drawLine(w * 0.44f, h * 0.8f, w * 0.56f, h * 0.8f, p); c.drawLine(w * 0.56f, h * 0.8f, w * 0.46f, h * 0.95f, p) }
        }
    }
}

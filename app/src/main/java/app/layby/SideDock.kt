package app.layby

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import app.layby.core.Split
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * 5.0 MultiView: Layby's own panel beside the main area of the car screen. It shows one thing at a time (what is
 * playing, the clock with the break timer, the charge), chosen by tapping its title. Written for Layby (MIT).
 */
class SideDock(
    ctx: Context,
    /** What is playing: title, subtitle, playing — or nothing (empty title). */
    private val now: ((String, String, Boolean) -> Unit) -> Unit,
    private val playPause: () -> Unit,
    private val skip: (Boolean) -> Unit,
    private val onRatio: () -> Unit,
    private val onClose: () -> Unit,
) : LinearLayout(ctx) {
    private val title = TextView(ctx)
    private val ratio = TextView(ctx)
    private val body = FrameLayout(ctx)
    private var panel = "now"
    private var running = false
    private val tick = object : Runnable { override fun run() { update(); if (running) postDelayed(this, 1000) } }

    private val big = text(40f, bold = true)
    private val line1 = text(18f, bold = true)
    private val line2 = text(15f, color = 0xFFB8B8C8.toInt())
    private val line3 = text(15f, color = 0xFFFFC46B.toInt())
    private val controls = LinearLayout(ctx).apply { gravity = Gravity.CENTER }
    private val playBtn = button(R.drawable.ms_play) { playPause(); postDelayed({ update() }, 400) }

    init {
        orientation = VERTICAL
        background = GradientDrawable().apply { setColor(0xFF0E1220.toInt()) }
        isClickable = true
        val head = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(14), dp(10), dp(8), dp(4)) }
        title.apply {
            textSize = 15f; setTextColor(0xFF8FB8FF.toInt()); setTypeface(typeface, Typeface.BOLD); maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron, 0); compoundDrawablePadding = dp(4)
            setOnClickListener { onTitle?.invoke() }
            contentDescription = tr("Change what the side panel shows")
        }
        head.addView(title, LayoutParams(0, WRAP, 1f))
        ratio.apply {
            textSize = 13f; setTextColor(Color.WHITE); setPadding(dp(10), dp(6), dp(10), dp(6))
            background = GradientDrawable().apply { setColor(0xFF1C1C26.toInt()); cornerRadius = dp(14).toFloat() }
            setOnClickListener { onRatio() }
            contentDescription = tr("Change the size of the side panel")
        }
        head.addView(ratio, LayoutParams(WRAP, WRAP).apply { marginEnd = dp(6) })
        head.addView(button(R.drawable.ic_close) { onClose() }.apply { contentDescription = tr("Close the side panel") }, LayoutParams(dp(40), dp(40)))
        addView(head, LayoutParams(MATCH, WRAP))

        val col = LinearLayout(ctx).apply { orientation = VERTICAL; gravity = Gravity.CENTER; setPadding(dp(16), dp(8), dp(16), dp(16)) }
        col.addView(big); col.addView(line1, LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
        col.addView(line2, LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })
        col.addView(line3, LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })
        controls.addView(button(R.drawable.ms_prev) { skip(false) }, LayoutParams(dp(56), dp(56)))
        controls.addView(playBtn, LayoutParams(dp(64), dp(64)).apply { marginStart = dp(12); marginEnd = dp(12) })
        controls.addView(button(R.drawable.ms_next) { skip(true) }, LayoutParams(dp(56), dp(56)))
        col.addView(controls, LayoutParams(MATCH, WRAP).apply { topMargin = dp(14) })
        body.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(body, LayoutParams(MATCH, 0, 1f))
    }

    /** Tapping the title: set by CarUi, which knows which panels this car offers. */
    var onTitle: (() -> Unit)? = null

    fun setPanel(p: String) { panel = p; update() }
    fun setRatio(r: Int) { ratio.text = "$r/${100 - r}" }

    fun start() { if (running) return; running = true; removeCallbacks(tick); post(tick) }
    fun stop() { running = false; removeCallbacks(tick) }

    private fun update() {
        title.text = when (panel) { "clock" -> tr("Clock and break"); "charge" -> tr("Charging"); else -> tr("Now playing") }
        controls.visibility = if (panel == "now") VISIBLE else GONE
        when (panel) {
            "clock" -> {
                big.text = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
                line1.text = DateFormat.getDateInstance(DateFormat.FULL).format(Date())
                val left = if (Pause.running(context)) app.layby.core.BreakTimer.clock(Pause.remainingMs(context)) else null
                line2.text = left?.let { tr("Break: %1\$s left", it) } ?: tr("No break timer running")
                val sleep = app.layby.core.SleepTimer.minutesLeft()
                line3.text = if (sleep > 0) tr("Sleep timer: %1\$s min", sleep.toString()) else ""
            }
            "charge" -> {
                val k = Pause.card(context)
                big.text = k.percent?.let { "${it.toInt()}%" } ?: "—"
                line1.text = k.minutesToTarget?.let { m -> if (m == 0) tr("Target reached") else tr("%1\$s%% in about %2\$s min", Pause.target(context).toString(), m.toString()) }
                    ?: if (k.percent == null) tr("Waiting for the car's battery reading") else ""
                line2.text = k.rangeKm?.let { km -> tr("Range: %1\$s", if (Prefs.miles(context)) "%d mi".format((km * 0.621371f).toInt()) else "%d km".format(km.toInt())) }.orEmpty()
                line3.text = k.kwh?.let { tr("About %1\$s kWh added (estimate)", "%.1f".format(Locale.getDefault(), it)) }.orEmpty()
            }
            else -> now { t, s, playing ->
                big.text = ""
                line1.text = t.ifBlank { tr("Nothing playing") }
                line2.text = s
                line3.text = ""
                playBtn.setImageResource(if (playing) R.drawable.ms_pause else R.drawable.ms_play)
                playBtn.contentDescription = if (playing) tr("Pause") else tr("Play")
            }
        }
        big.visibility = if (big.text.isNullOrEmpty()) GONE else VISIBLE
    }

    private fun text(size: Float, bold: Boolean = false, color: Int = Color.WHITE) = TextView(context).apply {
        textSize = size; setTextColor(color); gravity = Gravity.CENTER; maxLines = 3; ellipsize = TextUtils.TruncateAt.END
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun button(res: Int, onClick: () -> Unit) = ImageView(context).apply {
        setImageResource(res); scaleType = ImageView.ScaleType.CENTER_INSIDE; setPadding(dp(12), dp(12), dp(12), dp(12))
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF1C1C26.toInt()) }
        setOnClickListener { onClick() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object { const val MATCH = LayoutParams.MATCH_PARENT; const val WRAP = LayoutParams.WRAP_CONTENT }
}

/** For [SideDock.setPanel] checks: the panel list as the car offers it. */
internal fun splitPanels(c: Context) = Split.panels(Pause.kind(c).charging)

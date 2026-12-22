package app.layby

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import app.layby.core.BreakTimer
import app.layby.core.Charging

/**
 * The break on the phone (5.0): start or end the break timer, the photo folder for the car's photo frame, and in EV
 * mode the numbers only you know (battery size, price per kWh) that turn the car's readings into estimates.
 */
class PauseActivity : AppCompatActivity() {
    private lateinit var u: PhoneUi
    private lateinit var col: LinearLayout
    private var clock: android.widget.TextView? = null
    private var wasRunning = false
    /** Every second only the clock changes; the page is rebuilt when the break starts or ends, so taps aren't lost. */
    private val tick = object : Runnable { override fun run() {
        val c = this@PauseActivity
        if (Pause.endsAt(c) > 0 && Pause.remainingMs(c) == 0L) Pause.over(c)
        val running = Pause.running(c)
        if (running != wasRunning) render() else if (running) clock?.text = BreakTimer.clock(Pause.remainingMs(c))
        col.postDelayed(this, 1000)
    } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("Break")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        u = PhoneUi(this)
        col = u.page()
        render()
    }

    override fun onResume() { super.onResume(); render(); col.removeCallbacks(tick); col.post(tick) }
    override fun onPause() { super.onPause(); col.removeCallbacks(tick) }
    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun render() {
        col.removeAllViews()
        val kind = Pause.kind(this)

        col.addView(u.section(tr("Break timer")))
        val tc = u.card()
        wasRunning = Pause.running(this)
        clock = null
        if (wasRunning) {
            val big = u.text(BreakTimer.clock(Pause.remainingMs(this)), 34f, bold = true).apply { setPadding(u.dp(16), u.dp(12), u.dp(16), 0) }
            clock = big
            tc.addView(big)
            u.addRow(tc, u.row(u.icon(res = R.drawable.ms_timer), tr("left of your break"), null, null,
                u.pill("+${BreakTimer.EXTEND} min", PhoneUi.BLUE) { Pause.extend(this); render() },
                u.pill(tr("End"), PhoneUi.RED) { Pause.stop(this); render() }))
        } else {
            u.addRow(tc, u.row(u.icon(res = R.drawable.ms_timer), tr("Start a break"), tr("A notification tells you when it's over"), null,
                *BreakTimer.CHOICES.map { m -> u.pill("$m", PhoneUi.BLUE, filled = true) { Pause.start(this, m); render() } }.toTypedArray()))
        }
        col.addView(tc)

        if (kind.charging) {
            col.addView(u.section(tr("Charging")))
            val cc = u.card()
            val cap = Pause.capacity(this)
            u.addRow(cc, u.row(u.icon(res = R.drawable.ms_bolt), tr("Battery size"), cap?.let { tr("%1\$s kWh", fmt(it)) } ?: tr("Not set: needed for the energy and cost estimates"),
                { number(tr("Battery size"), tr("Usable capacity in kWh, from the car's manual"), Pause.CAPACITY, cap, 10f, 250f) }, u.chevron()))
            val price = Pause.price(this)
            u.addRow(cc, u.row(u.icon(res = R.drawable.ms_bolt), tr("Price per kWh"), price?.let { fmt(it) } ?: tr("Not set: needed for the cost estimate"),
                { number(tr("Price per kWh"), tr("What the charging point charges; type it at each stop if it changes"), Pause.PRICE, price, 0.01f, 5f) }, u.chevron()))
            u.addRow(cc, u.row(u.icon(res = R.drawable.ms_bolt), tr("Charging target"), tr("A notification when the battery gets there"), null,
                *Charging.TARGETS.map { t -> u.pill("$t%", PhoneUi.GREEN, filled = Pause.target(this) == t) { Prefs.sp(this).edit().putInt(Pause.TARGET, t).apply(); render() } }.toTypedArray()))
            col.addView(cc)
            col.addView(u.note(tr("Battery level, range and whether the cable is in come from the car, only if it shares them with Android Auto. Charging speed, time to target, energy and cost are Layby's estimates from those readings and your numbers.")))
        }

        col.addView(u.section(tr("Photo frame")))
        val pc = u.card()
        val name = Photos.name(this)
        u.addRow(pc, u.row(u.icon(res = R.drawable.ms_photo), name ?: tr("Pick a folder"), if (name == null) tr("Pictures to show on the car's break screen") else tr("Shown on the car's break screen"), {
            try { @Suppress("DEPRECATION") startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PICK) } catch (_: Exception) { Toast.makeText(this, tr("This phone has no folder picker."), Toast.LENGTH_SHORT).show() }
        }, if (name != null) u.pill(tr("Remove"), PhoneUi.RED) { Photos.clear(this); render() } else u.chevron()))
        col.addView(pc)
        col.addView(u.note(tr("Layby reads only the folder you pick and never sends your photos anywhere. Rain, waves and forest sounds are on the car's break screen.")))
        col.addView(u.space(24))
    }

    private fun fmt(v: Float) = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.', ',')

    private fun number(title: String, hint: String, key: String, now: Float?, min: Float, max: Float) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(now?.let { fmt(it) }.orEmpty()); this.hint = hint
        }
        AlertDialog.Builder(this).setTitle(title).setMessage(hint).setView(input)
            .setPositiveButton(tr("Save")) { _, _ ->
                val v = input.text.toString().trim().replace(',', '.').toFloatOrNull()
                if (v == null || v.isNaN()) Prefs.sp(this).edit().remove(key).apply()
                else if (v < min || v > max) Toast.makeText(this, tr("That number looks wrong."), Toast.LENGTH_SHORT).show()
                else Prefs.sp(this).edit().putFloat(key, v).apply()
                render()
            }
            .setNeutralButton(tr("Clear")) { _, _ -> Prefs.sp(this).edit().remove(key).apply(); render() }
            .setNegativeButton(tr("Cancel"), null).show()
    }

    @Deprecated("Android's folder picker answers here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == PICK && resultCode == RESULT_OK && uri != null) {
            try { Photos.setFolder(this, uri) } catch (_: Exception) { Toast.makeText(this, tr("This folder couldn't be read."), Toast.LENGTH_SHORT).show() }
            render()
        }
    }

    private companion object { const val PICK = 4902 }
}

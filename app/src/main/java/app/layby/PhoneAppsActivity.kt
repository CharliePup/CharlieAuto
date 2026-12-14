package app.layby

import android.os.Bundle
import android.widget.Toast
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

/** Choose phone apps to show as tiles on the car screen. */
class PhoneAppsActivity : AppCompatActivity() {
    private lateinit var ui: PhoneUi
    private lateinit var col: LinearLayout
    private var query = ""
    private var all: List<PhoneApps.App> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("Phone apps on the car")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ui = PhoneUi(this)
        val page = ui.page()
        page.addView(ui.note(tr("Each app you add becomes a tile on the car screen. Tapping it opens the app on your phone and shows ") +
            tr("the phone screen on the car display. Android asks once each time to allow screen sharing. Parked use only.")))
        val search = EditText(this).apply {
            hint = tr("Search your apps")
            setSingleLine(); setTextColor(PhoneUi.TEXT); setHintTextColor(PhoneUi.MUTED); textSize = 16f
            background = ui.rounded(PhoneUi.CARD, 14, PhoneUi.LINE)
            setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(e: Editable?) { query = e?.toString()?.trim()?.lowercase().orEmpty(); render() }
            })
        }
        page.addView(search, ui.lp(10))
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(col, ui.lp(0))
        Net.io.execute {
            val list = PhoneApps.installed(this)
            runOnUiThread { all = list; render() }
        }
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun icon(a: PhoneApps.App) = ImageView(this).apply {
        setImageDrawable(a.icon); layoutParams = LinearLayout.LayoutParams(ui.dp(40), ui.dp(40))
    }

    override fun onResume() { super.onResume(); if (::col.isInitialized) render() }

    private fun render() {
        col.removeAllViews()
        val u = ui
        val chosen = PhoneApps.chosen(this)
        val mine = PhoneApps.chosenApps(this)
        // The whole phone screen on the car (was its own row in Settings).
        val c0 = u.card()
        u.addRow(c0, u.row(u.icon(res = app.layby.R.drawable.ms_screen, bg = 0xFF00439C.toInt()), tr("The whole phone screen"),
            tr("Any app as it is on the phone, e.g. game streaming (parked only)"), null,
            if (Mirror.isRunning) u.pill(tr("Stop"), PhoneUi.RED) { Mirror.stop(); render() }
            else u.pill(tr("Show"), PhoneUi.ACCENT, filled = true) { Mirror.start(this) }))
        if (MirrorAudio.supported()) {
            val snd = MirrorAudio.on(this)
            u.addRow(c0, u.row(u.icon(emoji = "🔊"), tr("Sound through the car (test)"),
                tr("The shared app's sound plays in the car too. Android asks for audio access once: Layby only passes the sound on, it never records it. Some apps don't allow it."), null,
                u.pill(if (snd) tr("On") else tr("Off"), if (snd) PhoneUi.GREEN else PhoneUi.MUTED, filled = snd) {
                    MirrorAudio.set(this, !snd)
                    if (!snd && !MirrorAudio.allowed(this)) requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 7)
                    if (Mirror.isRunning) Toast.makeText(this, tr("Applies the next time you share the screen"), Toast.LENGTH_LONG).show()
                    render()
                }))
        }
        col.addView(c0)

        col.addView(u.section(tr("On the car screen")))
        val c1 = u.card()
        mine.forEach { a ->
            u.addRow(c1, u.row(icon(a), a.label, null, null, u.pill(tr("Remove"), PhoneUi.RED) { PhoneApps.remove(this, a.pkg); render() }))
        }
        if (mine.isEmpty()) u.addRow(c1, u.row(u.icon(res = app.layby.R.drawable.ms_add), tr("No apps yet"), tr("Add some from the list below")))
        col.addView(c1)

        col.addView(u.section(tr("Your apps")))
        val c2 = u.card()
        if (all.isEmpty()) u.addRow(c2, u.row(null, tr("Loading your apps…"), null))
        all.filter { it.pkg !in chosen && (query.isEmpty() || it.label.lowercase().contains(query)) }.take(150).forEach { a ->
            u.addRow(c2, u.row(icon(a), a.label, null, null, u.pill(tr("Add"), PhoneUi.ACCENT, filled = true) { PhoneApps.add(this, a.pkg); render() }))
        }
        col.addView(c2)
        col.addView(u.space(24))
    }
}

package app.layby

import android.os.Bundle
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity

/**
 * Sections (4.0): one switch for each part of Layby. A section turned off leaves the car's home, the phone's
 * launchpad and these settings, and nothing else can open it. Its data (playlists, teams, saves) stays.
 */
class SectionsActivity : AppCompatActivity() {
    private lateinit var ui: PhoneUi
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("Sections")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ui = PhoneUi(this)
        col = ui.page()
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun render() {
        col.removeAllViews()
        val u = ui
        col.addView(u.note(tr("Turn off the parts of Layby you don't use. They disappear from the car and from this app, and come back as they were when you turn them on again.")))
        col.addView(u.section(tr("Show in Layby")))
        val c = u.card()
        Tiles.SECTIONS.forEach { s ->
            val on = Tiles.on(this, s.key)
            u.addRow(c, u.row(null, tr(s.label), tr(s.note), { flip(s.key, on) },
                u.pill(if (on) tr("Shown") else tr("Hidden"), if (on) PhoneUi.GREEN else PhoneUi.MUTED, filled = on) { flip(s.key, on) })
                .apply { alpha = if (on) 1f else 0.55f })
        }
        col.addView(c)
        col.addView(u.note(tr("Video on the car is always for when you're parked: that has no switch.")))
        col.addView(u.space(24))
    }

    private fun flip(key: String, on: Boolean) {
        Tiles.setSection(this, key, !on)
        if (on && key == "x:phone" && Mirror.isRunning) Mirror.stop() // the phone screen on the car stops with its section
        CarController.ui?.let { ui -> ui.post { ui.refreshSections() } }
        render()
    }
}

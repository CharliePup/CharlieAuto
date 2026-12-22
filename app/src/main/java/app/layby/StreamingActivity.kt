package app.layby

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Streaming services on the phone (5.0, moved here from Settings): sign in once on the phone, send a service to the
 * car, find where a film is streaming, and edit the list.
 */
class StreamingActivity : AppCompatActivity() {
    private lateinit var u: PhoneUi
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("Streaming services")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        u = PhoneUi(this)
        col = u.page()
    }

    override fun onResume() { super.onResume(); render() } // back from a sign-in: show the new state
    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun render() {
        col.removeAllViews()
        col.addView(u.note(tr("Sign in once here: the car uses the same sign-ins.")))
        val svc = u.card()
        u.addRow(svc, u.row(u.icon(emoji = "🔎"), tr("Find a film or series"), tr("Which of your services has it, or which other one does"),
            { startActivity(Intent(this, FindActivity::class.java)) }, u.chevron()))
        Sites.load(this).forEach { s ->
            val st = SignIn.state(this, s)
            u.addRow(svc, u.row(u.icon(url = Sites.iconUrl(s)), s.name,
                when (st) { SignIn.State.IN -> "✓ " + tr("Signed in") + " · " + Site.shownHost(s.url); SignIn.State.OUT -> tr("Not signed in") + " · " + Site.shownHost(s.url); else -> Site.shownHost(s.url) },
                null,
                if (st == SignIn.State.IN) u.pill(tr("Account"), PhoneUi.GREEN) { open(s) } else u.pill(tr("Sign in"), PhoneUi.BLUE) { open(s) },
                u.pill(tr("On car"), PhoneUi.ACCENT, filled = true) {
                    Toast.makeText(this, CarController.openFromPhone(s.url, s.desktop) ?: tr("Opened on the car screen"), Toast.LENGTH_SHORT).show()
                }))
        }
        u.addRow(svc, u.row(u.icon(res = R.drawable.ms_edit), tr("Edit streaming services"), tr("Add, remove or reorder"),
            { startActivity(Intent(this, ServicesActivity::class.java)) }, u.chevron()))
        col.addView(svc)
        col.addView(u.note(tr("In any app, tap Share › Layby to open a video on the car")))
        col.addView(u.space(24))
    }

    private fun open(s: Site) = startActivity(Intent(this, PhoneWebActivity::class.java)
        .putExtra("url", s.url).putExtra("desktop", s.desktop).putExtra("name", s.name))
}

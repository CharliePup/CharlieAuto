package app.layby

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/** Help & settings › Premium: what it is, buying it on Ko-fi (€5), entering the code, or inviting 2 friends. */
class PremiumActivity : AppCompatActivity() {
    private lateinit var ui: PhoneUi
    private lateinit var page: LinearLayout
    private lateinit var code: EditText
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("Layby Premium")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ui = PhoneUi(this)
        page = ui.page()
        code = EditText(this).apply {
            hint = "LAYBY-XXXX-XXXX-XXXX"; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(PhoneUi.TEXT); setHintTextColor(PhoneUi.MUTED)
            background = ui.rounded(0xFF262935.toInt(), 10)
            setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        }
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun render() {
        page.removeAllViews()
        val u = ui
        val on = Premium.unlocked(this)
        page.addView(u.title(tr("Layby Premium"), tr("Layby is free and stays free. Premium unlocks games, Spaceship mode, and Spotify lyrics and music videos: €5 once, for good, or free by inviting 2 friends.")))
        val st = u.card()
        u.addRow(st, u.row(u.icon(res = R.drawable.ms_rocket, bg = if (on) PhoneUi.GREEN else 0xFF5A1050.toInt()),
            if (on) tr("Premium is on · thank you!") else tr("Premium is off"),
            if (on) tr("Games, Spaceship mode, lyrics and music videos are unlocked on this phone.")
            else tr("Without it: one free game a day. Spotify's player and the drive view while moving are always free, and phones that had Layby before keep Spaceship mode, lyrics and videos."), null))
        page.addView(st)
        if (!on) {
            if (intent.getBooleanExtra("thanks", false)) page.addView(u.note(tr("Thank you for using Layby! Premium is €5 once, or free if 2 friends join with your invite code.")))
            page.addView(u.section(tr("1 · Buy Premium · €5")))
            page.addView(u.bigButton(tr("Buy on Ko-fi · €5")) {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Premium.KOFI_SHOP))) } catch (_: Exception) {}
            })
            page.addView(u.note(tr("One payment, by card or PayPal. Your code arrives by email within a few minutes (check spam too). Tips on Ko-fi are welcome, but only the €5 Premium unlocks it.")))
            page.addView(u.section(tr("2 · Enter your code")))
            val cc = u.card().apply { setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12)) }
            (code.parent as? android.view.ViewGroup)?.removeView(code)
            cc.addView(code)
            page.addView(cc)
            page.addView(u.space(8))
            page.addView(u.bigButton(tr("Activate")) {
                if (busy) return@bigButton
                if (code.text.isBlank()) { toast(tr("Enter the code first")); return@bigButton }
                busy = true; toast(tr("Checking…"))
                Premium.redeem(this, code.text.toString()) { ok, msg -> busy = false; toast(msg); if (ok) render() }
            })
            page.addView(u.note(tr("A code works on up to 3 of your phones. Layby sends only the code and an anonymous fingerprint of this phone.")))
            invites()
        }
    }

    /** Or free: invite 2 friends. Shows this phone's invite code and progress, and a box for a friend's code. */
    private fun invites() {
        val u = ui
        page.addView(u.section(tr("Or free · invite 2 friends")))
        val s = Referral.cached(this)
        val ic = u.card()
        u.addRow(ic, u.row(u.icon(emoji = "🎁"), if (s == null) tr("Your invite code…") else tr("Your invite code: %1\$s", s.code),
            if (s == null) tr("Getting it from Layby's server")
            else tr("%1\$d of %2\$d friends · a friend counts once Layby opens on their car screen", s.friends, Referral.NEEDED), null))
        page.addView(ic)
        if (s != null) {
            page.addView(u.space(8))
            page.addView(u.bigButton(tr("Share my invite code"), PhoneUi.GREEN) { Referral.share(this, s.code) })
        }
        if (!refreshed) {
            refreshed = true
            Referral.refresh(this) { r -> if (!isFinishing && !isDestroyed && (r != null || s == null)) render() }
        }
        if (s?.used != true) {
            page.addView(u.section(tr("Got a code from a friend?")))
            val fc = u.card().apply { setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12)) }
            (friend.parent as? android.view.ViewGroup)?.removeView(friend)
            fc.addView(friend)
            page.addView(fc)
            page.addView(u.space(8))
            page.addView(u.bigButton(tr("Use code"), PhoneUi.BLUE) {
                if (busy) return@bigButton
                if (friend.text.isBlank()) { toast(tr("Enter the code first")); return@bigButton }
                busy = true
                Referral.use(this, friend.text.toString()) { ok, msg -> busy = false; toast(msg); if (ok) { refreshed = false; render() } }
            })
        }
        page.addView(u.note(tr("Invites send only anonymous fingerprints of the phones involved, no names or numbers. Each phone can use one friend's code.")))
    }

    private var refreshed = false
    private val friend by lazy {
        EditText(this).apply {
            hint = "LB-XXXXXX"; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setTextColor(PhoneUi.TEXT); setHintTextColor(PhoneUi.MUTED)
            background = ui.rounded(0xFF262935.toInt(), 10)
            setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()
}

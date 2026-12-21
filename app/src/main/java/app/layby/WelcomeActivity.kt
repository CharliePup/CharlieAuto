package app.layby

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

/**
 * The first time Layby opens: a welcome with falling popcorn, then a short set-up.
 * 1 · Welcome. 2 · Is Layby installed so Android Auto shows it? 3 · What to set up first.
 * 4 · Premium (what it unlocks, €5 once). Then the wizard closes and opens what you picked. Skip is on every page.
 */
class WelcomeActivity : AppCompatActivity() {
    private lateinit var u: PhoneUi
    private var page = 0
    private var picked: Class<*>? = null
    private lateinit var content: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        u = PhoneUi(this)
        content = FrameLayout(this)
        window.decorView.setBackgroundColor(NAVY)
        setContentView(content)
        page = savedInstanceState?.getInt("page") ?: 0
        picked = savedInstanceState?.getString("picked")?.let { try { Class.forName(it) } catch (_: Exception) { null } }
        // From now on Layby opens on its normal home page, even if the set-up is skipped.
        Sites.save(this, Sites.load(this))
        Prefs.sp(this).edit().putBoolean(DONE, true).apply()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (page > 0) show(page - 1) else finish() }
        })
        show(page)
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("page", page); picked?.let { out.putString("picked", it.name) } }
    override fun onResume() {
        super.onResume()
        if (page == 1) { AaInstall.resumePending(this); show(1) } // back from Settings or the installer: carry on, check again
    }

    @Deprecated("Android's installer answers here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == AaInstall.REQ_INSTALL) { AaInstall.onInstallerResult(this, resultCode); if (page == 1) show(1) }
    }

    private fun show(p: Int) {
        page = p
        content.removeAllViews()
        when (p) {
            0 -> welcome()
            1 -> check()
            2 -> choose()
            else -> premium()
        }
    }

    private fun finishWizard() {
        picked?.let { startActivity(Intent(this, it)) }
        finish()
    }

    // ---------- 1 · welcome ----------

    private fun welcome() {
        content.addView(PopcornView(this), FrameLayout.LayoutParams(MATCH, MATCH))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(u.dp(28), u.dp(40), u.dp(28), u.dp(32)) }
        col.addView(FrameLayout(this).apply {
            addView(ImageView(context).apply { setImageResource(R.drawable.layer_background) }, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(ImageView(context).apply { setImageResource(R.drawable.layer_foreground) }, FrameLayout.LayoutParams(MATCH, MATCH))
            background = u.rounded(NAVY, 40); clipToOutline = true
        }, LinearLayout.LayoutParams(u.dp(150), u.dp(150)))
        col.addView(u.text(tr("Welcome to Layby"), 30f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, u.dp(22), 0, 0) })
        col.addView(u.text(tr("Live TV, radio, your streaming services, games and more on your car screen."), 16f, CREAM).apply { gravity = Gravity.CENTER; setPadding(0, u.dp(8), 0, u.dp(28)) })
        col.addView(u.bigButton(tr("Let's set it up")) { show(1) }, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(skip(), LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = u.dp(10) })
        content.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    // ---------- 2 · installation check ----------

    private fun check() {
        val col = column(tr("Step 1 of 3"), tr("Is everything installed?"),
            tr("Android Auto only shows apps that look like they came from Google Play. Here's what Layby sees on this phone."))
        val card = u.card()
        SetupCheck.items(this, null).forEach { item ->
            val mark = when (item.ok) { true -> "✓"; false -> "✗"; else -> "–" }
            val color = when (item.ok) { true -> PhoneUi.GREEN; false -> PhoneUi.RED; else -> PhoneUi.MUTED }
            val label = item.fixLabel; val action = item.fix
            val fix = if (item.ok != true && label != null && action != null) u.pill(label, PhoneUi.BLUE, filled = true) { action(this) } else null
            val icon = u.text(mark, 20f, color, bold = true).apply { gravity = Gravity.CENTER; minWidth = u.dp(28) }
            if (fix != null) u.addRow(card, u.row(icon, item.title, item.detail, null, fix)) else u.addRow(card, u.row(icon, item.title, item.detail))
        }
        col.addView(card)
        col.addView(u.note(tr("You can come back to this any time in Help & settings › Advanced settings and help › Setup check.")))
        nav(col, next = { show(2) })
    }

    // ---------- 3 · what to set up first ----------

    private class Choice(val label: String, val note: String, val icon: Int, val color: Int, val target: Class<*>)

    private fun choose() {
        val col = column(tr("Step 2 of 3"), tr("What would you like to set up first?"),
            tr("Pick one to start with. Everything else stays on Layby's home page for later."))
        val choices = listOf(
            Choice(tr("Live TV"), tr("Your playlists"), R.drawable.ic_tv, 0xFFB92345.toInt(), app.layby.tv.PhoneTvActivity::class.java),
            Choice(tr("Radio"), tr("Stations worldwide"), R.drawable.ms_radio, 0xFF9F1239.toInt(), RadioActivity::class.java),
            Choice(tr("Streaming"), tr("Your services"), R.drawable.ms_video, 0xFF5B3CC4.toInt(), ServicesActivity::class.java),
            Choice(tr("Phone apps"), tr("Apps on the car"), R.drawable.ms_apps, 0xFF3F4556.toInt(), PhoneAppsActivity::class.java),
            Choice(tr("My media"), tr("Plex, Jellyfin, Emby, Kodi"), R.drawable.ms_folder, 0xFF0B5C8A.toInt(), MediaServersActivity::class.java),
            Choice(tr("Sport"), tr("Your teams"), R.drawable.ms_stadium, 0xFF166534.toInt(), TeamsActivity::class.java),
        )
        choices.chunked(2).forEach { pair ->
            val row = LinearLayout(this)
            pair.forEach { ch -> row.addView(box(ch), LinearLayout.LayoutParams(0, u.dp(132), 1f).apply { setMargins(u.dp(6), u.dp(6), u.dp(6), u.dp(6)) }) }
            col.addView(row)
        }
        nav(col, next = { show(3) }, nextLabel = tr("Decide later"))
    }

    private fun box(ch: Choice): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        val on = picked == ch.target
        background = u.rounded(if (on) ch.color else PhoneUi.CARD, 18, if (on) Color.WHITE else PhoneUi.LINE)
        addView(ImageView(context).apply { setImageResource(ch.icon); setColorFilter(Color.WHITE) }, LinearLayout.LayoutParams(u.dp(40), u.dp(40)))
        addView(u.text(ch.label, 17f, bold = true).apply { gravity = Gravity.CENTER; setPadding(u.dp(6), u.dp(8), u.dp(6), 0) })
        addView(u.text(ch.note, 12f, if (on) Color.WHITE else PhoneUi.MUTED).apply { gravity = Gravity.CENTER; setPadding(u.dp(6), u.dp(2), u.dp(6), 0) })
        setOnClickListener { picked = ch.target; show(3) }
    }

    // ---------- 4 · Premium ----------

    private fun premium() {
        val col = column(tr("Step 3 of 3"), tr("Unlock everything"),
            tr("Layby is free and stays free. Premium is a thank-you that unlocks the extras, for good."))
        val card = u.card()
        listOf(
            Triple(R.drawable.ms_rocket, tr("Painted cockpits"), tr("27 dashboards with live gauges, from classic cars to F1 and spaceships")),
            Triple(R.drawable.ms_games, tr("Games on the car"), tr("Your phone is the controller: racing, card games, board games and more")),
            Triple(R.drawable.ms_retro, tr("Retro console"), tr("Play the classic games you own, with the phone as a controller")),
            Triple(R.drawable.ms_lyrics, tr("Lyrics and music videos"), tr("The song's words and video while your music plays")),
            Triple(R.drawable.ms_folder, tr("My media"), tr("Your own Plex, Jellyfin, Emby or Kodi library on the car")),
        ).forEach { (ic, t, d) -> u.addRow(card, u.row(u.icon(res = ic, bg = 0xFF26304A.toInt()), t, d)) }
        col.addView(card)
        col.addView(u.bigButton(tr("Get Premium · €5, forever")) {
            picked?.let { startActivity(Intent(this, it)) } // the set-up waits underneath Premium
            startActivity(Intent(this, PremiumActivity::class.java)); finish()
        }, u.lp(16))
        col.addView(u.note(tr("One payment, no subscription. Or get it free when 2 friends join with your invite code.")))
        col.addView(u.bigButton(if (picked != null) tr("Not now · start setting up") else tr("Not now · open Layby"), PhoneUi.BLUE, filled = false) { finishWizard() }, u.lp(12))
    }

    // ---------- helpers ----------

    private fun column(step: String, title: String, sub: String): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(u.dp(18), u.dp(28), u.dp(18), u.dp(24)) }
        col.addView(u.text(step.uppercase(), 12f, POPCORN, bold = true))
        col.addView(u.text(title, 26f, bold = true).apply { setPadding(0, u.dp(6), 0, 0) })
        col.addView(u.text(sub, 14f, PhoneUi.MUTED).apply { setPadding(0, u.dp(6), 0, u.dp(14)) })
        content.addView(ScrollView(this).apply { addView(col) }, FrameLayout.LayoutParams(MATCH, MATCH))
        return col
    }

    private fun nav(col: LinearLayout, next: () -> Unit, nextLabel: String = tr("Next")) {
        col.addView(u.bigButton(nextLabel) { next() }, u.lp(18))
        col.addView(skip(), u.lp(8))
    }

    private fun skip() = u.text(tr("Skip"), 15f, PhoneUi.MUTED, bold = true).apply {
        gravity = Gravity.CENTER; setPadding(0, u.dp(12), 0, u.dp(12))
        setOnClickListener { finish() }
    }

    companion object {
        const val DONE = "welcome_done"
        fun shouldShow(c: Context) = Sites.isFirstRun(c) && !Prefs.sp(c).getBoolean(DONE, false)
        private const val NAVY = 0xFF0F1B3D.toInt()
        private const val CREAM = 0xFFF6EBD3.toInt()
        private const val POPCORN = 0xFFFFC94A.toInt()
        private const val MATCH = FrameLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = FrameLayout.LayoutParams.WRAP_CONTENT
    }
}

/** Popcorn falling slowly behind the welcome: little clusters of cream and yellow puffs, turning as they fall. */
private class PopcornView(c: Context) : View(c) {
    private class Kernel(var x: Float, var y: Float, val speed: Float, val size: Float, var angle: Float, val spin: Float, val warm: Boolean)
    private val kernels = ArrayList<Kernel>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rnd = Random(7)
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { step(); invalidate() }
    }
    private var last = 0L

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        kernels.clear()
        val d = resources.displayMetrics.density
        repeat(22) { kernels += Kernel(rnd.nextFloat() * w, rnd.nextFloat() * h, (30 + rnd.nextFloat() * 50) * d, (7 + rnd.nextFloat() * 8) * d,
            rnd.nextFloat() * 360f, (rnd.nextFloat() - 0.5f) * 90f, rnd.nextBoolean()) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); last = 0L; anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    private fun step() {
        val now = System.nanoTime(); val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f); last = now
        for (k in kernels) {
            k.y += k.speed * dt; k.angle += k.spin * dt
            if (k.y - k.size * 2 > height) { k.y = -k.size * 2; k.x = rnd.nextFloat() * width }
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF0F1B3D.toInt())
        for (k in kernels) {
            canvas.save(); canvas.translate(k.x, k.y); canvas.rotate(k.angle)
            val s = k.size
            paint.color = if (k.warm) 0x55FFC94A else 0x55F6EBD3
            canvas.drawCircle(-s * 0.55f, 0f, s * 0.7f, paint)
            canvas.drawCircle(s * 0.55f, -s * 0.15f, s * 0.75f, paint)
            canvas.drawCircle(0f, -s * 0.6f, s * 0.65f, paint)
            paint.color = if (k.warm) 0x88FFE3A0.toInt() else 0x88FFFFFF.toInt()
            canvas.drawCircle(0f, s * 0.15f, s * 0.45f, paint)
            canvas.restore()
        }
    }
}

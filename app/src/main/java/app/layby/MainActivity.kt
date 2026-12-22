package app.layby

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import androidx.activity.addCallback
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/** Phone screen: the launchpad for the car, and the settings (sign in to each service, send pages to the car, manage the list). */
class MainActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private var pad: LaunchpadView? = null
    private var padScroll: ScrollView? = null
    private var settingsScroll: ScrollView? = null
    /** 5.0: Explore and Library, between Home (the launchpad) and Settings. */
    private var exploreScroll: ScrollView? = null
    private var libraryScroll: ScrollView? = null
    private var exploreList: LinearLayout? = null
    private var libraryList: LinearLayout? = null
    private var tabs: PhoneTabs? = null
    /** 0 Home · 1 Explore · 2 Library · 3 Settings. */
    private var tab = 0
    private var nav: LinearLayout? = null
    private var onPad = false
    private lateinit var ui: PhoneUi
    private var carUi: CarUi? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AaInstall.reportResult(this)
        CrashLog.install(this)
        AdBlock.init(this)
        Vpn.init(this)
        if (isOnCarDisplay()) { showCarScreen(); return }
        title = tr("Layby")
        window.decorView.post { CrashLog.showIfAny(this) }
        // Allow the "source about to expire" alerts, and start the background checks.
        // 5.0: asked in the welcome steps instead; only installs that never saw them are still asked here.
        if (Build.VERSION.SDK_INT >= 33 && !Prefs.sp(this).getBoolean(WelcomeActivity.NOTIFY_SEEN, false) && !WelcomeActivity.shouldShow(this)) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7)
        app.layby.tv.TvHealthWorker.schedule(this)
        ui = PhoneUi(this)
        buildTabs()
    }

    /** Two tabs: Launchpad (the phone as the car's remote) and Settings (everything that was here before). */
    private fun buildTabs() {
        supportActionBar?.hide()
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(40)) }
        val settings = ScrollView(this).apply { setBackgroundColor(PhoneUi.BG); addView(list) }
        val lp = LaunchpadView(this)
        val lps = ScrollView(this).apply { addView(lp) }
        pad = lp; padScroll = lps; settingsScroll = settings
        fun tabList() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(40)) }
        exploreList = tabList(); libraryList = tabList()
        exploreScroll = ScrollView(this).apply { setBackgroundColor(PhoneUi.BG); addView(exploreList) }
        libraryScroll = ScrollView(this).apply { setBackgroundColor(PhoneUi.BG); addView(libraryList) }
        tabs = PhoneTabs(this, ui) { renderTab() }
        val content = android.widget.FrameLayout(this).apply {
            addView(lps, android.widget.FrameLayout.LayoutParams(-1, -1))
            addView(exploreScroll, android.widget.FrameLayout.LayoutParams(-1, -1))
            addView(libraryScroll, android.widget.FrameLayout.LayoutParams(-1, -1))
            addView(settings, android.widget.FrameLayout.LayoutParams(-1, -1))
        }
        val bar = LinearLayout(this)
        nav = bar
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(buildInstallerBanner().also { banner = it }, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bar, LinearLayout.LayoutParams(-1, ui.dp(60)))
        })
        lp.onState = { connected, driving ->
            // While driving there are no tabs: settings wait until you park, and the launchpad stays in front.
            bar.visibility = if (driving) android.view.View.GONE else android.view.View.VISIBLE
            if (driving && !onPad) showTab(true)
            if (connected && !driving && !userPicked) showTab(true)
            styleNav(); refreshInstallerBanner()
        }
        // Someone who just updated from 4.x (no car connected) first sees Explore, with the "what's new" card.
        if (CarController.ui == null && !intent.getBooleanExtra("launchpad", false) && Prefs.sp(this).getBoolean(app.layby.core.Migrate5.WHATS_NEW, false)) showTabN(1)
        else showTab(CarController.ui != null || intent.getBooleanExtra("launchpad", false))
    }

    private fun renderTab() {
        when (tab) { 1 -> exploreList?.let { tabs?.explore(it) }; 2 -> libraryList?.let { tabs?.library(it) } }
    }

    private var userPicked = false

    /** Hidden only when the user taps "It works, hide" (per installer, so it comes back if Layby is reinstalled badly). */
    private fun installerHideKey() = "installer_warn_hidden_" + (Diagnostics.installer(this) ?: "none")

    private fun installerWarning() = !XposedState.active() && !Diagnostics.installerLooksOk(Diagnostics.installer(this)) &&
        !getSharedPreferences("ui", MODE_PRIVATE).getBoolean(installerHideKey(), false)

    private fun allTexts(v: View): List<TextView> = when (v) {
        is TextView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { allTexts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private var banner: LinearLayout? = null

    /** The same warning, short, above both tabs: many people never open Settings. Hidden while driving and on
     *  the Settings tab (the full card is there). */
    private fun refreshInstallerBanner() {
        val b = banner ?: return
        val show = installerWarning() && onPad && !(CarController.ui != null && CarController.isDriving)
        b.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun buildInstallerBanner(): LinearLayout = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xFF3A2A06.toInt())
        setPadding(ui.dp(16), ui.dp(10), ui.dp(12), ui.dp(10))
        addView(TextView(this@MainActivity).apply {
            text = "⚠️  " + tr("Android Auto is hiding Layby"); textSize = 14f
            setTextColor(0xFFFFE08A.toInt()); setTypeface(typeface, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(ui.pill(tr("How to fix"), PhoneUi.GREEN, filled = true) { userPicked = true; showTab(false); settingsScroll?.scrollTo(0, 0) })
        setOnClickListener { userPicked = true; showTab(false); settingsScroll?.scrollTo(0, 0) }
    }

    /** On the Settings tab the launchpad doesn't tick: this checks once a second whether the car started moving. */
    private val drivingWatch = object : Runnable {
        override fun run() {
            if (!onPad && CarController.ui != null && CarController.isDriving) { showTab(true); pad?.refresh() }
            else window.decorView.postDelayed(this, 1000)
        }
    }

    /** Home from the games list: back to the Launchpad tab. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        if (intent.getBooleanExtra("launchpad", false)) showTab(true)
    }

    private fun showTab(launchpad: Boolean) = showTabN(if (launchpad) 0 else 3)

    private fun showTabN(n: Int) {
        tab = n
        val launchpad = n == 0
        onPad = launchpad
        padScroll?.visibility = if (n == 0) android.view.View.VISIBLE else android.view.View.GONE
        exploreScroll?.visibility = if (n == 1) android.view.View.VISIBLE else android.view.View.GONE
        libraryScroll?.visibility = if (n == 2) android.view.View.VISIBLE else android.view.View.GONE
        settingsScroll?.visibility = if (n == 3) android.view.View.VISIBLE else android.view.View.GONE
        if (launchpad) pad?.start() else pad?.stop()
        renderTab()
        refreshInstallerBanner()
        window.decorView.removeCallbacks(drivingWatch)
        if (!launchpad && carUi == null) window.decorView.postDelayed(drivingWatch, 1000)
        styleNav()
    }

    private fun styleNav() {
        val bar = nav ?: return
        val p = if (onPad) Look.of(this) else Look.DARK
        bar.removeAllViews()
        bar.setBackgroundColor(if (onPad) p.card else 0xFF12121B.toInt())
        window.decorView.setBackgroundColor(if (onPad) p.bg else PhoneUi.BG)
        fun item(label: String, icon: Int, active: Boolean, go: () -> Unit) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            val c = if (active) p.accentStrong.let { if (p.dark) p.accent else it } else p.muted
            addView(android.widget.ImageView(this@MainActivity).apply { setImageResource(icon); imageTintList = android.content.res.ColorStateList.valueOf(c) }, LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)))
            addView(TextView(this@MainActivity).apply { text = label; textSize = 12f; setTextColor(c); gravity = Gravity.CENTER })
            contentDescription = label
            setOnClickListener { userPicked = true; go() }
        }
        bar.addView(item(tr("Home"), R.drawable.ms_tiles, tab == 0) { showTabN(0) }, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(item(tr("Explore"), R.drawable.ms_web, tab == 1) { showTabN(1) }, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(item(tr("Library"), R.drawable.ms_favorite, tab == 2) { showTabN(2) }, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(item(tr("Settings"), R.drawable.ms_edit, tab == 3) { showTabN(3) }, LinearLayout.LayoutParams(0, -1, 1f))
    }

    /** The cockpit's look: grouped like on the car; the car's cockpit switches to it at once if it's open. */
    /** The team radio messages: tap one to play it on the car. */
    private fun pickTeamRadio() {
        val board = TeamRadio.BOARD
        android.app.AlertDialog.Builder(this).setTitle(tr("F1 team radio"))
            .setItems(board.map { "▶  " + it.text }.toTypedArray()) { _, i -> TeamRadio.press(this, board[i])?.let { toast(it) } }
            .setNegativeButton(tr("Close"), null).show()
    }

    private fun pickCockpit() {
        if (CockpitLooks.all(this).isEmpty()) return
        startActivity(Intent(this, CockpitPickerActivity::class.java))
    }

    @Deprecated("Android's installer answers here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == AaInstall.REQ_INSTALL) { AaInstall.onInstallerResult(this, resultCode); render() }
    }

    override fun onResume() {
        super.onResume()
        if (::ui.isInitialized) renderTab() // favourites or history may have changed
        // First time: the welcome and set-up wizard (it marks the first run as done, even if skipped).
        if (carUi == null && WelcomeActivity.shouldShow(this)) startActivity(Intent(this, WelcomeActivity::class.java))
        else if (carUi == null && Sites.isFirstRun(this)) Sites.save(this, Sites.load(this))
        if (carUi == null) AaInstall.resumePending(this)
        if (carUi == null) render()
        if (carUi == null && onPad) pad?.start()
        if (carUi == null && !onPad) { window.decorView.removeCallbacks(drivingWatch); window.decorView.post(drivingWatch) }
        if (carUi == null) { showStatsNoticeOnce(); Stats.daily(this); Stats.flush(this) }
        if (carUi == null) Updates.check(this) { render() } // a quick look on GitHub, at most every 6 hours
        if (carUi == null && !Sites.isFirstRun(this)) Premium.maybeRemind(this)
        if (carUi == null) Referral.refreshDaily(this)
    }

    /** Android Auto opens us on its own display; the phone screen is the default display. */
    private fun isOnCarDisplay(): Boolean {
        @Suppress("DEPRECATION")
        val d: Display? = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        return d != null && d.displayId != Display.DEFAULT_DISPLAY
    }

    private fun showCarScreen() {
        supportActionBar?.hide()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val ui = CarUi(this, withToolbar = true)
        carUi = ui
        CarController.activityUi = ui
        setContentView(ui)
        CarMedia.start(this)
        onBackPressedDispatcher.addCallback(this) { if (!ui.handleBack()) finish() }
    }

    override fun onPause() {
        pad?.stop()
        window.decorView.removeCallbacks(drivingWatch)
        super.onPause()
    }

    override fun onDestroy() {
        carUi?.let { ui ->
            if (CarController.activityUi === ui) CarController.activityUi = null
            ui.destroy()
        }
        super.onDestroy()
    }

    private fun render() {
        if (!::list.isInitialized) return // opened on the car display: no phone page to draw
        list.removeAllViews()
        val u = ui
        list.addView(u.title(tr("Settings"), tr("Sign in once here: the car uses the same sign-ins.")))

        // Installed (or updated) without one of the installers: Android Auto then hides Layby. First thing on the
        // page, with the fix right there: Layby reinstalls itself through Android's installer as if from Google Play.
        val inst = Diagnostics.installer(this)
        val hideKey = installerHideKey()
        refreshInstallerBanner()
        if (AaInstall.confirmedCardPending(this)) {
            val card = u.card()
            u.addRow(card, u.row(u.icon(emoji = "🚗"), tr("Layby opened in Android Auto"), tr("The fix worked: Layby is on the car screen."), null))
            u.addRow(card, LinearLayout(this).apply {
                setPadding(u.dp(12), u.dp(4), u.dp(12), u.dp(12))
                addView(u.pill(tr("Done"), PhoneUi.MUTED) { AaInstall.confirmedCardDone(this@MainActivity); render() },
                    LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
            })
            list.addView(card, u.lp(4))
        }
        if (!installerWarning() && AaInstall.nextStepPending(this)) {
            val card = u.card()
            u.addRow(card, u.row(u.icon(emoji = "✅"), tr("Fixed: one last step in Android Auto"),
                tr("Open Android Auto › Customize launcher and check that Layby is ticked. Then connect the car and open Layby there: this card confirms it once it has opened."), null))
            u.addRow(card, LinearLayout(this).apply {
                setPadding(u.dp(12), u.dp(4), u.dp(12), u.dp(12))
                addView(u.pill(tr("Open Android Auto"), PhoneUi.GREEN, filled = true) { AaInstall.openAndroidAuto(this@MainActivity) },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = u.dp(8) })
                addView(u.pill(tr("Done"), PhoneUi.MUTED) { AaInstall.nextStepDone(this@MainActivity); render() },
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            })
            list.addView(card, u.lp(4))
        }
        if (installerWarning()) {
            val failed = AaInstall.triedAndFailed(this)
            val risk = AaInstall.brandRisk()
            val skipFix = failed || risk == 2 // on these phones the fix is usually ignored: lead with what works
            val card = u.card()
            u.addRow(card, u.row(u.icon(emoji = "⚠️"), tr("Android Auto is hiding Layby"),
                if (!failed && risk != 2 && AaInstall.fixCancelled(this)) tr("Installation cancelled: nothing changed. Tap Fix now to try again.")
                else if (failed) tr("The automatic fix didn't work on this phone: Android kept the old installer. Install Layby with the free AAAI app instead (or AA Enabler, UnknownAuto, KingInstaller): it installs Layby the way Android Auto expects and tells you about updates.")
                else if (risk == 2) tr("On %1\$s phones, Android usually ignores Layby's automatic fix. Fix it with the free Shizuku app instead: Layby reinstalls itself the way Android Auto expects, and nothing is lost. The installer apps below work too.", AaInstall.brandName())
                else tr("Installed by %1\$s, so Layby doesn't show up in the car. Tap Fix now: Layby reinstalls itself the way Android Auto expects. Nothing is lost.",
                    Diagnostics.installerName(inst)) + " " + (if (risk == 1) tr("On some %1\$s phones it doesn't work: then use the free AAAI app.", AaInstall.brandName())
                    else tr("Experimental: it may not work on every phone.")), null))
            (card.getChildAt(card.childCount - 1) as? ViewGroup)?.let { allTexts(it).forEach { t -> t.maxLines = 12 } }
            u.addRow(card, LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(u.dp(12), u.dp(4), u.dp(12), u.dp(12))
                // Phones where "Fix now" is usually ignored lead with Shizuku (Layby reinstalls itself as Google Play).
                addView((if (skipFix) u.pill(tr("Fix with Shizuku"), PhoneUi.GREEN, filled = true) { ShizukuInstall.start(this@MainActivity) }
                    else u.pill(tr("Fix now"), PhoneUi.GREEN, filled = true) { AaInstall.start(this@MainActivity) }).apply {
                    textSize = 15f; setPadding(u.dp(14), u.dp(12), u.dp(14), u.dp(12))
                }, LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT))
                if (!skipFix && risk == 1) addView(u.pill(tr("Fix with Shizuku"), PhoneUi.BLUE) { ShizukuInstall.start(this@MainActivity) },
                    LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = u.dp(8) })
                if (skipFix) addView(LinearLayout(this@MainActivity).apply {
                    setPadding(0, u.dp(8), 0, 0)
                    addView(u.pill("AAAI", PhoneUi.BLUE) { openLink(AaInstall.AAAI) },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = u.dp(8) })
                    addView(u.pill("UnknownAuto", PhoneUi.BLUE) { openLink(AaInstall.UNKNOWN_AUTO) },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = u.dp(8) })
                    addView(u.pill("KingInstaller", PhoneUi.BLUE) { openLink(AaInstall.KING_INSTALLER) },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                })
                addView(LinearLayout(this@MainActivity).apply {
                    setPadding(0, u.dp(8), 0, 0)
                    if (skipFix && !(failed && !AaInstall.retryAllowed(this@MainActivity))) addView(u.pill(tr(if (failed) "Try the fix again" else "Try the fix anyway"), PhoneUi.BLUE) { AaInstall.start(this@MainActivity) },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = u.dp(8) })
                    else addView(u.pill(tr("How to"), PhoneUi.BLUE) {
                        val l = L10n.lang.ifBlank { java.util.Locale.getDefault().language }.take(2)
                        val f = if (l in setOf("it", "de", "es", "fr", "pl", "tr", "ar")) "INSTALL.$l.md" else "INSTALL.md"
                        openLink("https://github.com/macchinina/layby/blob/main/docs/$f")
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = u.dp(8) })
                    addView(u.pill(tr("It works, hide"), PhoneUi.MUTED) {
                        getSharedPreferences("ui", MODE_PRIVATE).edit().putBoolean(hideKey, true).apply(); render()
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                })
            })
            list.addView(card, u.lp(4))
        }

        // Layby's only ad: Premium, on the phone, hidden for Premium users
        if (Premium.showCard(this)) {
            val card = u.card()
            u.addRow(card, u.row(u.icon(res = R.drawable.ms_rocket, bg = PhoneUi.GREEN), tr("Layby Premium"),
                Premium.cardLine() + "\n" + tr("€5 once on Ko-fi, or free: invite 2 friends. Layby stays free."),
                { startActivity(Intent(this, PremiumActivity::class.java)) },
                u.pill(tr("See"), PhoneUi.GREEN, filled = true) { startActivity(Intent(this, PremiumActivity::class.java)) },
                u.pill("×", PhoneUi.MUTED) { Premium.hideCard(this); render() }))
            list.addView(card, u.lp(12))
        }

        // A new version is out
        Updates.available(this)?.let { up ->
            val card = u.card()
            u.addRow(card, u.row(u.icon(res = R.drawable.ms_update, bg = PhoneUi.GREEN), tr("Layby %1\$s is out", up.version),
                tr("You have %1\$s.", Updates.current(this)) + (if (up.notes.isNotBlank()) "\n" + up.notes else ""), null))
            u.addRow(card, LinearLayout(this).apply {
                gravity = Gravity.END
                setPadding(u.dp(12), u.dp(4), u.dp(12), u.dp(10))
                addView(u.pill(tr("Later"), PhoneUi.MUTED) { Updates.dismiss(this@MainActivity); render() },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = u.dp(8) })
                addView(u.pill(tr("What's new"), PhoneUi.BLUE) { openLink(Updates.PAGE) },
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = u.dp(8) })
                // Downloads it and installs it the way Android Auto expects (as if from Google Play), over this one.
                addView(u.pill(tr("Install"), PhoneUi.GREEN, filled = true) { AaInstall.start(this@MainActivity, isFix = false) })
            })
            list.addView(card, u.lp(4))
        }

        // Sections (4.0): what Layby shows, one switch each
        val secCard = u.card()
        val off = Tiles.SECTIONS.count { !Tiles.on(this, it.key) }
        u.addRow(secCard, u.row(u.icon(res = R.drawable.ms_order, bg = PhoneUi.ACCENT), tr("Sections"),
            if (off == 0) tr("Choose what Layby shows: Live TV, games, sport and more") else tr("%1\$s turned off · tap to change", off),
            { startActivity(Intent(this, SectionsActivity::class.java)) }, u.chevron()))
        list.addView(secCard, u.lp(12))

        // Live TV
        if (Tiles.on(this, "b:tv")) {
        list.addView(u.section(tr("Live TV")))
        val tvCard = u.card()
        val channels = app.layby.tv.TvRepo.channels.size
        u.addRow(tvCard, u.row(u.icon(bg = PhoneUi.ACCENT, res = R.drawable.ic_tv), tr("Watch Live TV"),
            if (channels > 0) tr("%1\$s channels · guide, favourites, recordings", channels) else tr("Your playlists, with automatic backups"),
            { startActivity(Intent(this, app.layby.tv.PhoneLiveTvActivity::class.java)) }, u.chevron()))
        u.addRow(tvCard, u.row(u.icon(res = app.layby.R.drawable.ms_folder), tr("Sources & folders"), tr("Playlists, backup order, expiry, folders"),
            { startActivity(Intent(this, app.layby.tv.PhoneTvActivity::class.java)) }, u.chevron()))
        list.addView(tvCard)
        }

        // Radio
        if (Tiles.on(this, "b:radio")) {
        list.addView(u.section(tr("Radio")))
        val rc = u.card()
        val favs = Radio.favourites(this)
        u.addRow(rc, u.row(u.icon(res = R.drawable.ms_radio, bg = 0xFF9F1239.toInt()), tr("Internet radio"),
            if (favs.isEmpty()) tr("Stations from around the world, on the car while you drive") else favs.take(3).joinToString(" · ") { it.name },
            { startActivity(Intent(this, RadioActivity::class.java)) }, u.chevron()))
        list.addView(rc)
        }

        // Streaming services
        if (Tiles.on(this, "x:streaming")) {
        list.addView(u.section(tr("Streaming services")))
        val svc = u.card()
        u.addRow(svc, u.row(u.icon(emoji = "🔎"), tr("Find a film or series"), tr("Which of your services has it, or which other one does"),
            { startActivity(Intent(this, FindActivity::class.java)) }, u.chevron()))
        Sites.load(this).forEach { s ->
            // ✓ once you're signed in to it (from the service's own cookies in Layby's browser)
            val st = SignIn.state(this, s)
            u.addRow(svc, u.row(u.icon(url = Sites.iconUrl(s)), s.name,
                when (st) { SignIn.State.IN -> "✓ " + tr("Signed in") + " · " + Site.shownHost(s.url); SignIn.State.OUT -> tr("Not signed in") + " · " + Site.shownHost(s.url); else -> Site.shownHost(s.url) },
                null,
                if (st == SignIn.State.IN) u.pill(tr("Account"), PhoneUi.GREEN) { openOnPhone(s) } else u.pill(tr("Sign in"), PhoneUi.BLUE) { openOnPhone(s) },
                u.pill(tr("On car"), PhoneUi.ACCENT, filled = true) {
                    toast(CarController.openFromPhone(s.url, s.desktop) ?: tr("Opened on the car screen"))
                }))
        }
        u.addRow(svc, u.row(u.icon(res = app.layby.R.drawable.ms_edit), tr("Edit streaming services"), tr("Add, remove or reorder"),
            { startActivity(Intent(this, ServicesActivity::class.java)) }, u.chevron()))
        list.addView(svc)
        }

        // My media: Plex, Jellyfin, Emby and Kodi
        if (Tiles.on(this, "b:media")) {
        list.addView(u.section(tr("My media")))
        val mm = u.card()
        val servers = MediaServers.all(this)
        u.addRow(mm, u.row(u.icon(emoji = "🎬", bg = 0xFF5B2C83.toInt()), tr("Plex, Jellyfin, Emby and Kodi"),
            if (servers.isEmpty()) tr("Sign in to your own media server to watch it on the car") else servers.joinToString(" · ") { it.name },
            { startActivity(Intent(this, MediaServersActivity::class.java)) }, u.chevron()))
        list.addView(mm)
        }

        // Sport
        if (Tiles.on(this, "x:sport")) {
        list.addView(u.section(tr("Sport")))
        val sp = u.card()
        val follows = Follows.all(this)
        u.addRow(sp, u.row(u.icon(res = app.layby.R.drawable.ms_stadium), tr("My teams"),
            if (follows.isEmpty()) tr("Pick teams to see their next game on the car") else follows.joinToString(" · ") { it.name },
            { startActivity(Intent(this, TeamsActivity::class.java)) }, u.chevron()))
        list.addView(sp)
        }

        // Extras (its title only when something in it is on)
        val ex = u.card()
        if (Tiles.on(this, "b:saver")) u.addRow(ex, u.row(u.icon(res = app.layby.R.drawable.ms_landscape, bg = 0xFF1F4E79.toInt()), tr("Screensaver"), tr("Aerial videos, day or night by the clock"),
            { startActivity(Intent(this, ScreensaverSettingsActivity::class.java)) }, u.chevron()))
        val vidsOn = VideosView.hasAccess(this)
        if (Tiles.on(this, "b:videos")) u.addRow(ex, u.row(u.icon(res = app.layby.R.drawable.ms_video, bg = 0xFF00695C.toInt()), tr("Phone videos on the car"),
            if (vidsOn) tr("On · the Phone videos tile plays the videos saved on this phone")
            else tr("Tap Allow so the Phone videos tile can show the videos saved on this phone"),
            null,
            u.pill(if (vidsOn) tr("On") else tr("Allow"), if (vidsOn) PhoneUi.GREEN else PhoneUi.BLUE, filled = vidsOn) {
                if (!vidsOn) {
                    // Asked before and refused: Android won't ask again, so open Layby's settings page instead.
                    val asked = Prefs.sp(this).getBoolean("asked_videos", false)
                    if (asked && !shouldShowRequestPermissionRationale(VideosView.PERMISSION)) {
                        toast(tr("Allow Photos and videos for Layby here"))
                        startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                    } else {
                        Prefs.sp(this).edit().putBoolean("asked_videos", true).apply()
                        requestPermissions(arrayOf(VideosView.PERMISSION), 8)
                    }
                }
            }))
        val nApps = PhoneApps.chosen(this).size
        if (Tiles.on(this, "x:phone")) u.addRow(ex, u.row(u.icon(res = app.layby.R.drawable.ms_apps, bg = 0xFF2E7D32.toInt()), tr("Phone apps on the car"),
            // One row for both ways (it used to be two): apps as tiles, or the whole phone screen.
            if (Mirror.isRunning) tr("Showing the phone screen on the car")
            else if (nApps == 0) tr("Your phone's apps as tiles on the car screen, or the whole phone screen (parked only)")
            else tr("%1\$s app%2\$s on the car screen", nApps, if (nApps == 1) "" else "s"),
            { startActivity(Intent(this, PhoneAppsActivity::class.java)) },
            if (Mirror.isRunning) u.pill(tr("Stop"), PhoneUi.RED) { Mirror.stop(); toast(tr("Stopped showing the phone on the car screen")); render() }
            else u.chevron()))
        if (ex.childCount > 0) { list.addView(u.section(tr("Extras"))); list.addView(ex) }

        // 5.0: your car (EV mode) and permissions, both changeable any time
        list.addView(u.section(tr("Your car")))
        val yc = u.card()
        val kind = app.layby.core.CarKind.from(Prefs.sp(this).getString(app.layby.core.CarKind.PREF, null))
        val kinds = listOf(app.layby.core.CarKind.ELECTRIC to tr("Electric"), app.layby.core.CarKind.PLUG_IN to tr("Plug-in hybrid"), app.layby.core.CarKind.FUEL to tr("Petrol, diesel, LPG or CNG"))
        u.addRow(yc, u.row(u.icon(res = app.layby.R.drawable.ms_rocket), tr("What do you drive?"), kinds.firstOrNull { it.first == kind }?.second ?: tr("Not set"), {
            android.app.AlertDialog.Builder(this).setTitle(tr("What do you drive?"))
                .setSingleChoiceItems(kinds.map { it.second }.toTypedArray(), kinds.indexOfFirst { it.first == kind }) { d, i ->
                    Prefs.sp(this).edit().putString(app.layby.core.CarKind.PREF, kinds[i].first.id).apply(); d.dismiss(); render()
                }.setNegativeButton(tr("Cancel"), null).show()
        }, u.chevron()))
        u.addRow(yc, u.row(u.icon(res = if (kind.charging) app.layby.R.drawable.ms_bolt else app.layby.R.drawable.ms_timer),
            if (kind.charging) tr("Break and charging") else tr("Break"),
            if (kind.charging) tr("Battery size, charging target and price, break timer, photos") else tr("Break timer and photos"),
            { startActivity(Intent(this, PauseActivity::class.java)) }, u.chevron()))
        if (kind.fuelPrices) u.addRow(yc, u.row(u.icon(res = app.layby.R.drawable.ms_local_gas), tr("Fuel prices"), tr("Your fuel, self or served, the cheapest stations near you (Italy)"),
            { startActivity(Intent(this, FuelActivity::class.java)) }, u.chevron()))
        u.addRow(yc, u.row(u.icon(res = app.layby.R.drawable.ms_apps), tr("Permissions"), tr("Location, car data, phone videos and more, one at a time"),
            { startActivity(Intent(this, WelcomeActivity::class.java).putExtra(WelcomeActivity.EXTRA_PAGE, WelcomeActivity.P_PERMS)) }, u.chevron()))
        u.addRow(yc, u.row(u.icon(res = app.layby.R.drawable.ms_apps), tr("Notifications"), tr("Which ones Layby sends"),
            { startActivity(Intent(this, WelcomeActivity::class.java).putExtra(WelcomeActivity.EXTRA_PAGE, WelcomeActivity.P_NOTIFY)) }, u.chevron()))
        list.addView(yc)

        // Car screen
        list.addView(u.section(tr("Car screen")))
        val car = u.card()
        val pct = (Prefs.carScale(this) * 100).toInt()
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ms_zoom), tr("Size: %1\$s%%", pct), tr("Applies the next time you connect to the car"), null,
            u.pill("−", PhoneUi.BLUE) { changeScale(-0.1f) }, u.pill("+", PhoneUi.BLUE) { changeScale(0.1f) }))
        val moving = AmbientView.isOn(this)
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ms_landscape, bg = 0xFF2A2F6B.toInt()), tr("Moving background"),
            tr("Soft waves of light behind the car's home screen"), null,
            u.pill(if (moving) tr("On") else tr("Off"), if (moving) PhoneUi.GREEN else PhoneUi.MUTED, filled = moving) {
                AmbientView.setOn(this, !moving); render()
            }))
        val vf = Prefs.sp(this).getBoolean("video_fill", true)
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ic_fill), tr("Videos fill the screen"),
            tr("When a programme starts, it takes the whole car screen. ✕ or Back brings the buttons back."), null,
            u.pill(if (vf) tr("On") else tr("Off"), if (vf) PhoneUi.GREEN else PhoneUi.MUTED, filled = vf) { Prefs.sp(this).edit().putBoolean("video_fill", !vf).apply(); render() }))
        val mc = LaybyMediaService.enabled(this)
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ic_fill), tr("Layby in Android Auto's media list"),
            tr("Radio, podcasts and your music in Android Auto's own media screen, also while driving, and what plays in Layby on the media card next to Waze or Maps. Reconnect the car after switching."), null,
            u.pill(if (mc) tr("On") else tr("Off"), if (mc) PhoneUi.GREEN else PhoneUi.MUTED, filled = mc) { LaybyMediaService.setEnabled(this, !mc); render() }))
        u.addRow(car, u.row(u.icon(res = SideButton.icon(this)), tr("Second side button"), SideButton.label(this), {
            val ch = SideButton.choices(this); val cur = SideButton.get(this)
            android.app.AlertDialog.Builder(this).setTitle(tr("Second side button"))
                .setSingleChoiceItems(ch.map { it.second }.toTypedArray(), ch.indexOfFirst { it.first == cur }) { d, i -> SideButton.set(this, ch[i].first); d.dismiss(); render() }
                .setNegativeButton(tr("Cancel"), null).show()
        }, u.chevron()))
        val mg = Prefs.carMargins(this)
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ms_screen), tr("Car screen margins"),
            if (mg.all { it == 0 }) tr("If Android Auto covers part of Layby, move it inward") else tr("Left %1\$s · top %2\$s · right %3\$s · bottom %4\$s", mg[0], mg[1], mg[2], mg[3]),
            { pickMargins() }, u.chevron()))
        u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ms_order), tr("Car screen tiles"), tr("Put the tiles in your order, hide the ones you don't use"),
            { startActivity(Intent(this, TilesActivity::class.java)) }, u.chevron()))
        if (Tiles.on(this, "x:continue") && Tiles.on(this, "x:streaming")) u.addRow(car, u.row(u.icon(res = app.layby.R.drawable.ms_clear), tr("Clear “Continue watching”"), null, {
            WatchStore.clear(this); toast(tr("Cleared"))
        }))
        list.addView(car)
        // Help
        val fun_ = u.card()
        // The cockpit runs on the car: here you only choose its look (the car shows it when it's open there).
        val cockpitOn = Tiles.on(this, "b:spaceship")
        if (cockpitOn) u.addRow(fun_, u.row(u.icon(res = app.layby.R.drawable.ms_rocket, bg = 0xFF5A1050.toInt()), tr("Cockpit look"),
            tr("%1\$s · speed, G-force, weather and more on the car screen. Tap to choose; open it on the car with the Cockpit tile.", CockpitLooks.chosenName(this)),
            { pickCockpit() }, u.chevron()))
        // F1 team radio: one row next to the cockpit look (only with an F1 look); the messages open in a list.
        if (cockpitOn && TeamRadio.f1Look(this)) {
            val m = TeamRadio.mode(this)
            u.addRow(fun_, u.row(u.icon(emoji = "🎧"), tr("F1 team radio"),
                when (m) { TeamRadio.AUTO -> tr("Messages now and then on the car. Tap here to send one."); TeamRadio.BUTTONS -> tr("Only the ones you send: tap here."); else -> tr("Off") },
                { if (TeamRadio.mode(this) != TeamRadio.OFF) pickTeamRadio() },
                u.pill(when (m) { TeamRadio.AUTO -> tr("Auto"); TeamRadio.BUTTONS -> tr("Buttons"); else -> tr("Off") }, PhoneUi.BLUE, filled = m != TeamRadio.OFF) {
                    TeamRadio.setMode(this, (m + 2) % 3); render() // Auto → Buttons → Off
                }))
        }
        if (Tiles.on(this, "b:games")) u.addRow(fun_, u.row(u.icon(res = app.layby.R.drawable.ms_games, bg = 0xFF1F3FA8.toInt()), tr("Games · phone as controller"),
            tr("Kart, card games and more, played with this phone. Parked only."),
            { startActivity(Intent(this, ControllerActivity::class.java)) }, u.chevron()))
        if (Tiles.on(this, "b:retro")) u.addRow(fun_, u.row(u.icon(res = app.layby.R.drawable.ic_handheld, bg = 0xFF4B2A8A.toInt()), tr("Retro console"),
            tr("Your own NES, Game Boy and GBA games."),
            { startActivity(Intent(this, RetroLibraryActivity::class.java)) }, u.chevron()))
        if (fun_.childCount > 0) { list.addView(u.section(tr("Just for fun"))); list.addView(fun_) }
        list.addView(u.section(tr("Help")))
        val help = u.card()
        u.addRow(help, u.row(u.icon(res = app.layby.R.drawable.ms_link, bg = PhoneUi.ACCENT), tr("Send links to the car"),
            tr("In any app, tap Share › Layby to open a video on the car"), null))
        u.addRow(help, u.row(u.icon(res = app.layby.R.drawable.ms_shield), tr("Help & settings"),
            tr("Premium, music, language, updates, help"), { startActivity(Intent(this, HelpActivity::class.java)) }, u.chevron()))
        list.addView(help)
        list.addView(u.note(tr("In the car, the picture is hidden while the car is moving; sound keeps playing.")))
    }

    /** Once, after the update that added statistics: say what's collected, with a way to turn it off. */
    private fun showStatsNoticeOnce() {
        if (Stats.noticeShown(this) || Sites.isFirstRun(this)) return
        AlertDialog.Builder(this)
            .setTitle(tr("Anonymous usage statistics"))
            .setMessage(tr("To see which features are used and fix what breaks, Layby now sends anonymous statistics: ") +
                tr("which features and built-in services are opened, how long it's used on the car, crashes, and the app, ") +
                tr("Android and phone version.\n\nNever sent: web addresses, what you watch, playlists, sign-ins, what you type, ") +
                tr("or your location. You can change this any time in Help & settings."))
            .setCancelable(false)
            .setPositiveButton("OK") { _, _ -> Stats.setNoticeShown(this); Stats.daily(this) }
            .setNegativeButton(tr("Turn off")) { _, _ -> Stats.setOn(this, false); Stats.setNoticeShown(this) }
            .setNeutralButton(tr("Details")) { _, _ -> openLink("https://github.com/macchinina/layby/blob/main/docs/PRIVACY.md"); }
            .show()
    }

    private fun openLink(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) } catch (e: Exception) { toast(tr("Open %1\$s in your browser", url)) }
    }

    /** Four sliders, applied live on the car while you move them. */
    private fun pickMargins() {
        val d = resources.displayMetrics.density
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding((20 * d).toInt(), (8 * d).toInt(), (20 * d).toInt(), 0) }
        val names = listOf(tr("Left"), tr("Top"), tr("Right"), tr("Bottom"))
        val now = Prefs.carMargins(this)
        names.forEachIndexed { i, n ->
            val label = android.widget.TextView(this).apply { textSize = 15f; text = "$n: ${now[i]}" }
            box.addView(label)
            box.addView(android.widget.SeekBar(this).apply {
                max = 160; progress = now[i]
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: android.widget.SeekBar, p: Int, user: Boolean) {
                        if (!user) return
                        label.text = "$n: $p"; Prefs.setCarMargin(this@MainActivity, i, p); CarController.refreshMargins()
                    }
                    override fun onStartTrackingTouch(sb: android.widget.SeekBar) {}
                    override fun onStopTrackingTouch(sb: android.widget.SeekBar) {}
                })
            })
        }
        android.app.AlertDialog.Builder(this).setTitle(tr("Car screen margins"))
            .setMessage(tr("Use this only if Android Auto's own buttons cover part of Layby. You can watch the car screen while you move the sliders."))
            .setView(box)
            .setPositiveButton(tr("Done")) { _, _ -> render() }
            .setNeutralButton(tr("Reset")) { _, _ -> (0..3).forEach { Prefs.setCarMargin(this, it, 0) }; CarController.refreshMargins(); render() }
            .show()
    }

    private fun openOnPhone(s: Site) {
        startActivity(
            Intent(this, PhoneWebActivity::class.java)
                .putExtra("url", s.url).putExtra("desktop", s.desktop).putExtra("name", s.name)
        )
    }

    private fun changeScale(delta: Float) {
        Prefs.setCarScale(this, Prefs.carScale(this) + delta)
        render()
    }

    private fun text(t: String, size: Float) = TextView(this).apply { text = t; textSize = size; setPadding(0, dp(4), 0, dp(4)) }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}

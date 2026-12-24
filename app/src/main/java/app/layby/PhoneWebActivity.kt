package app.layby

import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

/** Browser on the phone, used to sign in. Shares cookies with the car screen. */
class PhoneWebActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private var cookiesBefore = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = intent.getStringExtra("name") ?: APP_NAME
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val root = FrameLayout(this)
        web = WebView(this)
        WebSetup.configure(web, applicationContext)
        WebSetup.setDesktop(web, Sites.desktopFor(intent.getStringExtra("url") ?: "", intent.getBooleanExtra("desktop", false)))
        web.webViewClient = CarHubWebClient { finish() } // the web engine was ended: close rather than show a dead page
        web.webChromeClient = CarHubChromeClient(
            onShow = { v, _ -> root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) },
            onHide = { if (root.childCount > 1) root.removeViewAt(1) },
        )
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val page = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        page.addView(passwordTip, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        page.addView(root, android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(page)
        renderTip()

        cookiesBefore = SignIn.cookiesNow(intent.getStringExtra("url") ?: "")
        if (savedInstanceState == null) WebSetup.load(web, intent.getStringExtra("url") ?: "about:blank")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (web.canGoBack()) web.goBack() else finish() }
        })
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    override fun onResume() { super.onResume(); renderTip() } // back from Settings: the tip goes once Google fills passwords

    /**
     * When the phone's autofill service isn't Google, the passwords saved in Chrome / Google Password Manager aren't
     * offered here: say so, with a button to choose Google, and one to look the password up.
     */
    private val passwordTip by lazy { android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL } }
    private fun renderTip() {
        val box = passwordTip
        box.removeAllViews()
        if (Autofill.usesGoogle(this) || Autofill.tipHidden(this)) { box.visibility = android.view.View.GONE; return }
        box.visibility = android.view.View.VISIBLE
        val u = PhoneUi(this)
        box.setBackgroundColor(PhoneUi.CARD)
        box.setPadding(u.dp(14), u.dp(10), u.dp(14), u.dp(10))
        val who = Autofill.providerName(this)
        box.addView(u.text(tr("Your saved passwords"), 15f, bold = true))
        box.addView(u.text(if (who == null) tr("Android's autofill is off, so the passwords you saved in Chrome (Google Password Manager) aren't offered here.")
            else tr("Android fills passwords in apps from %1\$s, so the passwords you saved in Chrome (Google Password Manager) aren't offered here.", who), 13f, PhoneUi.MUTED))
        box.addView(u.text(tr("Choose Google as the autofill service and they appear above the keyboard. Passkeys only work in Chrome, so use your password here."), 13f, PhoneUi.MUTED)
            .apply { setPadding(0, u.dp(4), 0, u.dp(6)) })
        box.addView(android.widget.LinearLayout(this).apply {
            addView(u.pill(tr("Use Google"), PhoneUi.BLUE, filled = true) {
                if (!Autofill.openSettings(this@PhoneWebActivity)) android.widget.Toast.makeText(this@PhoneWebActivity,
                    tr("In Settings, search for \"Autofill service\" and choose Google."), android.widget.Toast.LENGTH_LONG).show()
            })
            addView(android.view.View(this@PhoneWebActivity), android.widget.LinearLayout.LayoutParams(u.dp(8), 1))
            addView(u.pill(tr("Look up a password"), PhoneUi.BLUE) { Autofill.openSavedPasswords(this@PhoneWebActivity) })
            addView(android.view.View(this@PhoneWebActivity), android.widget.LinearLayout.LayoutParams(u.dp(8), 1))
            addView(u.pill(tr("Hide"), PhoneUi.MUTED) { Autofill.hideTip(this@PhoneWebActivity); renderTip() })
        })
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
        if (isFinishing) intent.getStringExtra("url")?.let { SignIn.closed(this, it, web.url, cookiesBefore) }
        // Opened from the car's "Sign in on your phone": the car's page reloads with the new sign-in.
        if (isFinishing && intent.getBooleanExtra("fromCar", false)) CarController.ui?.let { ui -> ui.post { ui.reloadAfterPhoneSignIn() } }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}

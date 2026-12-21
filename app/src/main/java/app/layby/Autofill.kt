package app.layby

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.autofill.AutofillManager

/**
 * Passwords in Layby's sign-in browser. Android fills passwords in apps (Layby included) from one "autofill service".
 * The passwords and passkeys saved in Chrome live in Google Password Manager, so they are offered in Layby only when
 * Google is that service; many phones (Samsung Pass, for example) start with another one. Passkeys themselves can't
 * work in an app's built-in browser for other companies' websites: that's Android's rule, so here it's the password.
 */
object Autofill {
    private const val GOOGLE = "com.google.android.gms"

    /** The package of the phone's autofill service, or null when autofill is off or unknown. */
    fun provider(c: Context): String? {
        if (Build.VERSION.SDK_INT < 28) return null
        val am = c.getSystemService(AutofillManager::class.java) ?: return null
        if (!am.isEnabled) return null
        return am.autofillServiceComponentName?.packageName
    }

    fun usesGoogle(c: Context) = provider(c) == GOOGLE

    fun providerName(c: Context): String? = provider(c)?.let { p ->
        try { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(p, 0)).toString() } catch (_: Exception) { p }
    }

    /** Where the autofill service is chosen (Android 14+: "Passwords, passkeys & accounts"; older: the Settings search). */
    fun openSettings(c: Context): Boolean {
        val tries = buildList {
            if (Build.VERSION.SDK_INT >= 34) add(Intent("android.settings.CREDENTIAL_PROVIDER", Uri.parse("package:$GOOGLE")))
        }
        for (i in tries) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true } catch (_: Exception) {}
        try { c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        return false
    }

    /** Google Password Manager on the web, to look a password up and copy it. */
    fun openSavedPasswords(c: Context) = try {
        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://passwords.google.com/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Exception) { false }

    private const val HIDE = "autofill_tip_hidden"
    /** Hidden when dismissed, and below Android 9, where Android doesn't say which service fills passwords. */
    fun tipHidden(c: Context) = Build.VERSION.SDK_INT < 28 || Prefs.sp(c).getBoolean(HIDE, false)
    fun hideTip(c: Context) = Prefs.sp(c).edit().putBoolean(HIDE, true).apply()
}

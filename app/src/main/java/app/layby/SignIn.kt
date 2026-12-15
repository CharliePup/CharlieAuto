package app.layby

import android.content.Context
import android.webkit.CookieManager

/**
 * Whether you're signed in to a streaming service, shown beside it in Settings.
 * Only looks at the cookies the service itself keeps in Layby's browser: nothing is sent anywhere.
 */
object SignIn {
    enum class State { IN, OUT, UNKNOWN }

    // Cookies a service only sets once you're signed in (where we know them).
    private val known = mapOf(
        "netflix.com" to listOf("NetflixId", "SecureNetflixId"),
        "youtube.com" to listOf("LOGIN_INFO", "SAPISID", "__Secure-3PAPISID"),
        "primevideo.com" to listOf("at-main", "x-main", "at-acbde", "x-acbde"),
        "amazon.com" to listOf("at-main", "x-main"),
    )
    private val loginPage = Regex("(log-?in|sign-?in|sign_in|signup|/auth|accedi|account/access|/session)", RegexOption.IGNORE_CASE)

    private fun cookieNames(url: String): Set<String> = try {
        CookieManager.getInstance().getCookie(url).orEmpty().split(';').mapNotNull { it.substringBefore('=').trim().takeIf { n -> n.isNotEmpty() } }.toSet()
    } catch (_: Exception) { emptySet() }

    fun state(c: Context, s: Site): State {
        known[s.host]?.let { names -> return if (cookieNames(s.url).any { it in names }) State.IN else State.OUT }
        return when (Prefs.sp(c).getString("signin_" + s.host, null)) { "in" -> State.IN; "out" -> State.OUT; else -> State.UNKNOWN }
    }

    /** The sign-in page opened: how many cookies the service had before. */
    fun cookiesNow(url: String) = cookieNames(url).size

    /** The sign-in page closed: for services we have no cookie list for, judge from where you ended up. */
    fun closed(c: Context, url: String, lastPage: String?, cookiesBefore: Int) {
        val host = Site.baseHost(url); if (host.isEmpty() || host in known) return
        val now = cookieNames(url).size
        val v = when {
            lastPage != null && loginPage.containsMatchIn(lastPage) -> "out"          // left on the sign-in form
            now > cookiesBefore + 1 -> "in"                                          // the service set new cookies: signed in
            else -> return                                                           // nothing learned
        }
        Prefs.sp(c).edit().putString("signin_$host", v).apply()
    }
}

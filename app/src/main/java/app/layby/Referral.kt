package app.layby

import android.app.Activity
import android.content.Context
import android.content.Intent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Invite 2 friends, get Premium. Each phone has an invite code (LB-XXXXXX). A friend enters it once in Layby ›
 * Premium; it counts when Layby first opens on that friend's car screen. With 2 friends counted, Premium unlocks.
 * Only the anonymous phone fingerprint Premium already uses is sent (see PRIVACY.md), and only when someone uses
 * this page: opening the page, entering a friend's code, or the first car session after entering one.
 */
object Referral {
    private const val RPC = "https://lbxoiugztewxuozsrwda.supabase.co/rest/v1/rpc/"
    const val NEEDED = 2

    class Status(val code: String, val friends: Int, val used: Boolean)

    private fun call(fn: String, body: JSONObject): JSONObject? = try {
        val conn = URL(RPC + fn).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true
        conn.connectTimeout = 12000; conn.readTimeout = 12000
        conn.setRequestProperty("apikey", Premium.KEY)
        conn.setRequestProperty("Content-Type", "application/json")
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
        JSONObject(text)
    } catch (_: Exception) { null }

    /** The last known status, for showing the page before the server answers. */
    fun cached(c: Context): Status? {
        val sp = Prefs.sp(c)
        val code = sp.getString("ref_code", "") ?: ""
        return if (code.isBlank()) null else Status(code, sp.getInt("ref_friends", 0), sp.getBoolean("ref_used", false))
    }

    /** Asks the server for this phone's invite code and how many friends count. Unlocks Premium at [NEEDED]. */
    fun refresh(c: Context, done: (Status?) -> Unit) {
        val app = c.applicationContext
        Net.io.execute {
            val j = call("referral_status", JSONObject().put("p_device", Premium.device(app)))
            val s = if (j?.optBoolean("ok") == true) Status(j.optString("code"), j.optInt("friends"), j.optBoolean("used")) else null
            if (s != null) {
                val e = Prefs.sp(app).edit().putString("ref_code", s.code).putInt("ref_friends", s.friends).putBoolean("ref_used", s.used)
                if (j?.optBoolean("premium") == true) e.putBoolean("premium", true).putString("premium_via", "referral")
                e.apply()
            }
            Net.main.post { done(s) }
        }
    }

    /** Once a day at most: picks up friends that counted meanwhile, so Premium unlocks without opening the page. */
    fun refreshDaily(c: Context) {
        val sp = Prefs.sp(c)
        if (Premium.unlocked(c) || (sp.getString("ref_code", "") ?: "").isBlank()) return
        val now = System.currentTimeMillis()
        if (now - sp.getLong("ref_checked", 0) < 86_400_000L) return
        sp.edit().putLong("ref_checked", now).apply()
        refresh(c) {}
    }

    /** Uses a friend's invite code on this phone. [done] runs on the main thread with (ok, message). */
    fun use(c: Context, code: String, done: (Boolean, String) -> Unit) {
        val app = c.applicationContext
        Net.io.execute {
            val j = call("use_referral", JSONObject().put("p_code", code.trim()).put("p_device", Premium.device(app)))
            val r = when {
                j == null -> false to tr("Couldn't check the code. Check the connection and try again.")
                j.optBoolean("ok") -> {
                    Prefs.sp(app).edit().putBoolean("ref_used", true).putBoolean("ref_confirmed", false).apply()
                    true to tr("Thanks! It counts for your friend as soon as Layby opens on your car screen.")
                }
                j.optString("reason") == "own" -> false to tr("That's your own invite code: send it to a friend instead.")
                j.optString("reason") == "already" -> false to tr("This phone has already used an invite code.")
                else -> false to tr("That invite code isn't valid. Check it and try again.")
            }
            Net.main.post { done(r.first, r.second) }
        }
    }

    /** The car screen has shown: if this phone used a friend's code, it now counts for that friend (once). */
    fun confirmIfInvited(c: Context) {
        val sp = Prefs.sp(c)
        if (!sp.getBoolean("ref_used", false) || sp.getBoolean("ref_confirmed", false)) return
        val app = c.applicationContext
        Net.io.execute {
            val j = call("confirm_referral", JSONObject().put("p_device", Premium.device(app)))
            if (j?.optBoolean("ok") == true) Prefs.sp(app).edit().putBoolean("ref_confirmed", true).apply()
        }
    }

    fun share(a: Activity, code: String) {
        val text = tr("I use Layby to bring videos, music and games to the car screen (while parked). Get it free at %1\$s and enter my invite code %2\$s in Layby › Premium.",
            "https://github.com/macchinina/layby/releases/latest", code)
        try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), tr("Share"))) } catch (_: Exception) {}
    }
}

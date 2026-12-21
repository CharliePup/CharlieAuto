package app.layby.core

import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.layby.tr

/**
 * Every permission Layby can use, why, and how to ask for it (5.0 welcome steps and Settings › Permissions).
 * Each is asked one at a time with Android's own screen, only after a tap, and all of them are optional:
 * saying no never blocks anything else. Status is read fresh from Android every time, never remembered.
 */
object Permissions {
    enum class Status { GRANTED, NOT_SET, DENIED, NOT_NEEDED }

    /** [runtime]: Android's permission dialog. Otherwise [settings] opens the right Settings page. */
    class Perm(
        val id: String,
        val title: String,
        val why: String,
        val families: Set<Family>,
        val runtime: Array<String> = emptyArray(),
        val minSdk: Int = 0,
        val settings: ((Context) -> Intent)? = null,
        val special: ((Context) -> Boolean)? = null,
        val onCarOnly: Boolean = false,
        val evOnly: Boolean = false,
    )

    const val REQ = 4800
    private const val ASKED = "perm_asked_"
    private val ALL_FAMILIES = Family.entries.toSet()

    fun all(): List<Perm> = listOf(
        Perm("location", tr("Location"),
            tr("Tells parked from driving on cars that don't share their speed, and the local weather on the cockpits. Approximate is enough."),
            ALL_FAMILIES, arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)),
        Perm("car", tr("Car data"),
            tr("Speed, so video stops when you drive; battery or fuel and range for the cockpits and charging. Android Auto asks on the car screen."),
            ALL_FAMILIES, arrayOf("com.google.android.gms.permission.CAR_SPEED"), onCarOnly = true),
        Perm("videos", tr("Phone videos"),
            tr("Plays the videos saved on this phone on the car screen, parked."),
            setOf(Family.WATCH),
            arrayOf(if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_VIDEO else android.Manifest.permission.READ_EXTERNAL_STORAGE)),
        Perm("music", tr("Song playing"),
            tr("Shows the song your music app is playing, with its words. Android calls this notification access."),
            setOf(Family.LISTEN),
            settings = { Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
            special = { c -> app.layby.NowPlaying.hasAccess(c) }),
        Perm("alarms", tr("Recordings on time"),
            tr("Starts Live TV recordings at the exact minute you set."),
            setOf(Family.WATCH), minSdk = 31,
            settings = { c -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + c.packageName)) },
            special = { c -> Build.VERSION.SDK_INT < 31 || c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }),
    )

    /** The permissions that matter for what the user picked. Nothing picked = all of them. */
    fun relevant(picked: Set<Family>): List<Perm> = all().filter { p ->
        Build.VERSION.SDK_INT >= p.minSdk && (picked.isEmpty() || p.families.any { it in picked || it == Family.HOME })
    }

    fun status(c: Context, p: Perm): Status {
        if (Build.VERSION.SDK_INT < p.minSdk) return Status.NOT_NEEDED
        p.special?.let { return if (it(c)) Status.GRANTED else Status.NOT_SET }
        if (p.runtime.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) return Status.GRANTED
        val asked = c.getSharedPreferences("carhub", Context.MODE_PRIVATE).getBoolean(ASKED + p.id, false)
        return if (asked) Status.DENIED else Status.NOT_SET
    }

    /**
     * Asks for one permission. A runtime one Android won't show again (refused twice) opens Layby's App info instead,
     * where the user can still allow it. Returns false when there is nothing to ask here (the car asks).
     */
    fun ask(a: Activity, p: Perm): Boolean {
        if (p.onCarOnly) return false
        val sp = a.getSharedPreferences("carhub", Context.MODE_PRIVATE)
        p.settings?.let { i -> return try { a.startActivity(i(a)); true } catch (_: Exception) { appInfo(a) } }
        val asked = sp.getBoolean(ASKED + p.id, false)
        if (asked && p.runtime.none { a.shouldShowRequestPermissionRationale(it) }) return appInfo(a)
        sp.edit().putBoolean(ASKED + p.id, true).apply()
        a.requestPermissions(p.runtime, REQ)
        return true
    }

    private fun appInfo(a: Activity) = try {
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))); true
    } catch (_: Exception) { false }

    // ---------- notifications (their own step: sending them is not reading other apps' notifications) ----------

    fun notificationsAllowed(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun askNotifications(a: Activity) {
        if (Build.VERSION.SDK_INT < 33) return
        val sp = a.getSharedPreferences("carhub", Context.MODE_PRIVATE)
        if (sp.getBoolean(ASKED + "notifications", false) && !a.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
            try { a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName)) } catch (_: Exception) { appInfo(a) }
            return
        }
        sp.edit().putBoolean(ASKED + "notifications", true).apply()
        a.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQ + 1)
    }

    /** Notification kinds the user can switch off one by one (only kinds Layby really sends). */
    class Kind(val id: String, val title: String, val sub: String)
    fun kinds() = listOf(
        Kind("tv_health", tr("Live TV sources"), tr("When a playlist stops working or is about to expire")),
        Kind("updates", tr("New Layby versions"), tr("When an update is out")),
        Kind("pause", tr("Break timer"), tr("When the break you set is over")),
        Kind("charging", tr("Charging"), tr("When the battery reaches your target (only if the car shares its battery level)")),
    )
    fun kindOn(c: Context, id: String) = c.getSharedPreferences("carhub", Context.MODE_PRIVATE).getBoolean("notify_$id", true)
    fun setKind(c: Context, id: String, on: Boolean) = c.getSharedPreferences("carhub", Context.MODE_PRIVATE).edit().putBoolean("notify_$id", on).apply()

    // ---------- what the user picked in the welcome steps ----------

    private const val PICKED = "experiences"
    fun picked(c: Context): Set<Family> = c.getSharedPreferences("carhub", Context.MODE_PRIVATE).getStringSet(PICKED, null)
        ?.mapNotNull { n -> Family.entries.firstOrNull { it.name == n } }?.toSet() ?: setOf(Family.LISTEN)
    fun setPicked(c: Context, f: Set<Family>) = c.getSharedPreferences("carhub", Context.MODE_PRIVATE).edit().putStringSet(PICKED, f.map { it.name }.toSet()).apply()
}

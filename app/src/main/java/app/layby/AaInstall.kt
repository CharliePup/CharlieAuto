package app.layby

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/**
 * "Fix for Android Auto": installs Layby over itself through Android's own installer screen, asking it to record
 * Google Play as the installer — Android Auto only lists apps that look like they came from Play. The same official
 * APK (this one, or the newest release from GitHub), same signature: settings and games are kept.
 * It's a standard install request with documented extras; newer Android versions may ignore the "installer" part,
 * in which case the Setup check still says so and the other installers (AA Enabler, UnknownAuto…) remain.
 */
object AaInstall {
    private const val PLAY = "com.android.vending"

    /** [isFix]: false for a plain update (the update banner), which must not count as a fix attempt. */
    fun start(a: Activity, isFix: Boolean = true) {
        // Android asks once to allow Layby to install apps (only Layby itself, here).
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            // Remember what was asked: when the user comes back with the permission on, it carries on by itself.
            a.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("aa_pending", if (isFix) "fix" else "update").apply()
            Toast.makeText(a, tr("Allow Layby to install apps, then come back: it carries on by itself"), Toast.LENGTH_LONG).show()
            try { a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.packageName))) } catch (_: Exception) {}
            return
        }
        Toast.makeText(a, tr("Preparing Layby…"), Toast.LENGTH_SHORT).show()
        Net.io.execute {
            val f = try { newest(a) ?: own(a) } catch (e: Exception) { null }
            a.runOnUiThread {
                if (f == null) { Toast.makeText(a, tr("Couldn't prepare the install. Try again."), Toast.LENGTH_LONG).show(); return@runOnUiThread }
                install(a, f, isFix)
            }
        }
    }

    /** Back from Android's "install unknown apps" screen: continue the fix or update that asked for it, once. */
    fun resumePending(a: Activity) {
        val sp = a.getSharedPreferences("ui", Context.MODE_PRIVATE)
        val what = sp.getString("aa_pending", null) ?: return
        sp.edit().remove("aa_pending").apply()
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) return // the user said no
        start(a, isFix = what == "fix")
    }

    /** After a fix that worked: one card pointing to the last step in Android Auto, until the user taps Done. */
    fun nextStepPending(c: Context) = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("aa_next_step", false)
    fun nextStepDone(c: Context) = c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("aa_next_step", false).apply()

    private fun dir(a: Activity) = File(a.cacheDir, "apk").apply { mkdirs(); listFiles()?.forEach { it.delete() } }

    /** The newest release from GitHub when it's newer than this one (stable, or beta if betas are on). */
    private fun newest(a: Activity): File? {
        val r = Updates.fetch(a.applicationContext) ?: return null
        if (!r.apkUrl.endsWith(".apk")) return null
        val out = File(dir(a), "layby.apk")
        Net.open(r.apkUrl).run { inputStream.use { i -> out.outputStream().use { o -> i.copyTo(o) } }; disconnect() }
        return out.takeIf { it.length() > 1_000_000 }
    }

    /** This same version, reinstalled (only to change who's recorded as the installer). */
    private fun own(a: Activity): File? {
        val src = File(a.applicationInfo.sourceDir)
        if (!a.applicationInfo.splitSourceDirs.isNullOrEmpty()) return null // installed in parts (not from GitHub)
        val out = File(dir(a), "layby.apk"); src.copyTo(out, overwrite = true); return out
    }

    private fun install(a: Activity, f: File, isFix: Boolean) {
        val uri = FileProvider.getUriForFile(a, a.packageName + ".files", f)
        @Suppress("DEPRECATION")
        // Same request as AAAI (which works on phones where ours didn't): the APK type set, no new task, and
        // started for a result, so the installer knows Layby asked and keeps the "installed by" we pass.
        val i = Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            .putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, PLAY)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
        // A fix attempt is recorded only now, right before Android's installer opens (not when preparing failed).
        val sp = a.getSharedPreferences("ui", Context.MODE_PRIVATE)
        if (isFix) {
            sp.edit().putLong("aa_fix_at", System.currentTimeMillis()).apply()
            Stats.track(a, "aa_fix_start", mapOf("installer" to installerKind(a)))
        }
        try { a.startActivityForResult(i, 4711) } catch (e: Exception) {
            if (isFix) sp.edit().remove("aa_fix_at").apply()
            Toast.makeText(a, tr("Couldn't prepare the install. Try again."), Toast.LENGTH_LONG).show()
        }
    }

    const val AAAI = "https://github.com/pablosguajardo/AAAI"

    /** Which kind of app installed Layby, for the statistics: the installer's package name (an app, not a person). */
    private fun installerKind(c: Context) = installerKindOf(Diagnostics.installer(c))

    /** The kind only, never the package name: a rare installer could point to a person or company. */
    internal fun installerKindOf(p: String?): String = when {
        p == null -> "unknown"
        p == PLAY -> "google_play"
        p.contains("packageinstaller") -> "phone_installer"
        else -> "other"
    }

    /** Pure rule behind [completedAttempt]: started on this install, and Layby reinstalled within 30 minutes. */
    internal fun isCompletedAttempt(firstInstall: Long, lastUpdate: Long, at: Long): Boolean =
        at > 0L && firstInstall < at && lastUpdate > at && lastUpdate - at < 30 * 60_000L

    /** A fix attempt this install made, which Layby's reinstall within 30 minutes completed; 0 if none. */
    private fun completedAttempt(c: Context): Long {
        val at = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getLong("aa_fix_at", 0L)
        if (at <= 0L) return 0L
        val info = try { c.packageManager.getPackageInfo(c.packageName, 0) } catch (e: Exception) { return 0L }
        return if (isCompletedAttempt(info.firstInstallTime, info.lastUpdateTime, at)) at else 0L
    }

    /**
     * Once after a fix: did Android record Layby as installed by Google Play? Anonymous statistics only (shows
     * on which phones the fix works). Called when Layby opens on the phone.
     */
    fun reportResult(c: Context) {
        val sp = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
        val at = completedAttempt(c)
        if (at == 0L || sp.getLong("aa_fix_reported", 0L) == at) return
        sp.edit().putLong("aa_fix_reported", at).apply()
        if (Diagnostics.installerLooksOk(Diagnostics.installer(c))) sp.edit().putBoolean("aa_next_step", true).apply()
        Stats.track(c, "aa_fix_result", mapOf("ok" to Diagnostics.installerLooksOk(Diagnostics.installer(c)), "installer" to installerKind(c)))
    }

    /** True when the fix ran but Android kept the old installer (some phones ignore the request). */
    fun triedAndFailed(c: Context): Boolean =
        // Only a fix started on THIS installation and followed by Layby's reinstall within 30 minutes: not a
        // backup, a cancelled or failed attempt, or a later ordinary update.
        completedAttempt(c) != 0L


    /** Opens Android Auto's own settings (where Version → Developer settings → Unknown sources lives). */
    /** Brands where Android's own installer is known (2 = confirmed by users) or suspected (1) to ignore "Fix now". */
    fun brandRisk(): Int {
        val b = setOf(Build.MANUFACTURER.lowercase(), Build.BRAND.lowercase())
        return when {
            b.any { it in setOf("xiaomi", "redmi", "poco", "oppo") } -> 2
            b.any { it in setOf("realme", "oneplus", "honor") } -> 1
            else -> 0
        }
    }
    fun brandName(): String = when (val b = Build.BRAND.lowercase()) {
        "oppo", "poco" -> b.uppercase()
        "oneplus" -> "OnePlus"
        else -> Build.BRAND.replaceFirstChar { it.uppercase() }
    }

    const val PLATFORM_TOOLS = "https://developer.android.com/tools/releases/platform-tools"
    const val ADB_COMMAND = "adb install -i com.android.vending Layby.apk"

    /** Step-by-step: install Layby from a computer with adb, which sets Google Play as the installer on any phone. */
    fun showComputerGuide(a: Activity) {
        val steps = tr("1. On the phone: Settings › About phone, tap \"Build number\" 7 times (on OPPO it's in About phone › Version; on Xiaomi tap \"OS version\").") + "\n\n" +
            tr("2. Settings › System › Developer options: turn on \"USB debugging\" (on Xiaomi also \"Install via USB\").") + "\n\n" +
            tr("3. On the computer: download Android's \"SDK Platform-Tools\", unzip it, and put Layby.apk (from GitHub Releases) in the same folder.") + "\n\n" +
            tr("4. Connect the phone with a cable and allow USB debugging on the phone.") + "\n\n" +
            tr("5. Uninstall Layby from the phone (its settings will need setting again).") + "\n\n" +
            tr("6. In a terminal in that folder, run this (on Mac and Linux start with ./adb):") + "\n" + ADB_COMMAND + "\n\n" +
            tr("7. Open Android Auto's settings › Customize launcher and tick Layby. Later updates install from Layby as usual.")
        val d = android.app.AlertDialog.Builder(a).setTitle(tr("Install from a computer")).setMessage(steps)
            .setPositiveButton(tr("Close"), null)
            .setNeutralButton(tr("Copy command")) { _, _ ->
                try {
                    (a.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                        .setPrimaryClip(android.content.ClipData.newPlainText("adb", ADB_COMMAND))
                    Toast.makeText(a, tr("Copied"), Toast.LENGTH_SHORT).show()
                } catch (_: Exception) {}
            }
            .setNegativeButton(tr("Platform-Tools")) { _, _ ->
                try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PLATFORM_TOOLS))) } catch (_: Exception) {}
            }.show()
        try { d.findViewById<android.widget.TextView>(android.R.id.message)?.setTextIsSelectable(true) } catch (_: Exception) {}
    }

    fun openAndroidAuto(a: Activity) {
        val pm = a.packageManager
        // Android Auto's own settings (the screen with "Customize launcher"). It has no launcher icon on Android 10+,
        // so getLaunchIntentForPackage is null there; the system Settings entry uses this action instead.
        val ia = Intent("com.android.settings.action.IA_SETTINGS").setPackage(SetupCheck.AA)
        val i = ia.takeIf { it.resolveActivity(pm) != null }
            ?: pm.getLaunchIntentForPackage(SetupCheck.AA)
            ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + SetupCheck.AA))
        try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {
            Toast.makeText(a, tr("Android Auto isn't installed"), Toast.LENGTH_LONG).show()
        }
    }
}

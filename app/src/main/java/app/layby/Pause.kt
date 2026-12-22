package app.layby

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import app.layby.core.BreakTimer
import app.layby.core.CarKind
import app.layby.core.Charging
import app.layby.core.Permissions
import app.layby.core.Playback

/**
 * The break (5.0): a timer the user sets on the car or the phone, a notification on the phone when it's over,
 * and in EV mode the charging card from the car's own battery readings.
 */
object Pause {
    private const val ENDS = "pause_ends_at"
    const val CAPACITY = "ev_capacity_kwh"
    const val TARGET = "ev_target"
    const val PRICE = "ev_price_kwh"
    private const val CH = "pause"

    // ---------- timer (wall clock, so it survives the app being closed) ----------

    fun endsAt(c: Context) = Prefs.sp(c).getLong(ENDS, 0L)
    fun running(c: Context) = BreakTimer.running(endsAt(c), System.currentTimeMillis())
    fun remainingMs(c: Context) = BreakTimer.remainingMs(endsAt(c), System.currentTimeMillis())

    /** On app start: an alarm lost to a reboot is set again; a break that ended meanwhile is closed. */
    fun restore(c: Context) {
        val at = endsAt(c); if (at <= 0) return
        if (at <= System.currentTimeMillis()) over(c, notify = System.currentTimeMillis() - at < 30 * 60_000L) else alarm(c, at)
    }

    fun start(c: Context, minutes: Int) = set(c, System.currentTimeMillis() + minutes * 60_000L)
    fun extend(c: Context) = set(c, BreakTimer.extend(endsAt(c), System.currentTimeMillis()))
    fun stop(c: Context) { Prefs.sp(c).edit().remove(ENDS).apply(); alarm(c, 0L); Ambience.stop() }

    private fun set(c: Context, at: Long) {
        Prefs.sp(c).edit().putLong(ENDS, at).apply()
        alarm(c, at)
        Stats.track(c, "feature_open", mapOf("feature" to "break_timer"))
    }

    private fun alarm(c: Context, at: Long) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(c, 51, Intent(c, PauseAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (at <= 0) return
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) // without exact alarms: a minute or so late
        } catch (_: SecurityException) { am.set(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    internal fun over(c: Context, notify: Boolean = true) {
        if (endsAt(c) == 0L) return
        Prefs.sp(c).edit().remove(ENDS).apply()
        Ambience.stop()
        CarController.ui?.let { u -> u.post { u.pauseOver() } }
        if (notify && Permissions.kindOn(c, "pause")) notify(c, 52, tr("Your break is over"), tr("Time to get going. Drive safely."))
    }

    private fun notify(c: Context, id: Int, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, tr("Break and charging"), NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(c, id, Intent(c, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ms_timer).setContentTitle(title).setContentText(text)
            .setContentIntent(pi).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build()
        try { nm.notify(id, n) } catch (_: SecurityException) {}
    }

    // ---------- charging (EV mode) ----------

    fun kind(c: Context) = CarKind.from(Prefs.sp(c).getString(CarKind.PREF, null))
    fun target(c: Context) = Prefs.sp(c).getInt(TARGET, Charging.TARGET_DEFAULT)
    fun capacity(c: Context) = Prefs.sp(c).getFloat(CAPACITY, 0f).takeIf { it > 0f }
    fun price(c: Context) = Prefs.sp(c).getFloat(PRICE, 0f).takeIf { it > 0f }

    val session = Charging.Session()
    /** From the car (EvStatus) where it shares it: is the cable in. Null = unknown. */
    @Volatile var plugged: Boolean? = null
    private var lastPercent: Float? = null
    private var notifiedThisStop = false

    /** Every battery reading from the car (main thread). */
    fun battery(c: Context, percent: Float) {
        val now = SystemClock.elapsedRealtime()
        val prev = lastPercent
        if (prev != null && percent < prev - 0.5f) { session.clear(); notifiedThisStop = false } // driving again, or a new stop
        lastPercent = percent
        session.add(now, percent)
        if (!kind(c).charging || notifiedThisStop) return
        if (Charging.reached(prev, percent, target(c)) && plugged != false && !CarController.isDriving) {
            notifiedThisStop = true
            if (Permissions.kindOn(c, "charging")) notify(c, 53, tr("Battery at %1\$s%%", percent.toInt().toString()), tr("Your charging target is reached."))
        }
    }

    fun card(c: Context) = Charging.card(session, CarController.rangeMeters, SystemClock.elapsedRealtime(), target(c), capacity(c), price(c))

    /** The car disconnected: its readings must not show for the next car. */
    fun carGone() { session.clear(); plugged = null; lastPercent = null; notifiedThisStop = false }

    /** Podcasts and songs that fit the time left, for the break screen. Runs on Net.io. */
    fun fits(c: Context, remainingMin: Int): List<Pair<BreakTimer.Fit, Listen.Item>> = try {
        val dao = app.layby.core.db.LaybyDb.get(c).podcasts()
        val feeds = HashMap<String, app.layby.core.db.Feed?>()
        val pods = dao.latest(40).map { e -> Podcasts.asItem(e, feeds.getOrPut(e.feedId) { dao.feed(e.feedId) }) to ((e.durationMs ?: 0L) - e.positionMs) }
        val all = pods.filter { it.second > 0 }.map { (it, left) -> BreakTimer.Fit(it.id, it.title, (left / 60_000).toInt()) to it }
        val picked = BreakTimer.fits(all.map { it.first }, remainingMin).map { it.id }
        picked.mapNotNull { id -> all.firstOrNull { it.first.id == id } }
    } catch (_: Exception) { emptyList() }
}

/** Fires when the break is over, also with Layby closed. */
class PauseAlarm : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Pause.over(c.applicationContext)
}

/** Original ambience loops (assets/ambience, made by tools/ambience): rain, waves, forest. Plays under other sound. */
object Ambience {
    init { Playback.register("ambience") { stop() } }
    val SOUNDS = listOf("rain", "waves", "forest")
    private var player: android.media.MediaPlayer? = null
    private var focus: android.media.AudioFocusRequest? = null
    private var am: android.media.AudioManager? = null
    var current: String? = null; private set

    fun name(id: String) = when (id) { "rain" -> tr("Rain"); "waves" -> tr("Waves"); else -> tr("Forest") }

    /** Takes the sound like any player (so Layby's radio or podcast pauses, and a call or a nav prompt stops or lowers it). */
    fun play(c: Context, id: String) {
        stop()
        val app = c.applicationContext
        val attrs = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA)
            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val m = app.getSystemService(android.media.AudioManager::class.java) ?: return
        val f = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener { ch ->
                when (ch) {
                    android.media.AudioManager.AUDIOFOCUS_LOSS -> stop()
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> try { player?.pause() } catch (_: Exception) {}
                    android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> try { player?.setVolume(0.15f, 0.15f) } catch (_: Exception) {}
                    android.media.AudioManager.AUDIOFOCUS_GAIN -> try { player?.setVolume(0.55f, 0.55f); player?.start() } catch (_: Exception) {}
                }
            }.build()
        if (m.requestAudioFocus(f) != android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        focus = f; am = m
        Playback.claim("ambience")
        try {
            val fd = app.assets.openFd("ambience/$id.ogg")
            player = android.media.MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length); fd.close()
                isLooping = true; setVolume(0.55f, 0.55f)
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
            current = id
        } catch (_: Exception) { stop() }
    }

    fun toggle(c: Context, id: String) { if (current == id) stop() else play(c, id) }

    fun stop() {
        try { player?.release() } catch (_: Exception) {}
        player = null; current = null
        focus?.let { f -> try { am?.abandonAudioFocusRequest(f) } catch (_: Exception) {} }
        focus = null
    }
}

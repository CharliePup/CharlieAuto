package app.layby.core

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * One sound at a time (5.0). Whatever starts playing claims the sound; everyone else who registered is paused.
 * Each claim bumps a generation number, so late callbacks (a sleep timer, a retry) can tell their moment has passed.
 */
object Playback {
    private val pausers = LinkedHashMap<String, () -> Unit>()
    @Volatile var owner: String? = null; private set
    @Volatile var generation = 0L; private set

    /** [pause] stops [owner]'s sound when someone else claims it. Registering again replaces it. */
    @Synchronized fun register(owner: String, pause: () -> Unit) { pausers[owner] = pause }
    @Synchronized fun unregister(owner: String) { pausers.remove(owner); if (this.owner == owner) this.owner = null }

    /** [who] is about to play: everyone else stops. Returns the new generation. */
    fun claim(who: String): Long {
        val others: List<() -> Unit>
        synchronized(this) {
            owner = who; generation++
            others = pausers.filterKeys { it != who }.values.toList()
        }
        others.forEach { try { it() } catch (_: Exception) {} }
        return generation
    }

    /** Pauses whoever holds the sound (sleep timer, car disconnect). */
    fun pauseCurrent() {
        val p = synchronized(this) { owner?.let { pausers[it] } } ?: return
        try { p() } catch (_: Exception) {}
    }

    /** Pure core of the rule, for tests: who gets paused when [who] claims. */
    fun pausedBy(who: String, registered: Collection<String>): List<String> = registered.filter { it != who }
}

/**
 * Sleep timer: pauses the sound after 15, 30, 45 or 60 minutes. Tied to the player that had the sound when it was set
 * (radio, podcasts…): changing station or resuming keeps it; if another player starts, the timer is dropped rather
 * than stopping the new sound by surprise.
 */
object SleepTimer {
    val CHOICES = listOf(0, 15, 30, 45, 60)
    private val handler = Handler(Looper.getMainLooper())
    private var deadline = 0L
    private var who: String? = null
    var minutes = 0; private set
    private val fire = Runnable { if (holds(Playback.owner)) Playback.pauseCurrent(); clear() }

    fun set(min: Int) {
        handler.removeCallbacks(fire)
        minutes = min
        if (min <= 0) { clear(); return }
        who = Playback.owner
        deadline = SystemClock.elapsedRealtime() + min * 60_000L
        handler.postAtTime(fire, SystemClock.uptimeMillis() + min * 60_000L)
    }

    /** The next choice after the current one: Off → 15 → 30 → 45 → 60 → Off. */
    fun next(current: Int): Int = CHOICES[(CHOICES.indexOf(current).coerceAtLeast(0) + 1) % CHOICES.size]

    /** Minutes left, rounded up; 0 when off or no longer valid. */
    fun minutesLeft(): Int {
        if (minutes == 0 || !holds(Playback.owner)) return 0
        val ms = deadline - SystemClock.elapsedRealtime()
        return if (ms <= 0) 0 else ((ms + 59_999) / 60_000).toInt()
    }

    fun clear() { handler.removeCallbacks(fire); minutes = 0; deadline = 0; who = null }

    /** Still the same player as when the timer was set (pure, for tests). */
    internal fun holds(owner: String?) = who != null && who == owner
    internal fun setOwnerForTest(o: String?) { who = o }
}

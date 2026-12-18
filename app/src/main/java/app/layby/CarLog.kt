package app.layby

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short diary of what happened on the car screen (surface, picture, errors), kept on the phone only and
 * shown in "Send full configuration". Made to find black car screens: no web addresses or titles in it.
 */
object CarLog {
    private const val KEY = "car_log"
    @Volatile private var app: Context? = null

    @Synchronized // the car screen and background work both write: one at a time, so no line is lost
    fun add(c: Context?, line: String) {
        val ctx = (c ?: app)?.applicationContext ?: return
        app = ctx
        val t = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sp = ctx.getSharedPreferences("carlog", Context.MODE_PRIVATE)
        val lines = (sp.getString(KEY, "") ?: "").split('\n').filter { it.isNotBlank() }.takeLast(59) + "$t $line"
        sp.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    /**
     * After Live TV's player closes, the next taps on the car screen go into the diary for a short while (where
     * they landed and whether anything took them), to find why some cars stop answering touches after "back".
     * Only in this diary, which stays on the phone until the user sends it.
     */
    @Volatile private var tapsUntil = 0L
    @Volatile private var tapsLeft = 0
    fun watchTaps(ms: Long = 20_000, max: Int = 8) { tapsUntil = android.os.SystemClock.uptimeMillis() + ms; tapsLeft = max }
    fun watchingTaps(): Boolean = tapsLeft > 0 && android.os.SystemClock.uptimeMillis() < tapsUntil
    fun tap(c: Context?, line: String) { if (watchingTaps()) { tapsLeft--; add(c, line) } }

    private val reported = HashSet<String>()

    fun error(c: Context?, where: String, e: Throwable) {
        val cause = generateSequence(e) { it.cause }.take(4).joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message ?: ""}".take(300) }
        val at = e.stackTrace.take(6).joinToString(" | ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        add(c, "ERROR $where: $cause @ $at")
        report(c ?: app, where, e)
    }

    /**
     * Anonymous statistics (if on): an error Layby caught on the car screen, with the same cleaned details as a
     * crash (see PRIVACY.md). Once per place and error type while Layby runs, so a repeating error doesn't flood.
     */
    private fun report(c: Context?, where: String, e: Throwable) {
        val ctx = c ?: return
        val key = where.substringBefore(' ') + "|" + e.javaClass.name
        synchronized(reported) { if (!reported.add(key)) return }
        val root = generateSequence(e) { it.cause }.last()
        try {
            val props = mapOf(
                "where" to where.take(60),
                "error" to e.javaClass.name.take(120),
                "message" to e.message?.let(CrashLog::scrub),
                "cause" to root.takeIf { it !== e }?.javaClass?.name?.take(120),
                "cause_message" to root.takeIf { it !== e }?.message?.let(CrashLog::scrub),
                "stack" to e.stackTrace.take(6).joinToString("\n") { "${it.className}.${it.methodName}(${it.fileName}:${it.lineNumber})" }.take(900),
            )
            Stats.track(ctx, "car_error", props)
            Stats.track(ctx, "\$exception", CrashLog.exceptionProps(props, handled = true)) // the same, for PostHog's Error tracking
        } catch (_: Throwable) {}
    }

    fun text(c: Context): String = c.getSharedPreferences("carlog", Context.MODE_PRIVATE).getString(KEY, "")?.ifBlank { "empty" } ?: "empty"
}

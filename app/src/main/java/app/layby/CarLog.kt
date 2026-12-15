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

    fun add(c: Context?, line: String) {
        val ctx = (c ?: app)?.applicationContext ?: return
        app = ctx
        val t = SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date())
        val sp = ctx.getSharedPreferences("carlog", Context.MODE_PRIVATE)
        val lines = (sp.getString(KEY, "") ?: "").split('\n').filter { it.isNotBlank() }.takeLast(59) + "$t $line"
        sp.edit().putString(KEY, lines.joinToString("\n")).apply()
    }

    fun error(c: Context?, where: String, e: Throwable) {
        val cause = generateSequence(e) { it.cause }.take(4).joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message ?: ""}".take(300) }
        val at = e.stackTrace.take(6).joinToString(" | ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
        add(c, "ERROR $where: $cause @ $at")
    }

    fun text(c: Context): String = c.getSharedPreferences("carlog", Context.MODE_PRIVATE).getString(KEY, "")?.ifBlank { "empty" } ?: "empty"
}

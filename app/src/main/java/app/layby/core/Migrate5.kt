package app.layby.core

import android.content.SharedPreferences

/**
 * Moving a 4.x install to 5.0. Nothing is deleted or overwritten: the 4.x settings stay where they are and 5.0
 * reads them. Running it twice, or after a crash half way, gives the same result.
 */
object Migrate5 {
    const val SCHEMA = "schema"
    const val VERSION = 5
    const val WHATS_NEW = "whats_new_5"
    private const val WELCOME_DONE = "welcome_done"

    /** The keys to add, given what is saved now. Pure, for tests. */
    fun plan(saved: Map<String, *>): Map<String, Any> {
        if ((saved[SCHEMA] as? Int ?: 0) >= VERSION) return emptyMap()
        val out = LinkedHashMap<String, Any>()
        // Anything saved already = someone who used 4.x: no welcome steps again, one "what's new" card instead.
        val existing = saved.keys.any { it != SCHEMA }
        if (existing) {
            if (saved[WELCOME_DONE] != true) out[WELCOME_DONE] = true
            if (WHATS_NEW !in saved) out[WHATS_NEW] = true
        }
        if (CarKind.PREF !in saved) out[CarKind.PREF] = CarKind.UNSET.id
        out[SCHEMA] = VERSION // last, so an interrupted run is simply repeated
        return out
    }

    fun run(sp: SharedPreferences) {
        val add = plan(sp.all)
        if (add.isEmpty()) return
        val e = sp.edit()
        add.forEach { (k, v) ->
            when (v) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is String -> e.putString(k, v)
            }
        }
        e.commit()
    }
}

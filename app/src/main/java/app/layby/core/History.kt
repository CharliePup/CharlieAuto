package app.layby.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * What you played, across radio and books (more sources in 5.0 beta2), newest first. Only on the phone, never sent
 * anywhere; can be switched off and cleared. Live radio keeps no position.
 */
object History {
    data class Entry(val type: String, val id: String, val title: String, val at: Long)
    private const val KEY = "history_v5"
    private const val OFF = "history_off"
    const val MAX = 100

    private fun sp(c: Context) = c.getSharedPreferences("carhub", Context.MODE_PRIVATE)
    fun isOn(c: Context) = !sp(c).getBoolean(OFF, false)
    fun setOn(c: Context, on: Boolean) { sp(c).edit().putBoolean(OFF, !on).apply(); if (!on) clear(c) }

    fun all(c: Context): List<Entry> = try {
        val a = JSONArray(sp(c).getString(KEY, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Entry(it.optString("t"), it.optString("i"), it.optString("n"), it.optLong("a")) }
    } catch (_: Exception) { emptyList() }

    fun add(c: Context, type: String, id: String, title: String, now: Long = System.currentTimeMillis()) {
        if (!isOn(c) || id.isBlank()) return
        val list = merge(all(c), Entry(type, id, title, now))
        val a = JSONArray(); list.forEach { a.put(JSONObject().put("t", it.type).put("i", it.id).put("n", it.title).put("a", it.at)) }
        sp(c).edit().putString(KEY, a.toString()).apply()
    }

    fun clear(c: Context, type: String? = null) {
        if (type == null) { sp(c).edit().remove(KEY).apply(); return }
        val keep = all(c).filter { it.type != type }
        val a = JSONArray(); keep.forEach { a.put(JSONObject().put("t", it.type).put("i", it.id).put("n", it.title).put("a", it.at)) }
        sp(c).edit().putString(KEY, a.toString()).apply()
    }

    /** Pure, for tests: the newest on top, one entry per item, at most [MAX]. */
    fun merge(list: List<Entry>, e: Entry): List<Entry> = (listOf(e) + list.filterNot { it.type == e.type && it.id == e.id }).take(MAX)
}

package app.layby

import android.content.Context

/**
 * The order of the tiles on the car's home screen (Live TV, Spotify, Books, PS Remote Play, Screensaver,
 * your streaming services and your phone apps), and which built-in ones are hidden.
 * New tiles go at the end until you move them.
 */
object Tiles {
    private const val ORDER = "tile_order"
    private const val HIDDEN = "tile_hidden"

    class Tile(val key: String, val label: String, val builtIn: Boolean)

    private val BUILT_IN = listOf(
        "b:tv" to "Live TV", "b:spotify" to "Spotify · Lyrics", "b:books" to "Books",
        "b:remoteplay" to "Phone screen", "b:saver" to "Screensaver", "b:videos" to "Phone videos", "b:spaceship" to "Spaceship mode", "b:games" to "Games", "b:retro" to "Retro console", "b:media" to "My media",
    )

    /** Every tile that could be on the car, in your order. */
    fun all(c: Context): List<Tile> {
        val tiles = BUILT_IN.map { Tile(it.first, it.second, true) } +
            Sites.load(c).map { Tile("s:" + it.url, it.name, false) } +
            PhoneApps.chosenApps(c).map { Tile("a:" + it.pkg, it.label, false) }
        val order = Prefs.sp(c).getString(ORDER, "")!!.split('\n').filter { it.isNotBlank() }
        return tiles.sortedBy { t -> order.indexOf(t.key).let { if (it < 0) 1000 + tiles.indexOf(t) else it } }
    }

    fun hidden(c: Context): Set<String> = Prefs.sp(c).getStringSet(HIDDEN, emptySet())!!.toSet()

    fun setHidden(c: Context, key: String, hide: Boolean) {
        val s = hidden(c).toMutableSet(); if (hide) s += key else s -= key
        Prefs.sp(c).edit().putStringSet(HIDDEN, s).apply()
    }

    /** The tiles to show on the car, in order: hidden ones and those of a section turned off are left out. */
    fun visible(c: Context): List<Tile> { val h = hidden(c); return all(c).filter { on(h, it.key) } }

    // ---------- sections (4.0): whole parts of Layby, each with its own switch ----------
    // A built-in section is its tile ("b:tv"); the others have an "x:" key. Both are kept in the hidden set,
    // so tiles hidden before 4.0 come back as sections turned off. Turning one off keeps its data.

    class Section(val key: String, val label: String, val note: String)

    val SECTIONS = listOf(
        Section("b:tv", "Live TV", "IPTV: your playlists, the guide and recordings"),
        Section("x:streaming", "Streaming services", "Your services' websites and Find a film or series"),
        Section("x:continue", "Continue watching", "The row of what you were watching"),
        Section("b:media", "My media", "Plex, Jellyfin, Emby and Kodi"),
        Section("b:spotify", "Music · lyrics", "The song playing, with its words and video"),
        Section("b:videos", "Phone videos", "The videos saved on this phone"),
        Section("b:books", "Books", "Free audiobooks, with the book's text"),
        Section("b:games", "Games", "Kart, card games and the other games"),
        Section("b:retro", "Retro console", "Your own NES, Game Boy and GBA games"),
        Section("b:spaceship", "Cockpit", "Spaceship mode and the drive view"),
        Section("b:saver", "Screensaver", "Aerial videos while you wait"),
        Section("x:phone", "Phone apps and screen", "Your phone's apps and the whole phone screen on the car"),
        Section("x:sport", "Sport", "Your teams' next games on the car's home"),
    )

    /** The section a tile belongs to, when it isn't a section itself. */
    private fun group(key: String) = when {
        key.startsWith("s:") -> "x:streaming"
        key.startsWith("a:") || key == "b:remoteplay" -> "x:phone"
        else -> null
    }

    internal fun on(h: Set<String>, key: String) = key !in h && group(key).let { it == null || it !in h }

    /** Is this tile or section on? Takes a tile key ("b:tv", "s:…", "a:…") or a section key ("x:sport"). */
    fun on(c: Context, key: String) = on(hidden(c), key)

    fun move(c: Context, key: String, delta: Int) {
        val l = all(c).map { it.key }.toMutableList()
        val i = l.indexOf(key); val j = i + delta
        if (i < 0 || j !in l.indices) return
        val t = l[i]; l[i] = l[j]; l[j] = t
        Prefs.sp(c).edit().putString(ORDER, l.joinToString("\n")).apply()
    }

    fun reset(c: Context) = Prefs.sp(c).edit().remove(ORDER).remove(HIDDEN).apply()
}

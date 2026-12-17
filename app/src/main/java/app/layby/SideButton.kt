package app.layby

import android.content.Context

/** What the car's second side button opens: chosen in Settings › Car screen. */
object SideButton {
    const val TV = "tv"; const val MUSIC = "music"; const val LAST = "last"; private const val SITE = "site:"

    fun get(c: Context): String = Prefs.sp(c).getString("side_button", TV) ?: TV
    fun set(c: Context, v: String) { Prefs.sp(c).edit().putString("side_button", v).apply(); CarController.ui?.let { u -> u.post { u.refreshSideButton() } } }
    fun site(name: String) = SITE + name

    fun icon(c: Context): Int = when (get(c)) { TV -> R.drawable.ic_tv; MUSIC -> R.drawable.ms_music; else -> R.drawable.ms_play }

    /** How the current choice reads in Settings. */
    fun label(c: Context): String = when (val v = get(c)) {
        TV -> tr("Live TV"); MUSIC -> tr("Music player"); LAST -> tr("Last streaming service watched")
        else -> v.removePrefix(SITE)
    }

    fun press(ui: CarUi) {
        val c = ui.context
        val v = get(c)
        val section = when (v) { TV -> "b:tv"; MUSIC -> null; LAST -> "x:continue"; else -> "x:streaming" }
        if ((section != null && !Tiles.on(c, section)) || (v != TV && v != MUSIC && !Tiles.on(c, "x:streaming"))) { ui.showHome(); return } // turned off in Sections
        when (v) {
            TV -> ui.showTv()
            MUSIC -> ui.openMusic()
            LAST -> {
                val e = WatchStore.all(c).firstOrNull()
                val site = e?.let { w -> Sites.load(c).firstOrNull { it.name == w.platform } } ?: Sites.load(c).firstOrNull()
                if (e != null) ui.open(e.resumeUrl, site?.desktop ?: true) else if (site != null) ui.open(site) else ui.showTv()
            }
            else -> Sites.load(c).firstOrNull { it.name == v.removePrefix(SITE) }?.let { ui.open(it) } ?: ui.showTv()
        }
    }

    /** The choices, in Settings' order. */
    fun choices(c: Context): List<Pair<String, String>> =
        (listOf(TV to tr("Live TV"), MUSIC to tr("Music player"), LAST to tr("Last streaming service watched")) +
            Sites.load(c).map { site(it.name) to it.name })
            .filter { (k, _) -> when (k) { TV -> Tiles.on(c, "b:tv"); MUSIC -> true; LAST -> Tiles.on(c, "x:streaming") && Tiles.on(c, "x:continue"); else -> Tiles.on(c, "x:streaming") } }
}

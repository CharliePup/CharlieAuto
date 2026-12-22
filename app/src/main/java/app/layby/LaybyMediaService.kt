package app.layby

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.browse.MediaBrowser
import android.media.MediaDescription
import android.os.Bundle
import android.service.media.MediaBrowserService

/**
 * Makes Layby a media app for Android Auto (on by default from 5.0), so what plays in Layby can show in
 * Android Auto's media card next to another navigation app (e.g. Waze full screen + Layby's card).
 * The session is [CarMedia]'s: same title, picture and play/pause as the car's media buttons.
 * Nothing new is collected; the list only points back to Layby's own car screen.
 */
/** Small helper so the media list can read a feed by id. */
internal object LaybyDb5 { fun feed(c: Context, id: String) = app.layby.core.db.LaybyDb.get(c).podcasts().feed(id) }

class LaybyMediaService : MediaBrowserService() {
    companion object {
        @Volatile var running = false
        const val PREF = "media_card"
        private const val ROOT = "root"; private const val FAV = "fav"; private const val RECENT = "recent"; private const val TOP = "top"
        private const val EMPTY = "__empty"
        private val TRUSTED = setOf("com.google.android.projection.gearhead", "com.google.android.gms", "com.google.android.googlequicksearchbox",
            "com.google.android.carassistant", "com.android.systemui", "com.android.bluetooth", "com.google.android.bluetooth", "com.google.android.wearable.app")
        private const val PODS = "pods"; private const val MUSIC = "music"; private const val FEED = "feed:"

        /** A podcast episode or song picked in the media list: the list it's in becomes the queue. Off the main thread. */
        fun playListen(c: Context, mediaId: String?): Boolean {
            val id = mediaId ?: return false
            if (!id.startsWith(Listen.PODCAST) && !id.startsWith(Listen.MUSIC)) return false
            Net.io.execute {
                val items: List<Listen.Item> = try {
                    if (id.startsWith(Listen.PODCAST)) {
                        val ep = app.layby.core.db.LaybyDb.get(c).podcasts().episode(id.removePrefix(Listen.PODCAST))
                        if (ep == null) emptyList() else { val f = LaybyDb5.feed(c, ep.feedId); Podcasts.episodes(c, ep.feedId).map { Podcasts.asItem(it, f) } }
                    } else LocalMusic.all(c).map { LocalMusic.asItem(it) }
                } catch (_: Exception) { emptyList() }
                val i = items.indexOfFirst { it.id == id }
                if (i >= 0) Net.main.post { Listen.play(c, items, i) }
            }
            return true
        }
        const val RADIO = "radio:"
        @Volatile private var topCache: List<Radio.Station> = emptyList()

        /** The station behind a media-list id, and the list it sits in (for next / previous). */
        fun station(c: Context, mediaId: String?): Pair<Radio.Station, List<Radio.Station>>? {
            val id = mediaId?.removePrefix(RADIO)?.takeIf { mediaId.startsWith(RADIO) } ?: return null
            for (list in listOf(Radio.favourites(c), Radio.recent(c), topCache)) list.firstOrNull { it.id == id }?.let { return it to list }
            return null
        }

        /** On by default from 5.0 (Matteo, 21 Dec 2026); off only for someone who switched it off. */
        fun enabled(c: Context) = Prefs.sp(c).getBoolean(PREF, true)

        /** At start-up: the component follows the setting (the manifest has it on). */
        fun sync(c: Context) {
            if (!enabled(c)) try {
                c.packageManager.setComponentEnabledSetting(ComponentName(c, LaybyMediaService::class.java),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            } catch (_: Exception) {}
        }

        /** The service is a manifest component: switched on and off so Android Auto only sees it when wanted. */
        fun setEnabled(c: Context, on: Boolean) {
            Prefs.sp(c).edit().putBoolean(PREF, on).apply()
            c.packageManager.setComponentEnabledSetting(ComponentName(c, LaybyMediaService::class.java),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP)
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        sessionToken = CarMedia.token(this)
        CarMedia.start(this)
    }

    override fun onDestroy() {
        running = false
        if (CarController.ui == null) { RadioPlayer.release(); Listen.release() } // nothing left to control them
        super.onDestroy()
    }

    /**
     * Android Auto, the phone's own media controls and Bluetooth get the full list; any other app that binds sees an
     * empty one, so your favourites, podcasts and song titles aren't handed to it.
     */
    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot =
        if (clientPackageName in TRUSTED || clientPackageName == packageName || clientUid == android.os.Process.SYSTEM_UID) BrowserRoot(ROOT, null)
        else BrowserRoot(EMPTY, null)

    /**
     * 5.0: Android Auto's media list shows the radio, so it works with only the media list too (the car's own media
     * screen, also while driving: Android Auto draws it). The car screen's other features stay on Layby's screen.
     */
    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        if (parentId == EMPTY) { result.sendResult(mutableListOf()); return }
        when (parentId) {
            ROOT -> result.sendResult(mutableListOf<MediaBrowser.MediaItem>().apply {
                // Each part follows its own switch in Sections.
                if (Tiles.on(this@LaybyMediaService, "b:radio")) {
                    add(folder(FAV, tr("Favourite stations"))); add(folder(RECENT, tr("Recent stations")))
                    add(folder(TOP, tr("Top in %1\$s", Radio.countryName(Radio.homeCountry()))))
                }
                if (Tiles.on(this@LaybyMediaService, "b:podcasts")) add(folder(PODS, tr("Podcasts")))
                if (Tiles.on(this@LaybyMediaService, "b:music")) add(folder(MUSIC, tr("My music")))
                add(playable("now", tr("What's playing in Layby"), tr("Choose what to play on Layby's car screen")))
            })
            FAV -> result.sendResult(stations(Radio.favourites(this)))
            RECENT -> result.sendResult(stations(Radio.recent(this)))
            TOP -> {
                result.detach()
                Net.io.execute {
                    val list = try { Radio.top(Radio.homeCountry(), 40) } catch (_: Exception) { emptyList() }
                    topCache = list
                    Net.main.post { try { result.sendResult(stations(list)) } catch (_: Exception) {} }
                }
            }
            PODS -> fromDb(result) { Podcasts.subscriptions(this).map { f ->
                MediaBrowser.MediaItem(MediaDescription.Builder().setMediaId(FEED + f.id).setTitle(f.title).setSubtitle(f.author)
                    .apply { if (f.art.startsWith("https://")) setIconUri(android.net.Uri.parse(f.art)) }.build(), MediaBrowser.MediaItem.FLAG_BROWSABLE) } }
            MUSIC -> fromDb(result) { LocalMusic.all(this).map { t ->
                playable(Listen.MUSIC + t.uri, t.title, listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }) } }
            else -> if (parentId.startsWith(FEED)) fromDb(result) {
                val f = LaybyDb5.feed(this, parentId.removePrefix(FEED))
                Podcasts.episodes(this, parentId.removePrefix(FEED)).take(100).map { e ->
                    playable(Listen.PODCAST + e.id, e.title, listOfNotNull(f?.title, if (e.played) tr("Played") else null).joinToString(" · ").ifBlank { null }) }
            } else result.sendResult(mutableListOf())
        }
    }

    /** Lists from the phone's database: read off the main thread. */
    private fun fromDb(result: Result<MutableList<MediaBrowser.MediaItem>>, load: () -> List<MediaBrowser.MediaItem>) {
        result.detach()
        Net.io.execute {
            val list = try { load().toMutableList() } catch (_: Exception) { mutableListOf() }
            Net.main.post { try { result.sendResult(list) } catch (_: Exception) {} }
        }
    }

    private fun folder(id: String, title: String) = MediaBrowser.MediaItem(
        MediaDescription.Builder().setMediaId(id).setTitle(title).build(), MediaBrowser.MediaItem.FLAG_BROWSABLE)
    private fun playable(id: String, title: String, sub: String?) = MediaBrowser.MediaItem(
        MediaDescription.Builder().setMediaId(id).setTitle(title).apply { if (sub != null) setSubtitle(sub) }.build(), MediaBrowser.MediaItem.FLAG_PLAYABLE)
    private fun stations(list: List<Radio.Station>): MutableList<MediaBrowser.MediaItem> =
        list.map { s -> MediaBrowser.MediaItem(MediaDescription.Builder().setMediaId(RADIO + s.id).setTitle(s.name)
            .setSubtitle(s.details.ifBlank { tr("Radio") })
            .apply { if (s.logo.startsWith("https://")) setIconUri(android.net.Uri.parse(s.logo)) }
            .build(), MediaBrowser.MediaItem.FLAG_PLAYABLE) }.toMutableList()
}

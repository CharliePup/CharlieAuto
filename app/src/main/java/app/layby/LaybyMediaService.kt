package app.layby

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.browse.MediaBrowser
import android.media.MediaDescription
import android.os.Bundle
import android.service.media.MediaBrowserService

/**
 * Test (off by default): makes Layby a media app for Android Auto, so what plays in Layby can show in
 * Android Auto's media card next to another navigation app (e.g. Waze full screen + Layby's card).
 * The session is [CarMedia]'s: same title, picture and play/pause as the car's media buttons.
 * Nothing new is collected; the list only points back to Layby's own car screen.
 */
class LaybyMediaService : MediaBrowserService() {
    companion object {
        @Volatile var running = false
        const val PREF = "media_card"
        private const val ROOT = "root"; private const val FAV = "fav"; private const val RECENT = "recent"; private const val TOP = "top"
        const val RADIO = "radio:"
        @Volatile private var topCache: List<Radio.Station> = emptyList()

        /** The station behind a media-list id, and the list it sits in (for next / previous). */
        fun station(c: Context, mediaId: String?): Pair<Radio.Station, List<Radio.Station>>? {
            val id = mediaId?.removePrefix(RADIO)?.takeIf { mediaId.startsWith(RADIO) } ?: return null
            for (list in listOf(Radio.favourites(c), Radio.recent(c), topCache)) list.firstOrNull { it.id == id }?.let { return it to list }
            return null
        }

        fun enabled(c: Context) = Prefs.sp(c).getBoolean(PREF, false)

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
        if (CarController.ui == null) RadioPlayer.release() // nothing left to control it
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) = BrowserRoot(ROOT, null)

    /**
     * 5.0: Android Auto's media list shows the radio, so it works with only the media list too (the car's own media
     * screen, also while driving: Android Auto draws it). The car screen's other features stay on Layby's screen.
     */
    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        when (parentId) {
            ROOT -> result.sendResult(mutableListOf(
                folder(FAV, tr("Favourite stations")), folder(RECENT, tr("Recent stations")),
                folder(TOP, tr("Top in %1\$s", Radio.countryName(Radio.homeCountry()))),
                playable("now", tr("What's playing in Layby"), tr("Choose what to play on Layby's car screen"))))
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
            else -> result.sendResult(mutableListOf())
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

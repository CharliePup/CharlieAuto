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
    }

    override fun onDestroy() { running = false; super.onDestroy() }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) = BrowserRoot("root", null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        val d = MediaDescription.Builder().setMediaId("now")
            .setTitle(tr("What's playing in Layby"))
            .setSubtitle(tr("Choose what to play on Layby's car screen"))
            .build()
        result.sendResult(mutableListOf(MediaBrowser.MediaItem(d, MediaBrowser.MediaItem.FLAG_PLAYABLE)))
    }
}

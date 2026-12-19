package app.layby

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import android.widget.Toast

/**
 * Layby on the phone's home screen, free for everyone. Sizes (the launcher picks by the room it gives):
 *  - 2×1: the song, play and next;   - 2×2: cover, song and its buttons;
 *  - 3×1 / 4×1: the song strip;      - 4×2 and up: car status, the song strip and four shortcuts
 *    (Games, Live TV, Cockpit, Launchpad).
 * What's playing comes from the same media sessions as the car's "now playing" (notification access); nothing is
 * sent anywhere. It's redrawn only when the music or the car connection changes, never on a timer. Its colours follow
 * the phone's light or dark theme (res/values and values-night widget_colors.xml).
 */
class LaybyWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = update(c)
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = update(c)
    override fun onEnabled(c: Context) { watchMusic(c.applicationContext) }

    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            PREV, PLAY, NEXT -> {
                NowPlaying.soundController(c)?.let { mc ->
                    val t = mc.transportControls
                    when (i.action) {
                        PREV -> t.skipToPrevious()
                        NEXT -> t.skipToNext()
                        else -> if (mc.playbackState?.state == PlaybackState.STATE_PLAYING) t.pause() else t.play()
                    }
                }
                Net.main.postDelayed({ update(c) }, 400)
            }
            else -> super.onReceive(c, i)
        }
    }

    companion object {
        private const val PREV = "app.layby.widget.PREV"
        private const val PLAY = "app.layby.widget.PLAY"
        private const val NEXT = "app.layby.widget.NEXT"
        /** The four shortcuts of the large widget: section key, label, icon. */
        private val SHORTCUTS = listOf(
            Triple("b:games", "Games", R.drawable.ms_games),
            Triple("b:tv", "Live TV", R.drawable.ic_tv),
            Triple("b:spaceship", "Cockpit", R.drawable.ms_rocket),
            Triple("launchpad", "Launchpad", R.drawable.ms_tiles))

        private fun ids(c: Context): IntArray = try {
            AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, LaybyWidget::class.java))
        } catch (_: Exception) { IntArray(0) }

        private var pending = false
        /** Redraws every Layby widget (several changes close together become one redraw). Any thread. */
        fun update(c: Context) {
            val app = c.applicationContext
            Net.main.post {
                if (pending) return@post
                pending = true
                Net.main.postDelayed({ pending = false; draw(app) }, 250)
            }
        }

        private fun draw(c: Context) {
            val ids = ids(c); if (ids.isEmpty()) return
            val m = AppWidgetManager.getInstance(c)
            val song = Song.now(c)
            for (id in ids) try {
                val views = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                    SizeF(110f, 40f) to build(c, R.layout.widget_mini, song),
                    SizeF(110f, 110f) to build(c, R.layout.widget_square, song),
                    SizeF(180f, 40f) to build(c, R.layout.widget_strip, song),
                    SizeF(250f, 110f) to build(c, R.layout.widget_full, song)))
                else {
                    // Older Android: the launcher tells the size, Layby picks the layout.
                    val o = m.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
                    build(c, when {
                        w < 180 && h < 100 -> R.layout.widget_mini
                        w < 180 -> R.layout.widget_square
                        h < 100 -> R.layout.widget_strip
                        else -> R.layout.widget_full
                    }, song)
                }
                m.updateAppWidget(id, views)
            } catch (_: Exception) {}
        }

        private fun build(c: Context, layout: Int, s: Song): RemoteViews = RemoteViews(c.packageName, layout).apply {
            setTextViewText(R.id.w_title, s.title)
            if (layout != R.layout.widget_mini) setTextViewText(R.id.w_sub, s.sub)
            if (layout == R.layout.widget_square || layout == R.layout.widget_strip || layout == R.layout.widget_full) {
                // The album cover as it is; without one, a music note in the theme's grey (light or dark phone theme).
                if (s.cover != null) { setImageViewBitmap(R.id.w_cover, s.cover); setInt(R.id.w_cover, "setColorFilter", 0) }
                else { setImageViewResource(R.id.w_cover, R.drawable.ms_music); setInt(R.id.w_cover, "setColorFilter", c.getColor(R.color.w_sub)) }
            }
            setImageViewResource(R.id.w_play, if (s.playing) R.drawable.ms_pause else R.drawable.ms_play)
            setOnClickPendingIntent(R.id.w_play, broadcast(c, PLAY))
            setOnClickPendingIntent(R.id.w_next, broadcast(c, NEXT))
            if (layout != R.layout.widget_mini) setOnClickPendingIntent(R.id.w_prev, broadcast(c, PREV))
            // Tapping the song: Layby's launchpad, or the notification-access screen when the song can't be seen yet.
            setOnClickPendingIntent(R.id.w_music, action(c, if (s.needsAccess) "access" else "launchpad", 0))
            if (layout == R.layout.widget_full) {
                val inCar = CarController.ui != null
                // Two labels with their colours in the layout, so they follow the phone's light or dark theme.
                setTextViewText(R.id.w_car_on, "● " + tr("In the car")); setTextViewText(R.id.w_car_off, tr("Not in the car"))
                setViewVisibility(R.id.w_car_on, if (inCar) android.view.View.VISIBLE else android.view.View.GONE)
                setViewVisibility(R.id.w_car_off, if (inCar) android.view.View.GONE else android.view.View.VISIBLE)
                val slots = listOf(R.id.w_sc1 to (R.id.w_sc1_icon to R.id.w_sc1_label), R.id.w_sc2 to (R.id.w_sc2_icon to R.id.w_sc2_label),
                    R.id.w_sc3 to (R.id.w_sc3_icon to R.id.w_sc3_label), R.id.w_sc4 to (R.id.w_sc4_icon to R.id.w_sc4_label))
                SHORTCUTS.forEachIndexed { i, (key, label, icon) ->
                    val (box, parts) = slots[i]
                    setImageViewResource(parts.first, icon)
                    setTextViewText(parts.second, tr(label))
                    setOnClickPendingIntent(box, action(c, key, i + 1))
                }
            }
        }

        private fun broadcast(c: Context, what: String): PendingIntent =
            PendingIntent.getBroadcast(c, what.hashCode(), Intent(c, LaybyWidget::class.java).setAction(what),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        private fun action(c: Context, key: String, req: Int): PendingIntent =
            PendingIntent.getActivity(c, 100 + req, Intent(c, WidgetActionActivity::class.java).putExtra("key", key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // ---------- keeping it up to date ----------

        private var sessions: MediaSessionManager.OnActiveSessionsChangedListener? = null
        private val watched = HashMap<android.media.session.MediaSession.Token, MediaController.Callback>()

        /**
         * Follows the music apps while Layby's process runs (the notification listener keeps it running when access is
         * on): a new song, play or pause redraws the widget. Without widgets on the home screen it does nothing.
         */
        fun watchMusic(c: Context) {
            val app = c.applicationContext
            if (ids(app).isEmpty() || !NowPlaying.hasAccess(app)) return
            Net.main.post {
                if (sessions == null) {
                    val l = MediaSessionManager.OnActiveSessionsChangedListener { list -> follow(app, list ?: emptyList()); update(app) }
                    if (NowPlaying.addSessionsListener(app, l)) sessions = l
                }
                try { follow(app, NowPlaying.manager(app).getActiveSessions(ComponentName(app, NowPlayingService::class.java))) } catch (_: Exception) {}
                update(app)
            }
        }

        private fun follow(c: Context, list: List<MediaController>) {
            val tokens = list.map { it.sessionToken }.toSet()
            watched.keys.filter { it !in tokens }.forEach { watched.remove(it) }
            for (mc in list) if (mc.sessionToken !in watched && mc.packageName != c.packageName) {
                val cb = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) { update(c) }
                    override fun onMetadataChanged(metadata: MediaMetadata?) { update(c) }
                    override fun onSessionDestroyed() { update(c) }
                }
                try { mc.registerCallback(cb, Net.main); watched[mc.sessionToken] = cb } catch (_: Exception) {}
            }
        }
    }

    /** What the widget shows about the music. */
    private class Song(val title: String, val sub: String, val playing: Boolean, val cover: Bitmap?, val needsAccess: Boolean) {
        companion object {
            fun now(c: Context): Song {
                if (!NowPlaying.hasAccess(c)) return Song(tr("Tap to show what's playing"), tr("Needs notification access"), false, null, true)
                val mc = NowPlaying.soundController(c) ?: return Song(tr("Nothing playing"), "Layby", false, null, false)
                val md = mc.metadata
                val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: tr("Nothing playing")
                val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                val appName = try { c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(mc.packageName, 0)).toString() } catch (_: Exception) { "" }
                val sub = listOfNotNull(artist?.takeIf { it.isNotBlank() }, appName.takeIf { it.isNotBlank() }).joinToString(" · ")
                val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                return Song(title, sub, mc.playbackState?.state == PlaybackState.STATE_PLAYING, art?.let { small(it) }, false)
            }

            /** Widgets travel to the launcher in one parcel with a size limit: covers go at most 192 px wide. */
            private fun small(b: Bitmap): Bitmap? = try {
                val s = 192f / maxOf(b.width, b.height)
                if (s >= 1f) b else Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
            } catch (_: Exception) { null }
        }
    }
}

/**
 * A shortcut tapped on the widget. With the phone connected to the car, the section opens on the car screen (only
 * what may open while driving does: the rest says "When parked"), and Games also opens the phone's controller.
 * Without the car, the phone's own screen for it opens (Live TV, the cockpit, the launchpad).
 */
class WidgetActionActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra("key") ?: "launchpad"
        val ui = CarController.ui
        try {
            when (key) {
                "access" -> NowPlaying.openAccessSettings(this)
                "launchpad" -> startActivity(Intent(this, MainActivity::class.java).putExtra("launchpad", true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                else -> if (ui != null) {
                    val why = ui.openFromPhone(key)
                    if (why == null && key == "b:games") startActivity(Intent(this, ControllerActivity::class.java))
                    else Toast.makeText(this, why ?: tr("Opened on the car screen"), Toast.LENGTH_SHORT).show()
                } else when (key) {
                    "b:tv" -> startActivity(Intent(this, app.layby.tv.PhoneLiveTvActivity::class.java))
                    "b:spaceship" -> startActivity(Intent(this, SpaceshipActivity::class.java))
                    else -> {
                        Toast.makeText(this, tr("Games open on the car screen: connect the phone to the car"), Toast.LENGTH_LONG).show()
                        startActivity(Intent(this, MainActivity::class.java).putExtra("launchpad", true))
                    }
                }
            }
        } catch (_: Exception) {}
        finish()
        overridePendingTransition(0, 0)
    }
}

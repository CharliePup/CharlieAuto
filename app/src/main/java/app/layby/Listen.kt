package app.layby

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.layby.core.History
import app.layby.core.Playback
import app.layby.core.Rss
import app.layby.core.db.LaybyDb

/**
 * Podcasts and your music (5.0): one player for audio with a length, with a queue, −15 / +30 s, speed and resume.
 * Shared by the car screen, Android Auto's media list and the steering-wheel buttons, like [RadioPlayer].
 * A podcast's position is saved every 15 s and when paused; 95% heard marks it played.
 */
object Listen {
    const val PODCAST = "pod:"
    const val MUSIC = "music:"

    data class Item(val id: String, val title: String, val subtitle: String, val uri: String, val art: String?, val durationMs: Long?, val startMs: Long)

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private var p: ExoPlayer? = null
    private val watchers = LinkedHashSet<() -> Unit>()
    var queue: List<Item> = emptyList(); private set
    var index = 0; private set
    var speed = 1f; private set
    val current: Item? get() = queue.getOrNull(index)

    fun watch(cb: () -> Unit) { watchers += cb }
    fun unwatch(cb: () -> Unit) { watchers -= cb }
    private fun changed() = watchers.toList().forEach { try { it() } catch (_: Exception) {} }

    private val save = object : Runnable { override fun run() { saveProgress(); if (p?.isPlaying == true) main.postDelayed(this, 15_000) } }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            main.removeCallbacks(save)
            if (isPlaying) main.postDelayed(save, 15_000) else saveProgress()
            changed()
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // The one before finished by itself: mark it played. Then the new one starts where it was left.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) queue.getOrNull(index)?.let { markPlayed(it) }
            index = p?.currentMediaItemIndex ?: 0
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
                current?.startMs?.takeIf { it > 0 }?.let { p?.seekTo(it) }
            current?.let { History.add(app, if (it.id.startsWith(PODCAST)) "podcast" else "music", it.id, it.title) }
            changed()
        }
        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) saveProgress(ended = true); changed() }
        override fun onPlayerError(error: PlaybackException) {
            changed()
            CarController.ui?.let { u -> u.post { android.widget.Toast.makeText(u.context, tr("This episode or song can't be played right now."), android.widget.Toast.LENGTH_SHORT).show() } }
        }
    }

    private fun player(c: Context): ExoPlayer = p ?: run {
        app = c.applicationContext
        Playback.register("listen") { pause() }
        val http = androidx.media3.datasource.DefaultHttpDataSource.Factory().setUserAgent("CharlieAuto (+https://github.com/CharliePup/CharlieAuto)").setAllowCrossProtocolRedirects(true)
        val source = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(app, http))
        MediaAudio.speech(ExoPlayer.Builder(app).setMediaSourceFactory(source)).setSeekBackIncrementMs(15_000).setSeekForwardIncrementMs(30_000)
            .build().also { it.addListener(listener); p = it }
    }

    /** Plays [items] from [start]. Podcasts start where you left off. */
    fun play(c: Context, items: List<Item>, start: Int = 0) {
        if (items.isEmpty()) return
        val pl = player(c)
        saveProgress()
        queue = items; index = start.coerceIn(0, items.size - 1)
        Playback.claim("listen")
        pl.setMediaItems(items.map { MediaItem.Builder().setMediaId(it.id).setUri(it.uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.subtitle).build()).build() }, index, items[index].startMs)
        pl.playbackParameters = PlaybackParameters(speed)
        pl.prepare(); pl.play()
        History.add(app, if (items[index].id.startsWith(PODCAST)) "podcast" else "music", items[index].id, items[index].title)
        changed()
    }

    val isPlaying get() = p?.isPlaying == true
    val isOn get() = p?.let { it.playWhenReady && it.playbackState != Player.STATE_IDLE && it.playbackState != Player.STATE_ENDED } == true
    val positionMs get() = p?.currentPosition ?: 0L
    val durationMs get() = p?.duration?.takeIf { it > 0 } ?: current?.durationMs ?: 0L

    fun playPause() { val pl = p ?: return; if (isOn) pl.pause() else { Playback.claim("listen"); if (pl.playbackState == Player.STATE_IDLE) pl.prepare(); pl.play() }; changed() }
    fun setPlaying(on: Boolean) { if (on != isOn) playPause() }
    fun pause() { p?.pause(); changed() }
    fun back15() { p?.seekBack() }
    fun forward30() { p?.seekForward() }
    fun next() { p?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() } }
    fun previous() { p?.let { if (it.currentPosition > 5000 || !it.hasPreviousMediaItem()) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    /** Steering wheel: podcasts jump −15 / +30 s, music goes to the next or previous song. */
    fun skip(forward: Boolean) { if (current?.id?.startsWith(PODCAST) == true) { if (forward) forward30() else back15() } else { if (forward) next() else previous() } }

    val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
    fun nextSpeed() { speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]; p?.playbackParameters = PlaybackParameters(speed); changed() }

    val nowInfo: NowInfo? get() {
        val it = current ?: return null
        val pl = p ?: return null
        return NowInfo(isOn, it.title, it.subtitle, it.art, positionMs = pl.currentPosition.coerceAtLeast(0), durationMs = durationMs)
    }

    private fun markPlayed(it: Item) {
        if (!it.id.startsWith(PODCAST)) return
        val id = it.id.removePrefix(PODCAST); val d = it.durationMs ?: 0L
        Net.io.execute { try { LaybyDb.get(app).podcasts().setProgress(id, d, true) } catch (_: Exception) {} }
    }

    /** Saves where you are in a podcast (music needs no position). */
    private fun saveProgress(ended: Boolean = false) {
        val it = current ?: return
        if (!it.id.startsWith(PODCAST)) return
        val pos = if (ended) durationMs else positionMs
        val dur = durationMs.takeIf { d -> d > 0 }
        val id = it.id.removePrefix(PODCAST)
        Net.io.execute { try { LaybyDb.get(app).podcasts().setProgress(id, pos, ended || Rss.finished(pos, dur)) } catch (_: Exception) {} }
    }

    fun release() { saveProgress(); main.removeCallbacks(save); p?.release(); p = null; Playback.unregister("listen"); changed() }
}

package app.layby

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo

/**
 * Internet radio on the car screen (parked): your favourites, recent stations, the top stations of your country and
 * genres, and search with the car's keyboard button. Stations come from Radio Browser ([Radio]).
 * The sound is music, so it carries on while driving: the driving screen's player and the steering-wheel buttons
 * control it, and next / previous move through your favourites.
 */
@SuppressLint("ViewConstructor")
class RadioView(ctx: Context) : FrameLayout(ctx) {

    // ---------- the player (created when a station first plays, freed when the car screen closes) ----------

    private var playerOrNull: ExoPlayer? = null
    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { updateNow() }
        override fun onPlaybackStateChanged(state: Int) { updateNow() }
        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val e = metadata.get(i)
                if (e is IcyInfo) { song = e.title?.trim()?.takeIf { it.isNotBlank() && it != "-" }; updateNow() }
            }
        }
        override fun onPlayerError(error: PlaybackException) {
            // A dropped stream (tunnel, weak signal): try again twice, a few seconds apart, then say so.
            val p = playerOrNull ?: return
            if (retries < 2 && station != null) { retries++; postDelayed({ if (playerOrNull === p && station != null) { p.prepare(); p.play() } }, 4000L * retries); return }
            p.stop(); p.playWhenReady = false
            errorText = tr("This station isn't answering right now. Try another one.")
            updateNow()
        }
    }
    private val player: ExoPlayer get() = playerOrNull ?: run {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Layby (+https://getlayby.com)")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000).setReadTimeoutMs(20_000)
        MediaAudio.music(ExoPlayer.Builder(context))
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
            .build().also { it.addListener(listener); playerOrNull = it }
    }

    /** The station playing (or paused), the song it announces, and a problem to show. */
    var station: Radio.Station? = null; private set
    private var song: String? = null
    private var errorText: String? = null
    private var retries = 0

    /** Is it playing, or about to (buffering)? False after a stop or an error, so Play starts it again. */
    private fun wants(p: ExoPlayer) = p.playWhenReady && p.playbackState != Player.STATE_IDLE && p.playbackState != Player.STATE_ENDED

    val isPlaying get() = playerOrNull?.isPlaying == true

    /** For the car's displays and the driving screen: station, song, logo. Live, so no length. */
    val nowInfo: NowInfo? get() {
        val s = station ?: return null
        val p = playerOrNull ?: return null
        val playing = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        return NowInfo(playing, s.name, song ?: errorText ?: tr("Radio · %1\$s", s.country.ifBlank { "Layby" }), s.logo.ifBlank { null })
    }

    /** Plays a station; [from] is the list it was picked in, for next / previous when there are no favourites. */
    fun play(s: Radio.Station, from: List<Radio.Station> = emptyList(), count: Boolean = true) {
        station = s; song = null; errorText = null; retries = 0
        if (from.isNotEmpty()) queue = from
        val item = MediaItem.Builder().setUri(s.url)
            .apply { if (s.hls || s.url.contains(".m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .setMediaMetadata(MediaMetadata.Builder().setTitle(s.name).build())
            .build()
        player.setMediaItem(item); player.prepare(); player.play()
        Radio.played(context, s)
        if (count) Stats.track(context, "feature_open", mapOf("feature" to "radio")) // a station picked, not next / previous
        updateNow()
        if (visibility == VISIBLE) render()
    }

    /** A paused live stream starts again from now, not from where it stopped. */
    fun playPause() {
        val p = playerOrNull
        val s = station ?: (Radio.favourites(context).firstOrNull() ?: Radio.last(context))?.also { play(it); return } ?: return
        if (p == null) { play(s); return }
        if (wants(p)) stopStream(p)
        else { errorText = null; retries = 0; p.seekToDefaultPosition(); p.prepare(); p.play() }
        updateNow()
    }
    fun setPlaying(on: Boolean) { val p = playerOrNull; if (on != (p != null && station != null && wants(p))) playPause() }
    /** Paused for good: the stream is closed so it doesn't keep downloading on mobile data. Play opens it again at "now". */
    fun pause() { playerOrNull?.let { stopStream(it) }; updateNow() }
    private fun stopStream(p: ExoPlayer) { p.playWhenReady = false; p.stop() }

    /** Next / previous (steering wheel, players): through your favourites, or the list the station came from. */
    fun step(forward: Boolean) {
        val favs = Radio.favourites(context)
        val seq = favs.ifEmpty { queue }
        if (seq.isEmpty()) return
        val i = seq.indexOfFirst { it.id == station?.id }
        val next = seq[if (i < 0) 0 else Math.floorMod(i + if (forward) 1 else -1, seq.size)]
        play(next, count = false)
    }

    /** Starts the last station (or the first favourite): the driving screen's Radio button. */
    fun playLast() {
        val s = station ?: Radio.last(context) ?: Radio.favourites(context).firstOrNull() ?: return
        val p = playerOrNull
        if (s.id == station?.id && p != null) { if (!wants(p)) playPause() } else play(s)
    }

    fun release() {
        playerOrNull?.release(); playerOrNull = null
        removeCallbacks(tick)
    }
    fun destroy() { release(); if (Radio.onChange === changeListener) Radio.onChange = null }

    // ---------- the screen ----------

    private enum class Tab { FAVOURITES, RECENT, TOP, GENRE, SEARCH }
    private var tab = Tab.TOP
    private var genre: String? = null
    private var query = ""
    private var list: List<Radio.Station> = emptyList()
    /** The list a station was picked from: next / previous go through it when there are no favourites. */
    private var queue: List<Radio.Station> = emptyList()
    private var loading = false
    private var loadedFor = ""

    private val listBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = ScrollView(ctx)
    private val logo = ImageView(ctx)
    private val nowName = TextView(ctx)
    private val nowSong = TextView(ctx)
    private val nowDetails = TextView(ctx)
    private val playBtn = ImageView(ctx)
    private val favBtn = ImageView(ctx)
    private val changeListener: () -> Unit = { if (visibility == VISIBLE) render() }
    private val tick = object : Runnable { override fun run() { updateNow(); postDelayed(this, 2000) } }

    init {
        setBackgroundColor(0xFF0F1220.toInt())
        isClickable = true
        val row = LinearLayout(ctx)
        row.addView(buildNow(), LinearLayout.LayoutParams(dp(280), MATCH))
        scroll.addView(listBox, LayoutParams(MATCH, WRAP))
        row.addView(scroll, LinearLayout.LayoutParams(0, MATCH, 1f))
        addView(row, LayoutParams(MATCH, MATCH))
    }

    fun start() {
        Radio.onChange = changeListener
        if (loadedFor.isEmpty()) tab = if (Radio.favourites(context).isNotEmpty()) Tab.FAVOURITES else Tab.TOP
        render()
        removeCallbacks(tick); post(tick)
    }
    fun stop() { removeCallbacks(tick) }

    /** Back: from a search or a genre to where you were. False when there's nothing to go back to. */
    fun back(): Boolean {
        if (tab == Tab.SEARCH || tab == Tab.GENRE) { tab = if (Radio.favourites(context).isNotEmpty()) Tab.FAVOURITES else Tab.TOP; render(); return true }
        return false
    }

    /** Typed with the car keyboard: find a station by name. */
    fun search(q: String) {
        query = q.trim(); if (query.isEmpty()) return
        tab = Tab.SEARCH; render()
    }

    private fun buildNow(): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(18), dp(16), dp(12), dp(12))
        background = GradientDrawable().apply { setColor(0xFF161A2C.toInt()) }
        addView(logo.apply { scaleType = ImageView.ScaleType.FIT_CENTER; background = rounded(0xFF22283F.toInt(), 16); clipToOutline = true; setPadding(dp(10), dp(10), dp(10), dp(10)) },
            LinearLayout.LayoutParams(dp(124), dp(124)))
        addView(nowName.apply { textSize = 18f; setTypeface(typeface, Typeface.BOLD); setTextColor(Color.WHITE); gravity = Gravity.CENTER; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(10), 0, 0) },
            LinearLayout.LayoutParams(MATCH, WRAP))
        addView(nowSong.apply { textSize = 14f; setTextColor(0xFFFFC46B.toInt()); gravity = Gravity.CENTER; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(4), 0, 0) },
            LinearLayout.LayoutParams(MATCH, WRAP))
        addView(nowDetails.apply { textSize = 12f; setTextColor(0xFF9AA0B8.toInt()); gravity = Gravity.CENTER; maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(4), 0, 0) },
            LinearLayout.LayoutParams(MATCH, WRAP))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
            addView(roundBtn(R.drawable.ms_prev, false) { step(false) })
            addView(playBtn.also { style(it, R.drawable.ms_play, true); it.setOnClickListener { playPause() } })
            addView(roundBtn(R.drawable.ms_next, false) { step(true) })
        })
        addView(favBtn.also {
            style(it, R.drawable.ic_heart, false)
            it.contentDescription = tr("Favourite")
            it.setOnClickListener { station?.let { s -> Radio.setFavourite(context, s, !Radio.isFavourite(context, s)); updateNow() } }
        }, LinearLayout.LayoutParams(dp(56), dp(56)).apply { topMargin = dp(10) })
    }

    private fun updateNow() {
        val s = station
        nowName.text = s?.name ?: tr("Radio")
        nowSong.text = errorText ?: song ?: if (s == null) tr("Pick a station on the right") else ""
        nowDetails.text = s?.details.orEmpty()
        if (s != null && logo.tag != s.logo) { logo.tag = s.logo; if (s.logo.isNotBlank()) Images.load(s.logo, logo) else logo.setImageResource(R.drawable.ms_radio) }
        if (s == null && logo.tag != "none") { logo.tag = "none"; logo.setImageResource(R.drawable.ms_radio) }
        val p = playerOrNull
        val on = p != null && wants(p)
        playBtn.setImageResource(if (on) R.drawable.ms_pause else R.drawable.ms_play)
        favBtn.visibility = if (s == null) INVISIBLE else VISIBLE
        favBtn.setImageResource(if (s != null && Radio.isFavourite(context, s)) R.drawable.ic_heart_filled else R.drawable.ic_heart)
    }

    private fun render() {
        updateNow()
        val c = context
        listBox.removeAllViews()
        listBox.setPadding(dp(18), dp(14), dp(18), dp(20))
        listBox.addView(label(tr("Radio"), 22f, bold = true))
        listBox.addView(label(tr("Stations from around the world (Radio Browser). Search by name with the keyboard button on the left."), 13f, color = 0xFF9AA0B8.toInt())
            .apply { setPadding(0, dp(4), 0, dp(6)) })

        val home = Radio.homeCountry()
        val chips = LinearLayout(c)
        fun chip(t: String, on: Boolean, click: () -> Unit) = chips.addView(chipView(t, on, click), LinearLayout.LayoutParams(WRAP, WRAP).apply { rightMargin = dp(8) })
        chip(tr("Favourites"), tab == Tab.FAVOURITES) { tab = Tab.FAVOURITES; render() }
        chip(tr("Recent"), tab == Tab.RECENT) { tab = Tab.RECENT; render() }
        chip(tr("Top in %1\$s", Radio.countryName(home)), tab == Tab.TOP) { tab = Tab.TOP; render() }
        Radio.GENRES.forEach { g -> chip(g, tab == Tab.GENRE && genre == g) { tab = Tab.GENRE; genre = g; render() } }
        if (tab == Tab.SEARCH) chip("“$query”", true) {}
        listBox.addView(HorizontalScrollView(c).apply { isHorizontalScrollBarEnabled = false; addView(chips) }, LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) })

        when (tab) {
            Tab.FAVOURITES -> show(Radio.favourites(c), tr("No favourites yet: tap ♥ on a station to keep it here. Next and previous on the steering wheel move through your favourites."))
            Tab.RECENT -> show(Radio.recent(c), tr("Stations you play show up here."))
            else -> {
                val key = when (tab) { Tab.TOP -> "top:$home"; Tab.GENRE -> "genre:$genre:$home"; else -> "search:$query" }
                if (key == loadedFor && !loading) { show(list, if (tab == Tab.SEARCH) tr("No station found. Try fewer words or another spelling.") else tr("No stations found.")); return }
                listBox.addView(label(tr("Loading stations…"), 15f, color = 0xFF9AA0B8.toInt()))
                if (loading && key == loadedFor) return
                loading = true; loadedFor = key
                val t = tab; val g = genre; val q = query
                Net.io.execute {
                    val r = when (t) {
                        Tab.TOP -> Radio.top(home)
                        Tab.GENRE -> Radio.genre(g ?: "pop", home).ifEmpty { Radio.genre(g ?: "pop", null) }
                        else -> Radio.search(q)
                    }
                    Net.main.post { if (loadedFor == key) { list = r; loading = false; if (visibility == VISIBLE) render() } }
                }
            }
        }
    }

    private fun show(stations: List<Radio.Station>, empty: String) {
        if (stations.isEmpty()) { listBox.addView(label(empty, 15f, color = 0xFFDDDDDD.toInt())); return }
        stations.forEach { s -> listBox.addView(stationRow(s, stations), LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(6) }) }
    }

    private fun stationRow(s: Radio.Station, from: List<Radio.Station>): View = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        val current = s.id == station?.id
        background = rounded(if (current) 0xFF2B3354.toInt() else 0xFF181C2E.toInt(), 12)
        addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER; background = rounded(0xFF22283F.toInt(), 10); clipToOutline = true
            setPadding(dp(4), dp(4), dp(4), dp(4))
            if (s.logo.isNotBlank()) Images.load(s.logo, this) else setImageResource(R.drawable.ms_radio)
        }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(12) })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(s.name, 16f, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            if (s.details.isNotBlank()) addView(label(s.details, 12f, color = 0xFF9AA0B8.toInt()).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        val fav = Radio.isFavourite(context, s)
        addView(ImageView(context).apply {
            setImageResource(if (fav) R.drawable.ic_heart_filled else R.drawable.ic_heart)
            setColorFilter(if (fav) 0xFFFF6B81.toInt() else 0xFFB0B4C8.toInt())
            setPadding(dp(14), dp(14), dp(14), dp(14))
            contentDescription = tr("Favourite")
            setOnClickListener { Radio.setFavourite(context, s, !fav) }
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        setOnClickListener { if (current && isPlaying) return@setOnClickListener; play(s, from) }
    }

    // ---------- small helpers ----------

    private fun chipView(t: String, on: Boolean, onClick: () -> Unit) = TextView(context).apply {
        text = t; textSize = 15f; setTypeface(typeface, Typeface.BOLD)
        setTextColor(if (on) Color.BLACK else Color.WHITE)
        background = rounded(if (on) 0xFFFFC46B.toInt() else 0x33FFFFFF, 999)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        setOnClickListener { onClick() }
    }

    private fun roundBtn(res: Int, big: Boolean, onClick: () -> Unit) = ImageView(context).apply { style(this, res, big); setOnClickListener { onClick() } }

    private fun style(v: ImageView, res: Int, big: Boolean) {
        v.setImageResource(res)
        v.setColorFilter(Color.WHITE)
        val s = if (big) 72 else 56
        v.layoutParams = LinearLayout.LayoutParams(dp(s), dp(s)).apply { setMargins(dp(6), 0, dp(6), 0) }
        v.background = rounded(if (big) 0xFFE94560.toInt() else 0x33FFFFFF, 999)
        v.setPadding(dp(if (big) 18 else 14), dp(if (big) 18 else 14), dp(if (big) 18 else 14), dp(if (big) 18 else 14))
    }

    private fun label(t: String, size: Float, bold: Boolean = false, color: Int = Color.WHITE) = TextView(context).apply {
        text = t; textSize = size; setTextColor(color); if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    private fun rounded(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val MATCH = LayoutParams.MATCH_PARENT
        const val WRAP = LayoutParams.WRAP_CONTENT
    }
}

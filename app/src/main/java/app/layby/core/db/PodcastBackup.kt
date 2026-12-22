package app.layby.core.db

import org.json.JSONArray
import org.json.JSONObject

/**
 * Podcasts in the backup (5.0): the podcasts you follow and where you stopped in each episode, as plain JSON.
 * The episode lists themselves come back from each feed on the next refresh; progress is kept because new
 * episodes never overwrite existing rows.
 */
object PodcastBackup {
    const val MAX_FEEDS = 1000
    const val MAX_EPISODES = 20000

    fun toJson(feeds: List<Feed>, progress: List<Episode>): String = JSONObject()
        .put("v", 1)
        .put("feeds", JSONArray().apply { feeds.take(MAX_FEEDS).forEach { f ->
            put(JSONObject().put("id", f.id).put("url", f.url).put("title", f.title).put("author", f.author).put("art", f.art).put("explicit", f.explicit))
        } })
        .put("episodes", JSONArray().apply { progress.take(MAX_EPISODES).forEach { e ->
            put(JSONObject().put("id", e.id).put("feedId", e.feedId).put("guid", e.guid).put("title", e.title).put("audioUrl", e.audioUrl)
                .put("pubDate", e.pubDate).put("durationMs", e.durationMs ?: JSONObject.NULL).put("positionMs", e.positionMs).put("played", e.played))
        } })
        .toString()

    /** Read back with checks: only http(s) feeds and audio, sizes capped; anything odd is skipped, not trusted. */
    fun fromJson(text: String): Pair<List<Feed>, List<Episode>> {
        val o = JSONObject(text)
        fun web(s: String) = s.startsWith("https://") || s.startsWith("http://")
        val fa = o.optJSONArray("feeds") ?: JSONArray()
        val feeds = (0 until minOf(fa.length(), MAX_FEEDS)).mapNotNull { i ->
            val f = fa.optJSONObject(i) ?: return@mapNotNull null
            val url = f.optString("url"); val id = f.optString("id")
            if (!web(url) || id.isBlank() || id.length > 64) null
            else Feed(id, url, f.optString("title").take(300), f.optString("author").take(300), f.optString("art").takeIf(::web).orEmpty(),
                subscribed = true, explicit = f.optBoolean("explicit"))
        }
        val ids = feeds.map { it.id }.toSet()
        val ea = o.optJSONArray("episodes") ?: JSONArray()
        val eps = (0 until minOf(ea.length(), MAX_EPISODES)).mapNotNull { i ->
            val e = ea.optJSONObject(i) ?: return@mapNotNull null
            val feedId = e.optString("feedId"); val url = e.optString("audioUrl")
            if (feedId !in ids || !web(url)) null
            else Episode(e.optString("id").take(400), feedId, e.optString("guid").take(300), e.optString("title").take(300), url,
                pubDate = e.optLong("pubDate"), durationMs = if (e.isNull("durationMs")) null else e.optLong("durationMs"),
                positionMs = e.optLong("positionMs").coerceAtLeast(0), played = e.optBoolean("played"))
        }
        return feeds to eps
    }
}

package app.layby.core.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert

/** A podcast you follow (or looked at). [id] is stable: a hash of the feed's address. */
@Entity
data class Feed(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val author: String = "",
    val art: String = "",
    val description: String = "",
    val etag: String? = null,
    val lastModified: String? = null,
    val refreshedAt: Long = 0,
    val subscribed: Boolean = false,
    val explicit: Boolean = false,
)

/** One episode. [id] = feed id + the episode's guid, so a feed that changes keeps your progress. */
@Entity(indices = [Index("feedId"), Index("pubDate")])
data class Episode(
    @PrimaryKey val id: String,
    val feedId: String,
    val guid: String,
    val title: String,
    val audioUrl: String,
    val mime: String = "",
    val pubDate: Long = 0,
    val durationMs: Long? = null,
    val description: String = "",
    val explicit: Boolean = false,
    val positionMs: Long = 0,
    val played: Boolean = false,
)

/** A song in a folder you added. [uri] is the document's address, never a file path. */
@Entity(indices = [Index("folder"), Index("artist"), Index("album")])
data class Track(
    @PrimaryKey val uri: String,
    val folder: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long? = null,
    val lastSeen: Long = 0,
)

@Dao
interface PodcastDao {
    @Query("SELECT * FROM Feed WHERE subscribed = 1 ORDER BY title COLLATE NOCASE") fun subscriptions(): List<Feed>
    @Query("SELECT * FROM Feed WHERE id = :id") fun feed(id: String): Feed?
    @Upsert fun saveFeed(f: Feed)
    @Query("UPDATE Feed SET subscribed = :on WHERE id = :id") fun setSubscribed(id: String, on: Boolean)
    @Query("SELECT * FROM Episode WHERE feedId = :feedId ORDER BY pubDate DESC LIMIT :limit") fun episodes(feedId: String, limit: Int = 200): List<Episode>
    @Query("SELECT * FROM Episode WHERE id = :id") fun episode(id: String): Episode?
    @Query("SELECT e.* FROM Episode e JOIN Feed f ON f.id = e.feedId WHERE f.subscribed = 1 AND e.played = 0 ORDER BY e.pubDate DESC LIMIT :limit") fun latest(limit: Int = 50): List<Episode>
    /** New episodes only: what's there keeps its position and played mark. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) fun addEpisodes(e: List<Episode>)
    @Query("UPDATE Episode SET title = :title, audioUrl = :url, durationMs = COALESCE(:dur, durationMs) WHERE id = :id") fun updateEpisode(id: String, title: String, url: String, dur: Long?)
    @Query("UPDATE Episode SET positionMs = :pos, played = :played WHERE id = :id") fun setProgress(id: String, pos: Long, played: Boolean)
    /** For the backup: what can't be fetched again (where you stopped, what you played). */
    @Query("SELECT * FROM Episode WHERE positionMs > 0 OR played = 1") fun withProgress(): List<Episode>
}

@Dao
interface MusicDao {
    @Query("SELECT * FROM Track ORDER BY artist COLLATE NOCASE, album COLLATE NOCASE, title COLLATE NOCASE LIMIT :limit OFFSET :offset") fun all(limit: Int = 5000, offset: Int = 0): List<Track>
    @Query("SELECT COUNT(*) FROM Track") fun count(): Int
    @Query("SELECT DISTINCT folder FROM Track") fun folders(): List<String>
    @Upsert fun save(t: List<Track>)
    @Query("DELETE FROM Track WHERE folder = :folder AND lastSeen < :before") fun dropGone(folder: String, before: Long)
    @Query("DELETE FROM Track WHERE folder = :folder") fun removeFolder(folder: String)
    @Query("SELECT * FROM Track WHERE title LIKE :q OR artist LIKE :q OR album LIKE :q ORDER BY title COLLATE NOCASE LIMIT 200") fun search(q: String): List<Track>
}

@Database(entities = [Feed::class, Episode::class, Track::class], version = 1, exportSchema = false)
abstract class LaybyDb : RoomDatabase() {
    abstract fun podcasts(): PodcastDao
    abstract fun music(): MusicDao

    companion object {
        @Volatile private var db: LaybyDb? = null
        /** Calls must run off the main thread (Net.io). */
        fun get(c: Context): LaybyDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(c.applicationContext, LaybyDb::class.java, "layby5.db").build().also { db = it }
        }
    }
}

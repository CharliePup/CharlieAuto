package app.layby

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import app.layby.core.db.LaybyDb
import app.layby.core.db.Track

/**
 * Your music (5.0): folders you pick with Android's own picker. Layby keeps read access to those folders only
 * (no permission to read the whole phone) and remembers each song's title, artist and album. Nothing is sent anywhere.
 * Call the scanning off the main thread.
 */
object LocalMusic {
    private val AUDIO = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")
    const val MAX_TRACKS = 20_000

    /** After the picker returns a folder: keep access to it across restarts, then scan it. */
    private const val FOLDERS = "music_folders"

    fun addFolder(c: Context, tree: Uri): Int {
        c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val sp = Prefs.sp(c); sp.edit().putStringSet(FOLDERS, (sp.getStringSet(FOLDERS, null).orEmpty() + tree.toString()).toSet()).apply()
        return scan(c, tree)
    }

    /** Only the folders added here (the photo frame keeps its own), and only while Android still lets Layby read them. */
    fun folders(c: Context): List<Uri> {
        val granted = c.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet()
        return Prefs.sp(c).getStringSet(FOLDERS, null).orEmpty().filter { it in granted }.sorted().map { Uri.parse(it) }
    }

    fun removeFolder(c: Context, tree: Uri) {
        LaybyDb.get(c).music().removeFolder(tree.toString())
        val sp = Prefs.sp(c); sp.edit().putStringSet(FOLDERS, sp.getStringSet(FOLDERS, null).orEmpty() - tree.toString()).apply()
        if (Photos.folder(c) != tree) try { c.contentResolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
    }

    /** Walks the folder (and its sub-folders), saving songs; songs no longer there are dropped. */
    fun scan(c: Context, tree: Uri): Int {
        val root = DocumentFile.fromTreeUri(c, tree) ?: return 0
        val started = System.currentTimeMillis()
        val found = ArrayList<Track>()
        fun walk(d: DocumentFile, depth: Int) {
            if (depth > 8 || found.size >= MAX_TRACKS) return
            for (f in d.listFiles()) {
                if (found.size >= MAX_TRACKS) return
                if (f.isDirectory) walk(f, depth + 1)
                else if (f.name?.substringAfterLast('.', "")?.lowercase() in AUDIO) found += read(c, f, tree.toString(), started)
            }
        }
        walk(root, 0)
        val dao = LaybyDb.get(c).music()
        found.chunked(200).forEach { dao.save(it) }
        dao.dropGone(tree.toString(), started)
        return found.size
    }

    private fun read(c: Context, f: DocumentFile, folder: String, now: Long): Track {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(c, f.uri)
            Track(f.uri.toString(), folder,
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: f.name.orEmpty().substringBeforeLast('.'),
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty(),
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty(),
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(), now)
        } catch (_: Exception) {
            Track(f.uri.toString(), folder, f.name.orEmpty().substringBeforeLast('.'), lastSeen = now)
        } finally { try { r.release() } catch (_: Exception) {} }
    }

    fun all(c: Context) = LaybyDb.get(c).music().all()
    fun count(c: Context) = LaybyDb.get(c).music().count()

    fun asItem(t: Track) = Listen.Item(Listen.MUSIC + t.uri, t.title, listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · "), t.uri, null, t.durationMs, 0)
}

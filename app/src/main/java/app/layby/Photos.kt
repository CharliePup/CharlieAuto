package app.layby

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

/**
 * The photo frame of the break screen (5.0): one folder the user picks with Android's picker. Layby reads only that
 * folder, never uploads anything, and keeps only the folder's address.
 */
object Photos {
    private const val FOLDER = "photo_folder"
    const val MAX = 300

    fun folder(c: Context): Uri? = Prefs.sp(c).getString(FOLDER, null)?.let { Uri.parse(it) }
        ?.takeIf { u -> c.contentResolver.persistedUriPermissions.any { it.uri == u && it.isReadPermission } }

    fun setFolder(c: Context, tree: Uri) {
        val old = folder(c)
        c.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Prefs.sp(c).edit().putString(FOLDER, tree.toString()).apply()
        if (old != null && old != tree) release(c, old)
        cache = null
    }

    fun clear(c: Context) { folder(c)?.let { release(c, it) }; Prefs.sp(c).edit().remove(FOLDER).apply(); cache = null }

    private fun release(c: Context, u: Uri) {
        if (u in LocalMusic.folders(c)) return // the same folder is also a music folder
        try { c.contentResolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
    }

    private var cache: List<Uri>? = null

    /** The pictures in the folder and one level below, shuffled once. Runs off the main thread. */
    fun list(c: Context): List<Uri> {
        cache?.let { return it }
        val root = folder(c)?.let { DocumentFile.fromTreeUri(c, it) } ?: return emptyList()
        val out = ArrayList<Uri>()
        fun walk(d: DocumentFile, depth: Int) {
            for (f in try { d.listFiles() } catch (_: Exception) { emptyArray() }) {
                if (out.size >= MAX) return
                if (f.isDirectory && depth < 1) walk(f, depth + 1)
                else if (f.type?.startsWith("image/") == true) out.add(f.uri)
            }
        }
        walk(root, 0)
        return out.shuffled().also { cache = it }
    }

    fun name(c: Context): String? = folder(c)?.let { Uri.decode(it.lastPathSegment.orEmpty()).substringAfterLast(':').ifBlank { null } }

    /** Decodes a picture no bigger than needed for the car screen. */
    fun decode(c: Context, u: Uri, w: Int, h: Int): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2
        val bm = c.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
        val deg = try {
            c.contentResolver.openInputStream(u)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) { 0f }
        if (bm == null || deg == 0f) bm
        else Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, android.graphics.Matrix().apply { postRotate(deg) }, true).also { if (it !== bm) bm.recycle() }
    } catch (_: Throwable) { null }
}

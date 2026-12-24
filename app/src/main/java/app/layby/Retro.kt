package app.layby

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The retro console's library: game files the user added from their own phone, kept in Layby's private
 * storage. Layby includes no games and doesn't say where to get them.
 * Supported: NES (.nes), Game Boy (.gb), Game Boy Color (.gbc), Game Boy Advance (.gba), PC Engine (.pce),
 * Atari 2600 (.a26), Atari 7800 (.a78), Neo Geo Pocket (.ngp, .ngc), WonderSwan (.ws, .wsc), also inside a .zip.
 * Only consoles whose open-source emulators need no console BIOS and allow use in a paid app (see NOTICE.md).
 */
object Retro {
    private val EXT = mapOf("nes" to "nes", "gb" to "gb", "gbc" to "gbc", "gba" to "gba", "pce" to "pce", "a26" to "a26",
        "a78" to "a78", "ngp" to "ngp", "ngc" to "ngc", "ws" to "ws", "wsc" to "wsc")
    /** Console names shown on the phone (the car's list has its own, in retro.html). */
    val NAMES = mapOf("nes" to "NES", "gb" to "Game Boy", "gbc" to "Game Boy Color", "gba" to "Game Boy Advance", "pce" to "PC Engine",
        "a26" to "Atari 2600", "a78" to "Atari 7800", "ngp" to "Neo Geo Pocket", "ngc" to "Neo Geo Pocket Color", "ws" to "WonderSwan", "wsc" to "WonderSwan Color")
    val SYSTEMS: Set<String> get() = NAMES.keys
    private const val MAX_BYTES = 64L * 1024 * 1024

    fun dir(c: Context) = File(c.filesDir, "roms").apply { mkdirs() }
    private fun states(c: Context) = File(c.filesDir, "rom-states").apply { mkdirs() }

    /** The console a file is for, from its name (for a .zip, from the file inside). */
    fun systemOf(f: File): String? {
        val ext = f.extension.lowercase()
        EXT[ext]?.let { return it }
        if (ext != "zip") return null
        return try {
            java.util.zip.ZipFile(f).use { z -> z.entries().asSequence().mapNotNull { EXT[it.name.substringAfterLast('.').lowercase()] }.firstOrNull() }
        } catch (e: Exception) { null }
    }

    data class Rom(val file: String, val name: String, val system: String)

    fun all(c: Context): List<Rom> = (dir(c).listFiles() ?: emptyArray())
        .mapNotNull { f -> systemOf(f)?.let { Rom(f.name, nice(f.nameWithoutExtension), it) } }
        .sortedBy { it.name.lowercase() }

    /** "Super_Game (USA) [!]" → "Super Game" */
    private fun nice(n: String) = n.replace('_', ' ').replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").trim().ifBlank { n }

    fun json(c: Context): String = JSONArray().apply {
        all(c).forEach { put(JSONObject().put("file", it.file).put("name", it.name).put("system", it.system)) }
    }.toString()

    /** Copy a file the user picked into the library. Returns its name, or null with the reason. */
    fun import(c: Context, uri: Uri): Pair<String?, String?> {
        var name = "game"; var size = -1L
        c.contentResolver.query(uri, null, null, null, null)?.use { cur ->
            if (cur.moveToFirst()) {
                cur.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = cur.getString(it) ?: name }
                cur.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { if (!cur.isNull(it)) size = cur.getLong(it) }
            }
        }
        val safe = safeName(name)
        if (size > MAX_BYTES) return null to tr("%1\$s is too big for these consoles.", safe)
        val ext = safe.substringAfterLast('.', "").lowercase()
        if (ext !in EXT && ext != "zip") return null to tr("%1\$s isn't a game file the retro console can play.", safe)
        val out = File(dir(c), safe)
        return try {
            c.contentResolver.openInputStream(uri)!!.use { inp -> out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024); var total = 0L
                while (true) { val n = inp.read(buf); if (n < 0) break; total += n; if (total > MAX_BYTES) throw IllegalStateException("big"); o.write(buf, 0, n) }
            } }
            if (systemOf(out) == null) { out.delete(); null to tr("%1\$s isn't a game file the retro console can play.", safe) } else safe to null
        } catch (e: Exception) { out.delete(); null to tr("Couldn't add %1\$s.", safe) }
    }

    /**
     * Every game file in a folder the user picked, its subfolders included (a few levels down). Only the listing is
     * read here; [import] copies them. A .zip is taken only when it's small enough to be one of these games.
     */
    fun inFolder(c: Context, tree: Uri): List<Uri> {
        val out = ArrayList<Uri>()
        fun walk(d: androidx.documentfile.provider.DocumentFile, depth: Int) {
            for (f in d.listFiles()) {
                if (out.size >= MAX_FOLDER) return
                if (f.isDirectory) { if (depth < 6) walk(f, depth + 1); continue }
                val ext = f.name?.substringAfterLast('.', "")?.lowercase() ?: continue
                if ((ext in EXT || ext == "zip") && f.length() <= MAX_BYTES) out += f.uri
            }
        }
        androidx.documentfile.provider.DocumentFile.fromTreeUri(c, tree)?.let { walk(it, 0) }
        return out
    }
    const val MAX_FOLDER = 2000

    /** Already in the library under this file name? A folder can then be added again to pick up only what's new. */
    fun has(c: Context, uri: Uri): Boolean {
        val name = androidx.documentfile.provider.DocumentFile.fromSingleUri(c, uri)?.name ?: return false
        return File(dir(c), safeName(name)).exists()
    }

    private fun safeName(name: String) = name.replace(Regex("""[/\\:*?"<>|]"""), "_").trimStart('.').take(120).ifBlank { "game" }

    fun delete(c: Context, file: String) {
        File(dir(c), file).takeIf { it.parentFile == dir(c) }?.delete()
        stateFile(c, file).delete()
        File(stateFile(c, file).path + ".bak").delete()
    }

    private fun stateFile(c: Context, file: String) = File(states(c), file.replace('/', '_') + ".state")

    fun saveState(c: Context, file: String, b64: String) {
        if (file.contains('/') || b64.length > 40_000_000) return
        // Written next to it, then put in place: a save cut off half-way (Layby closed, phone off) leaves the old one.
        try {
            val f = stateFile(c, file); val tmp = File(f.path + ".tmp")
            tmp.writeBytes(Base64.decode(b64, Base64.DEFAULT))
            if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        } catch (e: Exception) {}
    }

    /** Keeps the save as it was before this play session (one backup per game, never exported). */
    fun backupState(c: Context, file: String) {
        if (file.contains('/')) return
        val f = stateFile(c, file)
        try { if (f.exists()) f.copyTo(File(f.path + ".bak"), overwrite = true) } catch (e: Exception) {}
    }

    /** How many games have a save. */
    fun saveCount(c: Context) = states(c).listFiles { f -> f.name.endsWith(".state") }?.size ?: 0

    /** All the saves (not the games themselves) as one small zip, to keep them outside Layby. */
    fun exportSaves(c: Context, out: java.io.OutputStream): Int {
        var n = 0
        java.util.zip.ZipOutputStream(out).use { z ->
            (states(c).listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".state") }.forEach { f ->
                z.putNextEntry(java.util.zip.ZipEntry("layby-retro-saves/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry(); n++
            }
        }
        return n
    }

    /** Puts saves from such a zip back (a game's save is replaced by the one in the file). */
    fun importSaves(c: Context, input: java.io.InputStream): Int {
        var n = 0
        java.util.zip.ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name.substringAfterLast('/')
                if (!e.isDirectory && name.endsWith(".state") && !name.startsWith(".") && name.length < 300) {
                    val dest = File(states(c), name)
                    if (dest.parentFile == states(c)) {
                        // Into a temporary file first: a save that's too big is skipped whole, instead of being cut
                        // off and written over a good one.
                        var size = 0L; val buf = ByteArray(65536); val tmp = File(dest.path + ".tmp")
                        var tooBig = false
                        tmp.outputStream().use { o -> while (true) { val r = z.read(buf); if (r <= 0) break; size += r; if (size > 64_000_000) { tooBig = true; break }; o.write(buf, 0, r) } }
                        if (tooBig) tmp.delete()
                        else { if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }; n++ }
                    }
                }
                z.closeEntry()
            }
        }
        return n
    }

    fun loadState(c: Context, file: String): String {
        val f = stateFile(c, file)
        return if (f.isFile) Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) else ""
    }
}

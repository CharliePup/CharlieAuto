package app.layby

import android.content.Intent
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

/** The retro console's games: add game files you own from the phone, or remove them. */
class RetroLibraryActivity : AppCompatActivity() {
    private lateinit var ui: PhoneUi
    private lateinit var col: LinearLayout

    private val pick = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNullOrEmpty()) return@registerForActivityResult
        Toast.makeText(this, tr("Adding…"), Toast.LENGTH_SHORT).show()
        Net.io.execute {
            val problems = ArrayList<String>(); var added = 0
            uris.take(50).forEach { u -> val (ok, why) = Retro.import(this, u); if (ok != null) added++ else why?.let { problems += it } }
            runOnUiThread {
                render()
                val msg = (if (added > 0) tr("%1\$s added", added) + "\n" else "") + problems.take(3).joinToString("\n")
                if (msg.isNotBlank()) Toast.makeText(this, msg.trim(), Toast.LENGTH_LONG).show()
            }
        }
    }

    // A whole folder: every game in it and its subfolders. Adding the same folder again only copies what's new.
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        tree ?: return@registerForActivityResult
        Toast.makeText(this, tr("Looking for games in that folder…"), Toast.LENGTH_SHORT).show()
        val app = applicationContext
        Net.io.execute {
            var added = 0; var already = 0; var failed = 0
            val found = try { Retro.inFolder(app, tree) } catch (_: Exception) { emptyList() }
            found.forEachIndexed { i, u ->
                if (Retro.has(app, u)) already++ else if (Retro.import(app, u).first != null) added++ else failed++
                if (i % 25 == 24) runOnUiThread { if (!isDestroyed) render() }
            }
            runOnUiThread {
                if (!isDestroyed) render()
                val msg = when {
                    found.isEmpty() -> tr("No games found in that folder")
                    else -> listOfNotNull(tr("%1\$s added", added), if (already > 0) tr("%1\$s already there", already) else null,
                        if (failed > 0) tr("%1\$s not playable here", failed) else null).joinToString(" · ")
                }
                Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    // Saves: out to a file you keep (Drive, Downloads…) and back in, e.g. after reinstalling Layby or on a new phone.
    private val exportSaves = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@registerForActivityResult
        Net.io.execute {
            val n = try { contentResolver.openOutputStream(uri)?.use { Retro.exportSaves(this, it) } ?: -1 } catch (_: Exception) { -1 }
            runOnUiThread { Toast.makeText(this, if (n >= 0) tr("%1\$s saves exported", n) else tr("Couldn't save the file"), Toast.LENGTH_LONG).show() }
        }
    }
    private val importSaves = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        Net.io.execute {
            val n = try { contentResolver.openInputStream(uri)?.use { Retro.importSaves(this, it) } ?: -1 } catch (_: Exception) { -1 }
            runOnUiThread {
                Toast.makeText(this, if (n > 0) tr("%1\$s saves restored", n) else tr("No retro saves in that file"), Toast.LENGTH_LONG).show()
                render()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = tr("My retro games")
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        ui = PhoneUi(this)
        val page = ui.page()
        page.addView(ui.note(tr("Add game files you own: NES (.nes), Game Boy (.gb, .gbc), Game Boy Advance (.gba), PC Engine (.pce), Atari 2600 (.a26), Atari 7800 (.a78), Neo Geo Pocket (.ngp, .ngc) and WonderSwan (.ws, .wsc), or a .zip with one of them inside. ") +
            tr("Layby includes no games. Your games and saves stay on this phone.")))
        page.addView(ui.bigButton(tr("Add games")) { pick.launch(arrayOf("*/*")) }, ui.lp(12))
        page.addView(ui.bigButton(tr("Add a folder"), PhoneUi.BLUE, filled = false) { pickFolder.launch(null) }, ui.lp(8))
        // Starts the console on the car screen and turns this phone into its controller.
        page.addView(ui.bigButton("▶  " + tr("Play") + " · " + tr("On the car"), PhoneUi.BLUE, filled = false) {
            startActivity(android.content.Intent(this, ControllerActivity::class.java).putExtra("start", "retro"))
        }, ui.lp(8))
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(col, ui.lp(8))
        render()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun system(s: String) = Retro.NAMES[s] ?: s

    private fun render() {
        col.removeAllViews()
        val roms = Retro.all(this)
        col.addView(ui.section(tr("Your games") + " · " + roms.size))
        val card = ui.card()
        if (roms.isEmpty()) ui.addRow(card, ui.row(ui.icon(emoji = "👾"), tr("No games yet"), tr("Tap Add games to pick files, or Add a folder to bring in all of them")))
        roms.forEach { r ->
            ui.addRow(card, ui.row(ui.icon(emoji = if (r.system == "nes") "🕹️" else "👾"), r.name, system(r.system), null,
                ui.pill(tr("Remove"), PhoneUi.RED) { Retro.delete(this, r.file); render() }))
        }
        col.addView(card)
        col.addView(ui.note(tr("To play: start Layby on the car, open Games › Retro console, choose a game with the D-pad and press A.")))
        // Saves (the game files stay as they are: add them again after reinstalling)
        val n = Retro.saveCount(this)
        col.addView(ui.section(tr("Saves") + " · " + n))
        val sv = ui.card()
        ui.addRow(sv, ui.row(ui.icon(res = R.drawable.ms_folder), tr("Export saves"),
            tr("Your progress in every game, as one file to keep (e.g. on Drive). Layby saves while you play."),
            { exportSaves.launch("CharlieAuto-retro-saves.zip") }, ui.chevron()))
        ui.addRow(sv, ui.row(ui.icon(res = R.drawable.ms_folder), tr("Import saves"),
            tr("From a saves file, after reinstalling Layby or on a new phone. Add the same game files too."),
            { importSaves.launch(arrayOf("application/zip", "application/octet-stream")) }, ui.chevron()))
        col.addView(sv)
        col.addView(ui.space(24))
    }
}

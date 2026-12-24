package com.htmlplayforge.app.settings

import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.htmlplayforge.app.R
import com.htmlplayforge.app.editor.SymbolUsage
import com.htmlplayforge.app.files.BackupManager
import com.htmlplayforge.app.files.FileManager
import com.htmlplayforge.app.files.StorageHelper
import com.htmlplayforge.app.ui.CreateDocContract
import com.htmlplayforge.app.ui.OnboardingActivity
import com.htmlplayforge.app.utils.Async
import com.htmlplayforge.app.utils.BugReport
import com.htmlplayforge.app.utils.LinkOpener
import com.htmlplayforge.app.utils.Prefs
import com.htmlplayforge.app.utils.Ui
import java.io.File

class SettingsActivity : AppCompatActivity() {
    private lateinit var adapter: SettingsAdapter
    private lateinit var fm: FileManager
    private var deleteCountdown: CountDownTimer? = null
    private var deleteDialog: androidx.appcompat.app.AlertDialog? = null

    private var pendingBackup: ((Uri) -> Unit)? = null
    private val createDoc = registerForActivityResult(CreateDocContract()) { uri ->
        val a = pendingBackup; pendingBackup = null
        if (uri != null && a != null) a(uri)
    }
    private var pendingRestore: ((Uri) -> Unit)? = null
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val a = pendingRestore; pendingRestore = null
        if (uri != null && a != null) a(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fm = StorageHelper.fileManager(this)
        val t = ThemeManager.current()
        ThemeManager.styleWindow(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(t.bg)
        Ui.applyInsets(root)

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setBackgroundColor(t.editorBg)
        bar.addView(Ui.iconButton(this, R.drawable.ic_back, t.text, "Back") { finish() })
        val title = TextView(this)
        title.text = "Settings"
        title.textSize = 18f
        title.setTextColor(t.text)
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)))

        val list = RecyclerView(this)
        list.layoutManager = LinearLayoutManager(this)
        adapter = SettingsAdapter(buildRows(), t)
        list.adapter = adapter
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun refresh() { adapter.update(buildRows(), ThemeManager.current()) }

    override fun onStop() {
        super.onStop()
        // "Delete all app data" never finishes just because the person left this screen.
        deleteCountdown?.cancel()
        deleteCountdown = null
        deleteDialog?.dismiss()
        deleteDialog = null
    }

    private fun pick(title: String, labels: List<String>, current: Int, onPick: (Int) -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), current) { d, which -> onPick(which); d.dismiss() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** One collapsible group of rows: a Header the person can tap, plus its body when expanded. */
    private fun MutableList<Row>.section(key: String, title: String, body: () -> List<Row>) {
        val expanded = !Prefs.isSectionCollapsed(key)
        add(Row.Header(title, key, expanded) { Prefs.setSectionCollapsed(key, expanded); refresh() })
        if (expanded) addAll(body())
    }

    private fun buildRows(): List<Row> {
        val rows = ArrayList<Row>()
        val locksFont = ThemeManager.locksFont(ThemeManager.current())

        rows.section("appearance", "Appearance") {
            val list = ArrayList<Row>()
            list.add(Row.Segmented("Layout mode", listOf("Split" to LayoutModeManager.SPLIT, "Flip" to LayoutModeManager.FLIP),
                { Prefs.layoutMode }, { LayoutModeManager.set(it) }))
            list.add(Row.Toggle("Multiple tabs", "Show a thin tab strip under the top bar so you can open more than one file at once",
                { Prefs.multiTabs }, { v -> Prefs.multiTabs = v; refresh() }))
            list.add(Row.Toggle("Monokai", "A Monokai-style look, with its own variant picker below",
                { Prefs.monokaiOn }, { v -> Prefs.monokaiOn = v; ThemeManager.applyNightMode(); recreate() }))
            if (Prefs.monokaiOn) {
                list.add(Row.Choice("Theme", { "Monokai is on" }) {
                    Ui.toast(this, "Turn off Monokai to pick a different theme")
                })
                list.add(Row.Choice("Monokai Variant", { ThemeManager.currentMonokaiVariant().name }) {
                    val variants = ThemeManager.monokaiVariants
                    pick("Monokai Variant", variants.map { it.name }, variants.indexOfFirst { it.id == Prefs.monokaiVariant }) { i ->
                        Prefs.monokaiVariant = variants[i].id
                        ThemeManager.applyNightMode()
                        recreate()
                    }
                })
            } else {
                list.add(Row.Choice("Theme", { ThemeManager.current().name }) {
                    val all = ThemeManager.all
                    pick("Theme", all.map { it.name }, all.indexOfFirst { it.id == Prefs.theme }) { i ->
                        Prefs.theme = all[i].id
                        ThemeManager.applyNightMode()
                        recreate()
                    }
                })
            }
            if (locksFont) {
                list.add(Row.Info("Font family", "Fixed by the Classic theme"))
                list.add(Row.Info("Font size", "Fixed by the Classic theme"))
            } else {
                list.add(Row.Choice("Font family", { FontManager.currentLabel() }) {
                    val all = FontManager.all
                    pick("Font family", all.map { it.label }, all.indexOfFirst { it.id == Prefs.font }) { i ->
                        Prefs.font = all[i].id
                        refresh()
                    }
                })
                list.add(Row.SliderRow("Font size", 12, 28, { Prefs.fontSize }, { Prefs.fontSize = it }))
            }
            list
        }

        rows.section("editor", "Editor") {
            listOf(
                Row.Toggle("Syntax highlighting", "Colour tags, strings and comments", { Prefs.highlighting }, { Prefs.highlighting = it }),
                Row.Toggle("Auto-format on Run", "Tidy the code before every Run", { Prefs.autoFormatOnRun }, { Prefs.autoFormatOnRun = it }),
                Row.Toggle("Line numbers", "Show numbers next to the code", { Prefs.lineNumbers }, { Prefs.lineNumbers = it }),
                Row.Toggle("Symbol panel", "Keys for < > { } and more", { Prefs.symbolPanel }, { Prefs.symbolPanel = it }),
                Row.Toggle("Smart symbol order", "The keys you tap most move to the front", { Prefs.smartSymbols }, { Prefs.smartSymbols = it }),
                Row.Link("Reset symbol order", "Go back to the default order") { resetSymbolOrder() },
                Row.Toggle("Word wrap", "Long lines continue on the next line", { Prefs.wordWrap }, { Prefs.wordWrap = it }),
                Row.Toggle("Auto-close tags", "Typing > adds the closing tag", { Prefs.autoCloseTags }, { Prefs.autoCloseTags = it }),
                Row.Toggle("Auto-close brackets", "Add the closing bracket or quote", { Prefs.autoCloseBrackets }, { Prefs.autoCloseBrackets = it })
            )
        }

        rows.section("preview", "Preview") {
            val list = ArrayList<Row>()
            list.add(Row.Toggle("Live preview", "Refresh shortly after you stop typing", { Prefs.livePreview }, { Prefs.livePreview = it }))
            list.add(Row.Toggle("Run JavaScript", "Turn off to block scripts in the preview", { Prefs.runJavaScript }, { Prefs.runJavaScript = it }))
            list.add(Row.Toggle("Show console", "Show messages and errors under the preview", { Prefs.showConsole }, { Prefs.showConsole = it }))
            list.add(Row.Choice("Default device width", { if (Prefs.deviceWidth == 0) "Fit" else "${Prefs.deviceWidth} dp" }) {
                val values = listOf(0, 360, 412, 768, 1024)
                pick("Device width", values.map { if (it == 0) "Fit" else "$it dp" }, values.indexOf(Prefs.deviceWidth)) { i ->
                    Prefs.deviceWidth = values[i]; refresh()
                }
            })
            list.add(Row.Link("Clear preview data", "Delete saved data of your pages (localStorage, cookies)") { clearPreviewData() })
            list.add(Row.Toggle("Ask before opening a link", "Ask first when a page link opens the browser", { Prefs.askBeforeLink }, { Prefs.askBeforeLink = it }))
            list
        }

        rows.section("autosave", "Auto-save") {
            listOf(
                Row.Toggle("Auto-save", "Save every open file while you type", { Prefs.autoSave }, { Prefs.autoSave = it }),
                Row.Choice("Auto-save interval", { "${Prefs.autoSaveSeconds} seconds" }) {
                    val values = listOf(3, 5, 10)
                    pick("Interval", values.map { "$it seconds" }, values.indexOf(Prefs.autoSaveSeconds)) { i ->
                        Prefs.autoSaveSeconds = values[i]; refresh()
                    }
                }
            )
        }

        rows.section("storage", "Storage and Backup") {
            listOf(
                Row.Link("Clear temporary files", "Free space used by share images and other temp files") { clearTempFiles() },
                Row.Link("Back up all projects", "Save every project as one ZIP file") { backupAll() },
                Row.Link("Restore from backup", "Restore projects from a backup ZIP") { restoreAll() },
                Row.Link("Delete all app data", "Erase every project. Cannot be undone") { confirmDeleteAllData() }
            )
        }

        rows.section("developer", "Developer") {
            listOf(
                Row.Info("Name", LinkOpener.DEVELOPER_NAME),
                Row.Link("Email", LinkOpener.EMAIL) { LinkOpener.email(this, "HTMLPlayForge", "") },
                Row.Info("Country", LinkOpener.COUNTRY),
                Row.Link("Website", "Open the developer website") { LinkOpener.open(this, LinkOpener.WEBSITE) }
            )
        }

        rows.section("support", "Support") {
            listOf(
                Row.Link("Join Community", "Meet other users") { LinkOpener.open(this, LinkOpener.COMMUNITY) },
                Row.Link("Download the latest APK", "Get the newest version") { LinkOpener.open(this, LinkOpener.APK_DOWNLOAD) },
                Row.Link("Visit GitHub releases", "See all versions") { LinkOpener.open(this, LinkOpener.RELEASES) },
                Row.Link("Leave a review", "Tell others what you think") { LinkOpener.open(this, LinkOpener.REVIEW) },
                Row.Link("Report a Bug", "Send an email with details") { BugReport.send(this) },
                Row.Link("Donate", "Support the work") { LinkOpener.open(this, LinkOpener.DONATE) },
                Row.Link("Replay tutorial", "Show the intro screens again") {
                    startActivity(android.content.Intent(this, OnboardingActivity::class.java))
                }
            )
        }

        rows.section("legal", "About and Legal") {
            listOf(
                Row.Link("Privacy statement", "No data leaves your phone") { showLegal("Privacy statement", LegalText.PRIVACY) },
                Row.Link("Open-source licenses", "Components this app is built with") { showLegal("Open-source licenses", LegalText.LICENSES) }
            )
        }

        rows.add(Row.Header("Version", "version"))
        rows.add(Row.Info("HTMLPlayForge ${BugReport.appVersion(this)}", "${BugReport.androidVersion()}, WebView ${BugReport.webViewVersion()}"))
        return rows
    }

    private fun showLegal(title: String, body: String) {
        MaterialAlertDialogBuilder(this).setTitle(title).setMessage(body).setPositiveButton("Close", null).show()
    }

    /** The live editor (in MainActivity) re-reads Prefs.symbolCounts next time it applies prefs. */
    private fun resetSymbolOrder() {
        Prefs.symbolCounts = SymbolUsage.serialize(IntArray(SymbolUsage.DEFAULT.size))
        Ui.toast(this, "Symbol order reset")
    }

    private fun clearPreviewData() {
        try {
            android.webkit.WebStorage.getInstance().deleteAllData()
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.CookieManager.getInstance().flush()
            Ui.toast(this, "Preview data cleared")
        } catch (t: Throwable) {
            Ui.toast(this, "Could not clear preview data")
        }
    }

    // --------------------------------------------------- storage and backup
    private fun clearTempFiles() {
        Async.run({ BackupManager.clearTempFiles(cacheDir) }) { r ->
            r.onSuccess { ok -> Ui.toast(this, if (ok) "Temporary files cleared" else "Cleared what it could") }
            r.onFailure { Ui.toast(this, "Could not clear temporary files") }
        }
    }

    private fun backupAll() {
        pendingBackup = { uri ->
            Async.run({
                contentResolver.openOutputStream(uri, "wt")?.use { out -> BackupManager.backupAll(fm, out) }
                    ?: throw java.io.IOException("Could not write the file")
            }) { r ->
                r.onSuccess { Ui.toast(this, "Backup saved") }
                r.onFailure { e -> Ui.toast(this, "Could not back up: ${e.message ?: ""}") }
            }
        }
        val name = "HTMLPlayForge-backup-${System.currentTimeMillis()}.zip"
        createDoc.launch(Pair("application/zip", name))
    }

    private fun restoreAll() {
        MaterialAlertDialogBuilder(this)
            .setTitle("Restore from backup")
            .setMessage("If a project in the backup has the same name as one you already have, what should happen?")
            .setPositiveButton("Keep both") { _, _ -> pickRestoreFile(BackupManager.Clash.KEEP_BOTH) }
            .setNegativeButton("Replace") { _, _ -> pickRestoreFile(BackupManager.Clash.REPLACE) }
            .setNeutralButton("Cancel", null)
            .show()
    }

    private fun pickRestoreFile(clash: BackupManager.Clash) {
        pendingRestore = { uri ->
            Async.run({
                val input = contentResolver.openInputStream(uri) ?: throw java.io.IOException("Could not read the file")
                val temp = File(cacheDir, "restore_temp")
                input.use { BackupManager.restoreAll(fm, it, temp, clash) }
            }) { r ->
                r.onSuccess { count -> Ui.toast(this, if (count > 0) "Restored $count project(s)" else "Nothing to restore") }
                r.onFailure { e -> Ui.toast(this, "Could not restore: ${e.message ?: "Bad ZIP"}") }
            }
        }
        openDoc.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
    }

    // ------------------------------------------------------ delete all data
    private fun confirmDeleteAllData() {
        val view = TextView(this)
        val pad = Ui.dp(this, 20)
        view.setPadding(pad, pad / 2, pad, 0)
        view.text = "This will permanently delete every project. Starting in 120 seconds. You can cancel any time before then."
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Delete all app data")
            .setView(view)
            .setNegativeButton("Cancel", null)
            .setCancelable(false)
            .create()
        deleteCountdown?.cancel()
        deleteCountdown = object : CountDownTimer(120_000L, 1000L) {
            override fun onTick(remaining: Long) {
                view.text = "This will permanently delete every project. Starting in ${remaining / 1000 + 1} seconds. " +
                    "You can cancel any time before then."
            }
            override fun onFinish() {
                dialog.dismiss()
                runDeleteAllData()
            }
        }
        dialog.setOnDismissListener { deleteCountdown?.cancel(); deleteCountdown = null; deleteDialog = null }
        deleteDialog = dialog
        dialog.show()
        deleteCountdown?.start()
    }

    private fun runDeleteAllData() {
        Async.run({ BackupManager.deleteAllProjects(fm) }) { r ->
            r.onSuccess { Ui.toast(this, "All projects deleted") }
            r.onFailure { Ui.toast(this, "Could not delete everything") }
        }
    }
}

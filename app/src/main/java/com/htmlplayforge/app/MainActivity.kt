package com.htmlplayforge.app

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.htmlplayforge.app.editor.CodeFormatter
import com.htmlplayforge.app.editor.HtmlLint
import com.htmlplayforge.app.editor.Lang
import com.htmlplayforge.app.files.FileManager
import com.htmlplayforge.app.files.StorageHelper
import com.htmlplayforge.app.preview.ConsoleEntry
import com.htmlplayforge.app.preview.Level
import com.htmlplayforge.app.settings.AppTheme
import com.htmlplayforge.app.settings.LayoutModeManager
import com.htmlplayforge.app.settings.SettingsActivity
import com.htmlplayforge.app.settings.ThemeManager
import com.htmlplayforge.app.ui.CreateDocContract
import com.htmlplayforge.app.ui.EditorView
import com.htmlplayforge.app.ui.FlipLayoutView
import com.htmlplayforge.app.ui.OnboardingActivity
import com.htmlplayforge.app.ui.PaneLayout
import com.htmlplayforge.app.ui.PreviewView
import com.htmlplayforge.app.ui.TabBarView
import com.htmlplayforge.app.utils.Async
import com.htmlplayforge.app.utils.Prefs
import com.htmlplayforge.app.utils.Ui
import com.htmlplayforge.app.utils.WarningDialog
import java.io.File

/** The one main screen: top bar, editor and preview. File actions live in ProjectActions. */
class MainActivity : AppCompatActivity() {
    lateinit var fm: FileManager
    lateinit var editorView: EditorView
    lateinit var preview: PreviewView
    lateinit var appTheme: AppTheme
    private lateinit var pane: PaneLayout
    private lateinit var root: LinearLayout
    private lateinit var content: FrameLayout
    private lateinit var topBar: LinearLayout
    private lateinit var tabBar: TabBarView
    private lateinit var fileNameView: TextView
    private lateinit var dirtyDot: View
    private lateinit var runBtn: TextView
    private lateinit var actions: ProjectActions
    private var shownMode = ""
    private val tabManager = TabManager()

    var projectDir: File? = null
    var currentFile: File? = null
    var dirty = false
    private var hasRun = false
    private var lintLines: Set<Int> = emptySet()
    private val runtimeLines = HashSet<Int>()

    // result launchers (must be created before the activity starts)
    var pendingCreate: ((Uri) -> Unit)? = null
    var pendingOpen: ((Uri) -> Unit)? = null
    val createDoc = registerForActivityResult(CreateDocContract()) { uri ->
        val a = pendingCreate; pendingCreate = null
        if (uri != null && a != null) a(uri)
    }
    val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val a = pendingOpen; pendingOpen = null
        if (uri != null && a != null) a(uri)
    }

    private val liveRunnable = Runnable { runPreview(fromRun = false) }
    private val autosaveRunnable = object : Runnable {
        override fun run() {
            if (Prefs.autoSave) autosaveAllTabs()
            Ui.post(Prefs.autoSaveSeconds * 1000L, this)
        }
    }

    /** Silently writes every dirty, saved-before tab to disk (not just the one you are looking at). */
    private fun autosaveAllTabs() {
        syncActiveTabToModel()
        for (t in tabManager.tabs) {
            val f = t.file ?: continue
            if (!t.dirty) continue
            val snapshot = t.text
            Async.run({ fm.writeText(f, snapshot) }) { r ->
                r.onSuccess {
                    if (t.text == snapshot) t.dirty = false
                    if (t === tabManager.active) { dirty = false; refreshTitle() } else rebuildTabBar()
                }
            }
        }
    }

    // ------------------------------------------------------------ create
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fm = StorageHelper.fileManager(this)
        appTheme = ThemeManager.current()
        ThemeManager.styleWindow(this)
        actions = ProjectActions(this)

        editorView = EditorView(this)
        preview = PreviewView(this)
        buildScreen()
        editorView.onChange = { onEditorChanged() }
        preview.onEntryClick = { jumpTo(it) }
        preview.onConsoleEntry = { onConsole(it) }
        preview.onCopy = { editorView.copyAll() }
        preview.onLoadingChanged = { loading -> runBtn.text = if (loading) "Reload" else "Run" }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { handleBack() }
        })

        if (!Prefs.onboardingDone) startActivity(Intent(this, OnboardingActivity::class.java))
        loadInitial(savedInstanceState)
    }

    private fun buildScreen() {
        root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        Ui.applyInsets(root)

        topBar = LinearLayout(this)
        topBar.orientation = LinearLayout.HORIZONTAL
        topBar.gravity = Gravity.CENTER_VERTICAL
        topBar.setPadding(0, 0, 0, 0)
        val menu = Ui.iconButton(this, R.drawable.ic_menu, appTheme.text, "Menu") { }
        menu.setOnClickListener { showMenu(menu) }
        topBar.addView(menu)
        dirtyDot = Ui.dot(this, appTheme.accent)
        dirtyDot.visibility = View.GONE
        topBar.addView(dirtyDot)
        fileNameView = TextView(this)
        fileNameView.textSize = 16f
        fileNameView.maxLines = 1
        fileNameView.ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        topBar.addView(fileNameView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        runBtn = TextView(this)
        runBtn.text = "Run"
        runBtn.textSize = 15f
        runBtn.gravity = Gravity.CENTER
        runBtn.setTextColor(0xFFFFFFFF.toInt())
        val play = ContextCompat.getDrawable(this, R.drawable.ic_play)?.mutate()
        if (play != null) {
            play.setTint(0xFFFFFFFF.toInt())
            val s = Ui.dp(this, 20)
            play.setBounds(0, 0, s, s)
            runBtn.setCompoundDrawablesRelative(play, null, null, null)
        }
        runBtn.compoundDrawablePadding = Ui.dp(this, 4)
        runBtn.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 16), 0)
        runBtn.setOnClickListener { runPreview(fromRun = true) }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 36))
        lp.marginEnd = Ui.dp(this, 10)
        topBar.addView(runBtn, lp)
        root.addView(topBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        tabBar = TabBarView(this)
        tabBar.applyTheme(appTheme)
        root.addView(tabBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 30)))

        content = FrameLayout(this)
        root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        attachLayout()
        applyThemeColors()
    }

    private fun attachLayout() {
        if (::pane.isInitialized) { pane.detach(); content.removeView(pane.root) }
        pane = if (LayoutModeManager.isFlip) FlipLayoutView(this) else com.htmlplayforge.app.ui.SplitLayoutView(this)
        shownMode = Prefs.layoutMode
        pane.setContent(editorView, preview)
        pane.onReload = { runPreview(fromRun = false) }
        pane.onConsoleToggle = {
            preview.isConsoleVisible = !preview.isConsoleVisible
            Prefs.showConsole = preview.isConsoleVisible
        }
        pane.onBackToEditor = { pane.showEditor() }
        content.addView(pane.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        pane.applyTheme(appTheme)
    }

    private fun applyThemeColors() {
        root.setBackgroundColor(appTheme.bg)
        topBar.setBackgroundColor(appTheme.bg)
        fileNameView.setTextColor(appTheme.text)
        runBtn.background = Ui.roundBackground(appTheme.accent, 18, this)
        for (i in 0 until topBar.childCount) {
            val v = topBar.getChildAt(i)
            if (v is android.widget.ImageButton) v.imageTintList = android.content.res.ColorStateList.valueOf(appTheme.text)
        }
    }

    private fun applyAll() {
        appTheme = ThemeManager.current()
        ThemeManager.styleWindow(this)
        applyThemeColors()
        tabBar.applyTheme(appTheme)
        rebuildTabBar()
        editorView.applyTheme(appTheme)
        editorView.applyPrefs()
        preview.applyTheme(appTheme)
        preview.applySettings()
        if (shownMode != Prefs.layoutMode) attachLayout() else pane.applyTheme(appTheme)
    }

    // -------------------------------------------------------------- tabs
    private fun rebuildTabBar() {
        tabBar.render(tabManager.tabs, tabManager.activeIndex, onTap = { i -> switchTab(i) }, onClose = { i -> closeTab(i) })
    }

    /** Copies the live editor state back into the tab that is currently showing. */
    private fun syncActiveTabToModel() {
        val t = tabManager.active ?: return
        t.text = editorView.text
        t.cursor = editorView.currentCursor()
        t.dirty = dirty
    }

    /** Shows whichever tab is now active (after open/switch/close) in the editor and top bar. */
    private fun loadActiveTabIntoUi() {
        val t = tabManager.active ?: return
        currentFile = t.file
        projectDir = t.file?.let { projectOf(it) }
        preview.setProjectRoot(projectDir)
        preview.clearOverrides()
        editorView.loadTab(t.text, t.file?.name, t.cursor, t.undo)
        dirty = t.dirty
        val f = t.file
        val proj = projectDir
        if (f != null && proj != null) { Prefs.lastProject = proj.name; Prefs.lastFile = fm.relativePath(proj, f) }
        lintLines = emptySet(); runtimeLines.clear(); editorView.setErrorLines(emptySet())
        refreshTitle()
    }

    private fun switchTab(index: Int) {
        if (index == tabManager.activeIndex) return
        syncActiveTabToModel()
        tabManager.switchTo(index)
        loadActiveTabIntoUi()
    }

    private fun closeTab(index: Int) {
        if (index == tabManager.activeIndex) syncActiveTabToModel()
        val tab = tabManager.tabs.getOrNull(index) ?: return
        val proceed = {
            tabManager.close(index)
            if (tabManager.active == null) setUntitled(HELLO) else loadActiveTabIntoUi()
        }
        if (tab.dirty) WarningDialog.confirm(this, WarningDialog.DISCARD, "Close") { proceed() } else proceed()
    }

    /** Used after a rename so the open tab (if any) keeps pointing at the renamed file. */
    fun renameOpenFile(old: File, updated: File) {
        tabManager.renameFile(old, updated)
        if (currentFile?.canonicalPath == old.canonicalPath) currentFile = updated
        refreshTitle()
    }

    /** Used after a Save As / rename of an untitled tab, to attach it to a real file on disk. */
    fun bindActiveTabToFile(target: File) {
        tabManager.active?.file = target
        currentFile = target
        projectDir = projectOf(target)
        Prefs.lastProject = projectDir?.name ?: ""
        Prefs.lastFile = projectDir?.let { fm.relativePath(it, target) } ?: ""
        refreshTitle()
    }

    /** Closes every open tab under [f] (the file itself, or a project folder that was deleted). */
    fun closeFilesUnder(f: File) {
        val wasActivePath = currentFile?.canonicalPath
        tabManager.closeUnder(f)
        if (tabManager.active == null) { setUntitled(HELLO); return }
        val activeStillSame = tabManager.active?.file?.canonicalPath == wasActivePath
        if (!activeStillSame) loadActiveTabIntoUi() else rebuildTabBar()
    }

    // ------------------------------------------------------- loading
    private fun loadInitial(saved: Bundle?) {
        val savedText = saved?.getString("text")
        val savedFile = saved?.getString("file")
        if (saved != null && savedText != null) {
            val f = (if (savedFile != null) File(savedFile) else null)?.takeIf { it.isFile }
            if (f != null) tabManager.open(f, savedText) else tabManager.openUntitled(savedText)
            tabManager.active?.let { it.text = savedText; it.dirty = saved.getBoolean("dirty", false) }
            loadActiveTabIntoUi()
            return
        }
        val last = Prefs.lastFile
        val lastProject = Prefs.lastProject
        if (last.isNotEmpty() && lastProject.isNotEmpty()) {
            val proj = File(fm.root, lastProject)
            val f = fm.resolve(proj, last)
            if (f != null && f.isFile) { openFile(f, 0); return }
        }
        val draft = StorageHelper.draftFile(this)
        if (draft.isFile) {
            Async.run({ draft.readText() }) { r ->
                setUntitled(r.getOrNull() ?: HELLO)
            }
            return
        }
        setUntitled(HELLO)
        Prefs.firstLaunchDone = true
    }

    /** Opens a fresh, file-less tab (used at first launch and when the last tab is closed). */
    fun setUntitled(text: String) {
        val tab = tabManager.openUntitled(text)
        tab.cursor = if (text == "<!DOCTYPE html>\n") text.length else 0
        loadActiveTabIntoUi()
    }

    fun projectOf(f: File): File? {
        val rootPath = fm.root.canonicalPath
        var p: File? = f.canonicalFile
        while (p != null && p.parentFile != null && p.parentFile!!.canonicalPath != rootPath) p = p.parentFile
        return if (p != null && p.parentFile != null) p else null
    }

    /**
     * Opens a file as a tab. [line] > 0 jumps to that line. If the file is already open,
     * switches to that tab instead of reading it again (your unsaved edits stay as they are).
     */
    fun openFile(file: File, line: Int = 0, force: Boolean = false) {
        val already = tabManager.indexOfFile(file)
        if (already >= 0) {
            syncActiveTabToModel()
            tabManager.switchTo(already)
            loadActiveTabIntoUi()
            if (line > 0) editorView.jumpToLine(line)
            pane.showEditor()
            return
        }
        Async.run({ fm.readText(file) }) { r ->
            r.onSuccess { text ->
                syncActiveTabToModel()
                tabManager.open(file, text)
                loadActiveTabIntoUi()
                if (line > 0) editorView.jumpToLine(line)
                pane.showEditor()
                if (pane !is FlipLayoutView && Prefs.livePreview && !hasRun) runPreview(fromRun = false)
            }
            r.onFailure { e -> Ui.toast(this, e.message ?: "Could not open the file") }
        }
    }

    fun ensureProject(): File {
        projectDir?.let { if (it.isDirectory) return it }
        val dir = File(fm.root, fm.uniqueProjectName("My project"))
        dir.mkdirs()
        projectDir = dir
        return dir
    }

    fun refreshTitle() {
        val f = currentFile
        val p = projectDir
        fileNameView.text = if (f != null && p != null) fm.relativePath(p, f) else "Untitled"
        dirtyDot.visibility = if (dirty) View.VISIBLE else View.GONE
        editorView.setSaveStatus(if (dirty) "Unsaved" else "Saved")
        tabManager.active?.dirty = dirty
        if (::tabBar.isInitialized) rebuildTabBar()
    }

    // --------------------------------------------------------- saving
    fun markClean() { dirty = false; refreshTitle() }

    /** Runs [next] after unsaved work is dealt with (saved, or the person agreed to lose it). */
    fun guardUnsaved(next: () -> Unit) {
        if (!dirty) { next(); return }
        if (Prefs.autoSave && currentFile != null) { saveNow(silent = true) { next() }; return }
        WarningDialog.confirm(this, WarningDialog.DISCARD) { next() }
    }

    fun saveNow(silent: Boolean = false, then: (() -> Unit)? = null) {
        val f = currentFile
        if (f == null) {
            writeDraft()
            if (!silent) actions.saveAs()
            then?.invoke()
            return
        }
        val snapshot = editorView.text
        editorView.setSaveStatus("Saving...")
        Async.run({ fm.writeText(f, snapshot) }) { r ->
            r.onSuccess {
                if (editorView.text == snapshot) { dirty = false }
                refreshTitle()
                if (!silent) Ui.toast(this, "Saved")
                then?.invoke()
            }
            r.onFailure { e ->
                editorView.setSaveStatus("Not saved")
                Ui.toast(this, "Could not save: " + (e.message ?: ""))
            }
        }
    }

    /** Best-effort synchronous save of every open tab, used while the app is pausing. */
    private fun saveSync() {
        syncActiveTabToModel()
        try {
            if (Prefs.autoSave) {
                for (t in tabManager.tabs) {
                    val f = t.file
                    if (f != null && t.dirty) { fm.writeText(f, t.text); t.dirty = false }
                }
            }
            if (tabManager.active?.file == null) writeDraft()
        } catch (t: Throwable) { /* best effort while pausing */ }
        dirty = tabManager.active?.dirty ?: dirty
    }

    private fun writeDraft() {
        try { StorageHelper.draftFile(this).writeText(editorView.text) } catch (t: Throwable) { }
    }

    // -------------------------------------------------------- editing
    private fun onEditorChanged() {
        if (!dirty) { dirty = true; refreshTitle() } else editorView.setSaveStatus("Unsaved")
        if (Prefs.livePreview && pane !is FlipLayoutView && hasRun) {
            Ui.cancel(liveRunnable)
            Ui.post(700L, liveRunnable)
        }
    }

    private fun onConsole(e: ConsoleEntry) {
        if (e.level == Level.ERROR && e.line > 0 && e.file != null && e.file == currentRel()) {
            runtimeLines.add(e.line)
            editorView.setErrorLines(lintLines + runtimeLines)
        }
    }

    private fun currentRel(): String? {
        val f = currentFile ?: return "__untitled__.html"
        val p = projectDir ?: return null
        return fm.relativePath(p, f)
    }

    private fun jumpTo(e: ConsoleEntry) {
        val file = e.file ?: return
        if (file == currentRel()) { pane.showEditor(); editorView.jumpToLine(e.line); return }
        val p = projectDir ?: return
        val target = fm.resolve(p, file)
        if (target != null && target.isFile) openFile(target, e.line)
    }

    // ------------------------------------------------------------ run
    private fun runPreview(fromRun: Boolean) {
        if (fromRun && Prefs.autoFormatOnRun && editorView.lang != Lang.PLAIN) {
            val t = editorView.text
            val out = CodeFormatter.format(t, editorView.lang)
            if (out != t) editorView.editor.replaceRange(0, t.length, out)
        }
        if (fromRun && dirty && Prefs.autoSave) saveNow(silent = true)
        val text = editorView.text
        val lang = editorView.lang
        val file = currentFile
        val proj = projectDir
        var entry: String? = null
        val label: String
        runtimeLines.clear()
        if (file != null && proj != null) {
            preview.setProjectRoot(proj)
            preview.clearOverrides()
            val rel = fm.relativePath(proj, file)
            preview.setOverride(rel, text)
            // Other open tabs of the same project: show their unsaved text too, not just what's on disk.
            for (t in tabManager.tabs) {
                val tf = t.file ?: continue
                if (t === tabManager.active || projectOf(tf)?.canonicalPath != proj.canonicalPath) continue
                preview.setOverride(fm.relativePath(proj, tf), t.text)
            }
            label = rel
            entry = if (lang == Lang.HTML) rel
            else if (File(proj, "index.html").isFile) "index.html"
            else fm.firstHtml(proj)?.let { fm.relativePath(proj, it) }
        } else {
            preview.setProjectRoot(null)
            preview.clearOverrides()
            preview.setOverride("__untitled__.html", text)
            label = "__untitled__.html"
            entry = "__untitled__.html"
        }
        hasRun = true
        if (fromRun) { hideKeyboard(); pane.showPreview() }
        if (entry == null) preview.showMessage(NO_PAGE) else preview.load(entry)
        if (fromRun && lang == Lang.HTML && entry == label) {
            val issues = HtmlLint.lint(text)
            preview.showLint(issues, label)
            lintLines = issues.map { it.line }.toSet()
        } else lintLines = emptySet()
        editorView.setErrorLines(lintLines)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(editorView.editor.windowToken, 0)
    }

    // ----------------------------------------------------------- menu
    private fun showMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        val names = listOf(
            "New File", "New Project", "Open File / Project", "Sample Projects", "Save", "Save As",
            "Rename Current File", "Export", "Share Code...", "Settings", "Report Bug", "Donate", "About"
        )
        names.forEachIndexed { i, s -> m.menu.add(0, i, i, s) }
        m.setOnMenuItemClickListener {
            when (it.itemId) {
                0 -> actions.newFile()
                1 -> actions.newProject()
                2 -> actions.openBrowser()
                3 -> actions.samples()
                4 -> saveNow()
                5 -> actions.saveAs()
                6 -> actions.renameCurrent()
                7 -> actions.export()
                8 -> actions.share()
                9 -> startActivity(Intent(this, SettingsActivity::class.java))
                10 -> com.htmlplayforge.app.utils.BugReport.send(this)
                11 -> com.htmlplayforge.app.utils.LinkOpener.open(this, com.htmlplayforge.app.utils.LinkOpener.DONATE)
                12 -> actions.about()
            }
            true
        }
        m.show()
    }

    // ------------------------------------------------------ lifecycle
    private fun handleBack() {
        val p = pane
        if (p is FlipLayoutView && p.isPreviewShown) { p.showEditor(); return }
        syncActiveTabToModel()
        val needsWarning = tabManager.tabs.any { it.dirty && (it.file == null || !Prefs.autoSave) }
        if (needsWarning) {
            WarningDialog.confirm(this, WarningDialog.EXIT, "Exit") { writeDraft(); finish() }
        } else { saveSync(); finish() }
    }

    override fun onResume() {
        super.onResume()
        preview.onResume()
        applyAll()
        Ui.cancel(autosaveRunnable)
        Ui.post(Prefs.autoSaveSeconds * 1000L, autosaveRunnable)
    }

    override fun onPause() {
        preview.onPause()
        Ui.cancel(autosaveRunnable)
        Ui.cancel(liveRunnable)
        saveSync()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val t = editorView.text
        if (t.length <= 150_000) { // never put more than 150,000 characters in the saved state
            outState.putString("text", t)
            outState.putString("file", currentFile?.absolutePath)
            outState.putBoolean("dirty", dirty)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyAll()
    }

    override fun onDestroy() {
        Ui.cancel(autosaveRunnable)
        Ui.cancel(liveRunnable)
        preview.destroy()
        super.onDestroy()
    }

    companion object {
        const val HELLO = "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n" +
            "  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>Hello</title>\n" +
            "</head>\n<body>\n  <h1>Hello, World!</h1>\n  <p>Edit this page, then tap Run.</p>\n</body>\n</html>\n"

        const val NO_PAGE = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" " +
            "content=\"width=device-width, initial-scale=1\"><title>No page</title></head>" +
            "<body style=\"font-family:sans-serif;padding:24px;color:#333\"><h2>No HTML page yet</h2>" +
            "<p>Create a file named index.html with New File, then tap Run.</p></body></html>"
    }
}

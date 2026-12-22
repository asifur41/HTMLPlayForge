package com.htmlplayforge.app

import com.htmlplayforge.app.editor.EditState
import com.htmlplayforge.app.editor.UndoRedoManager
import java.io.File

/**
 * One open file. Holds its own text, cursor, dirty flag and undo history so switching
 * tabs never loses unsaved work. [file] is null for an "Untitled" tab not yet saved anywhere.
 */
class EditorTab(
    var file: File?,
    var text: String,
    var cursor: Int = 0,
    var dirty: Boolean = false,
    val undo: UndoRedoManager = UndoRedoManager()
) {
    val displayName: String get() = file?.name ?: "Untitled"
}

/**
 * Keeps the list of open tabs. Pure bookkeeping, no Android views: MainActivity reads
 * this to decide what the editor and preview should show.
 */
class TabManager(private val maxTabs: Int = 8) {
    val tabs = ArrayList<EditorTab>()
    var activeIndex = -1
        private set

    val active: EditorTab? get() = tabs.getOrNull(activeIndex)

    fun indexOfFile(file: File): Int = tabs.indexOfFirst { it.file?.canonicalPath == file.canonicalPath }

    /** Opens [file] as a new tab (or switches to it if it is already open) and makes it active. */
    fun open(file: File, text: String): EditorTab {
        val existing = indexOfFile(file)
        if (existing >= 0) { activeIndex = existing; return tabs[existing] }
        val tab = EditorTab(file, text)
        tab.undo.reset(EditState(text, 0))
        if (tabs.size >= maxTabs) {
            // Drop the oldest tab that is not dirty; if every tab is dirty, drop the oldest one anyway.
            val drop = tabs.indexOfFirst { !it.dirty }.let { if (it >= 0) it else 0 }
            tabs.removeAt(drop)
            if (activeIndex > drop) activeIndex--
        }
        tabs.add(tab)
        activeIndex = tabs.size - 1
        return tab
    }

    /** Opens a fresh tab not tied to any file ("Untitled"). */
    fun openUntitled(text: String): EditorTab {
        val tab = EditorTab(null, text)
        tab.undo.reset(EditState(text, 0))
        tabs.add(tab)
        activeIndex = tabs.size - 1
        return tab
    }

    fun switchTo(index: Int) { if (index in tabs.indices) activeIndex = index }

    /** Removes the tab at [index]. A neighbour becomes active, or none if the list is now empty. */
    fun close(index: Int) {
        if (index !in tabs.indices) return
        tabs.removeAt(index)
        if (tabs.isEmpty()) { activeIndex = -1; return }
        activeIndex = when {
            activeIndex > index -> activeIndex - 1
            activeIndex == index -> index.coerceAtMost(tabs.size - 1)
            else -> activeIndex
        }
    }

    /** Called after a file is renamed on disk, so its open tab (if any) keeps pointing at it. */
    fun renameFile(old: File, updated: File) {
        tabs.firstOrNull { it.file?.canonicalPath == old.canonicalPath }?.file = updated
    }

    /** Closes any open tab whose file is [file] or lives inside it (used when a file or project is deleted). */
    fun closeUnder(file: File) {
        val path = file.canonicalPath
        var i = 0
        while (i < tabs.size) {
            val f = tabs[i].file
            if (f != null && (f.canonicalPath == path || f.canonicalPath.startsWith(path + File.separator))) close(i)
            else i++
        }
    }
}

package com.htmlplayforge.app.files

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Backs up every project into one ZIP, and restores every project from one. */
object BackupManager {
    enum class Clash { KEEP_BOTH, REPLACE }

    /** Zips the whole projects folder (every project, in one file). */
    fun backupAll(fm: FileManager, out: OutputStream) {
        ZipTools.zipDirectory(fm.root, out)
    }

    /**
     * Restores a backup ZIP made by [backupAll]. Unpacks into [tempDir] first, then copies each
     * top-level project into the real projects folder, using [clash] whenever a project with the
     * same name already exists. Returns how many projects were restored.
     */
    fun restoreAll(fm: FileManager, input: InputStream, tempDir: File, clash: Clash): Int {
        tempDir.deleteRecursively()
        try {
            ZipTools.unzipSafely(input, tempDir)
            var count = 0
            val kids = tempDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
            for (src in kids) {
                var target = File(fm.root, src.name)
                if (target.exists()) {
                    when (clash) {
                        Clash.REPLACE -> fm.delete(target)
                        Clash.KEEP_BOTH -> target = File(fm.root, fm.uniqueProjectName(src.name))
                    }
                }
                fm.copyDir(src, target)
                count++
            }
            return count
        } finally {
            tempDir.deleteRecursively()
        }
    }

    /** Deletes the cache folder (preview share images, temp files). Safe to call any time. */
    fun clearTempFiles(cacheDir: File): Boolean {
        var ok = true
        cacheDir.listFiles()?.forEach { if (!it.deleteRecursively()) ok = false }
        return ok
    }

    /** Deletes every project. Does not touch settings. Used by "Delete all app data". */
    fun deleteAllProjects(fm: FileManager) {
        fm.root.listFiles()?.forEach { fm.delete(it) }
    }
}

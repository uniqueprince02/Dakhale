package com.example.screenshot.model

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

object ScreenshotDraftStorage {

    private const val DRAFT_DIR_NAME = "screenshot_drafts"
    private const val DRAFT_FILE_NAME = "active_draft.json"
    private const val TEMP_DIR_NAME = "screenshot_temp"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun draftDir(context: Context): File =
        File(context.filesDir, DRAFT_DIR_NAME).apply { if (!exists()) mkdirs() }

    fun tempWorkDir(context: Context): File =
        File(context.cacheDir, TEMP_DIR_NAME).apply { if (!exists()) mkdirs() }

    suspend fun saveDraft(
        context: Context,
        draft: ScreenshotProjectDraft
    ) = withContext(Dispatchers.IO) {
        if (draft.pages.isEmpty()) {
            clearDraft(context)
            return@withContext
        }
        val dir = draftDir(context)
        val out = File(dir, DRAFT_FILE_NAME)
        val tmp = File(dir, "$DRAFT_FILE_NAME.tmp")
        tmp.writeText(json.encodeToString(ScreenshotProjectDraft.serializer(), draft))
        tmp.renameTo(out)
    }

    suspend fun loadDraft(context: Context): ScreenshotProjectDraft? = withContext(Dispatchers.IO) {
        val file = File(draftDir(context), DRAFT_FILE_NAME)
        if (!file.exists()) return@withContext null
        runCatching {
            val loaded = json.decodeFromString(ScreenshotProjectDraft.serializer(), file.readText())
            val validPages = loaded.pages.filter { p ->
                p.sourceFilePath.isNotBlank() && File(p.sourceFilePath).exists()
            }
            if (validPages.isEmpty()) null else loaded.copy(
                pages = validPages,
                activePageIndex = loaded.activePageIndex.coerceIn(0, validPages.lastIndex)
            )
        }.getOrNull()
    }

    fun hasSavedDraftSync(context: Context): Boolean {
        val file = File(File(context.filesDir, DRAFT_DIR_NAME), DRAFT_FILE_NAME)
        return file.exists() && file.length() > 16L
    }

    suspend fun clearDraft(context: Context) = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, DRAFT_DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { f ->
                runCatching { f.deleteRecursively() }
            }
        }
    }

    suspend fun cleanupTempFiles(context: Context, maxAgeMs: Long = 2L * 60L * 60L * 1000L) =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - maxAgeMs
            val tmpDir = File(context.cacheDir, TEMP_DIR_NAME)
            if (tmpDir.exists()) {
                tmpDir.listFiles()?.forEach { file ->
                    if (maxAgeMs <= 0L || file.lastModified() < cutoff) {
                        runCatching { file.deleteRecursively() }
                    }
                }
            }
        }
}

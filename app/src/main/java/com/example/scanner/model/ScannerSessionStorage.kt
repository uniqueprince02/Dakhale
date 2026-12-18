package com.example.scanner.model

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object ScannerSessionStorage {

    private const val SNAPSHOT_FILE = "session.json"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getSessionDir(context: Context): File {
        return File(context.filesDir, "scanner_session").apply {
            if (!exists()) mkdirs()
        }
    }

    fun saveSnapshot(
        sessionDir: File,
        pages: List<ScannedPage>,
        selectedPageIndex: Int,
        scanCategoryMode: ScanCategoryMode,
        exportOptions: ScanExportOptions
    ) {
        if (!sessionDir.exists()) sessionDir.mkdirs()
        val snapFile = File(sessionDir, SNAPSHOT_FILE)
        if (pages.isEmpty()) {
            if (snapFile.exists()) snapFile.delete()
            return
        }

        val serializedPages = pages.map { p ->
            SerializedScanPage(
                id = p.id,
                rawFilePath = p.rawFile.absolutePath,
                quad = p.quad,
                lastAutoOrFullQuad = p.lastAutoOrFullQuad,
                userEditedCrop = p.userEditedCrop,
                aspectPreset = p.aspectPreset,
                detectedObjectType = p.detectedObjectType,
                rotationDegrees = p.rotationDegrees,
                filterParams = p.filterParams,
                croppedPreviewPath = p.croppedPreviewFile?.absolutePath,
                enhancedPreviewPath = p.enhancedPreviewFile?.absolutePath,
                fullEnhancedPath = p.fullEnhancedFile?.absolutePath,
                ocrText = p.ocrText,
                widthPx = p.widthPx,
                heightPx = p.heightPx,
                fromGoogleScanner = p.fromGoogleScanner
            )
        }
        val snapshot = ScannerSessionSnapshot(
            updatedAtMs = System.currentTimeMillis(),
            selectedPageIndex = selectedPageIndex.coerceIn(0, pages.lastIndex),
            scanCategoryMode = scanCategoryMode,
            exportFormat = exportOptions.format,
            fileName = exportOptions.fileName,
            pages = serializedPages
        )
        runCatching {
            val tmp = File(sessionDir, "$SNAPSHOT_FILE.tmp")
            tmp.writeText(json.encodeToString(snapshot))
            if (!tmp.renameTo(snapFile)) {
                snapFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }

    fun loadSnapshot(sessionDir: File): Pair<ScannerSessionSnapshot, List<ScannedPage>>? {
        val snapFile = File(sessionDir, SNAPSHOT_FILE)
        if (!snapFile.exists() || snapFile.length() == 0L) return null
        val snapshot = runCatching {
            json.decodeFromString<ScannerSessionSnapshot>(snapFile.readText())
        }.getOrNull() ?: return null

        val pages = snapshot.pages.mapNotNull { sp ->
            val raw = File(sp.rawFilePath)
            if (!raw.exists() || raw.length() == 0L) return@mapNotNull null
            val crop = sp.croppedPreviewPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val enh = sp.enhancedPreviewPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            val fullEnh = sp.fullEnhancedPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            ScannedPage(
                id = sp.id,
                rawFile = raw,
                quad = sp.quad,
                lastAutoOrFullQuad = sp.lastAutoOrFullQuad,
                userEditedCrop = sp.userEditedCrop,
                aspectPreset = sp.aspectPreset,
                detectedObjectType = sp.detectedObjectType,
                rotationDegrees = sp.rotationDegrees,
                filterParams = sp.filterParams,
                croppedPreviewFile = crop,
                enhancedPreviewFile = enh,
                fullEnhancedFile = fullEnh,
                ocrText = sp.ocrText,
                widthPx = sp.widthPx,
                heightPx = sp.heightPx,
                fromGoogleScanner = sp.fromGoogleScanner
            )
        }
        if (pages.isEmpty()) {
            snapFile.delete()
            return null
        }
        return snapshot to pages
    }

    fun clearSessionDir(sessionDir: File) {
        runCatching {
            sessionDir.listFiles()?.forEach { f ->
                if (f.isDirectory) f.deleteRecursively() else f.delete()
            }
        }
    }
}

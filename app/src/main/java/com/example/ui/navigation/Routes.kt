package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object PdfWorkspaceRoute

@Serializable
data object DocxWorkspaceRoute

@Serializable
data object SpreadsheetWorkspaceRoute

@Serializable
data object PptxWorkspaceRoute

@Serializable
data object TextCodeWorkspaceRoute

@Serializable
data object ImageWorkspaceRoute

@Serializable
data class ToolsHubRoute(val initialTool: String = "CONVERT")

@Serializable
data class SettingsRoute(
    val scrollToUpdates: Boolean = false,
    val scrollToNotifications: Boolean = false
)

@Serializable
data class ScannerRoute(val returnToImagesToPdf: Boolean = false)

@Serializable
data object PageComposerRoute

@Serializable
data class PptTemplatesRoute(val openGalleryImmediately: Boolean = false)

@Serializable
data class ScreenshotEditorRoute(val resumeDraft: Boolean = false)

@Serializable
data object ResumeBuilderRoute

@Serializable
data class MicroNotesRoute(
    val filePath: String? = null,
    val uriString: String? = null,
    val displayName: String? = null
)

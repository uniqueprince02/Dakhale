package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AddToQueue
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PostAdd
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class QuickToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

object QuickToolsCatalog {

    val viewerTools = listOf(
        QuickToolItem("RESUME_BUILDER", "Resume Builder", "Templates & PDF export", Icons.Default.Badge),
        QuickToolItem("OPEN_WORD", "Word Editor", "Open & edit DOCX", Icons.Default.Description),
        QuickToolItem("OPEN_EXCEL", "Excel Editor", "Edit XLSX & CSV", Icons.Default.TableChart),
        QuickToolItem("NEW_SHEET", "New Sheet", "Blank workbook", Icons.Default.PostAdd),
        QuickToolItem("OPEN_PPT", "PPT Editor", "Edit PPT & PPTX", Icons.Default.Slideshow),
        QuickToolItem("NEW_PPT", "PPT Creator", "Create new slides", Icons.Default.AddToQueue),
        QuickToolItem("PPT_TEMPLATES", "PPT Templates", "Ready-made decks", Icons.Default.Style)
    )

    val imageAndDesignTools = listOf(
        QuickToolItem("PAGE_COMPOSER", "Page Composer", "A4 layout & collage", Icons.Default.DashboardCustomize),
        QuickToolItem("SCREENSHOT_EDITOR", "Screenshot Editor", "Crop, blur & annotate", Icons.Default.Edit),
        QuickToolItem("IMAGES_TO_PDF", "Images to PDF", "Combine photos to PDF", Icons.Default.PhotoLibrary),
        QuickToolItem("OCR", "Scan Text (OCR)", "Extract text from photo", Icons.Default.DocumentScanner)
    )

    val pdfTools = listOf(
        QuickToolItem("MICRO_NOTES_PRINT", "Micro notes print", "N-up, duplex & booklets", Icons.Default.GridView),
        QuickToolItem("MERGE", "Merge PDF", "Combine multiple PDFs", Icons.Default.CallMerge),
        QuickToolItem("SPLIT", "Split PDF", "Extract or divide pages", Icons.Default.CallSplit),
        QuickToolItem("COMPRESS", "Compress", "Reduce PDF & image size", Icons.Default.Compress),
        QuickToolItem("SIGN", "Sign PDF", "Draw or stamp signature", Icons.Default.Draw),
        QuickToolItem("PROTECT_PDF", "Protect PDF", "Add password lock", Icons.Default.Lock),
        QuickToolItem("UNLOCK_PDF", "Unlock PDF", "Remove PDF password", Icons.Default.LockOpen),
        QuickToolItem("BATCH", "Batch Queue", "Process multiple files", Icons.Default.PlaylistPlay),
        QuickToolItem("DIFF", "Compare Text", "Check file differences", Icons.AutoMirrored.Filled.CompareArrows)
    )

    val converterTools = listOf(
        QuickToolItem("CONVERT_PDF_DOCX", "PDF → Word", "Editable DOCX file", Icons.Default.Description),
        QuickToolItem("CONVERT_DOCX_PDF", "Word → PDF", "DOCX to clean PDF", Icons.Default.PictureAsPdf),
        QuickToolItem("CONVERT_PDF_XLSX", "PDF → Excel", "Tables to XLSX sheet", Icons.Default.TableChart),
        QuickToolItem("CONVERT_XLSX_PDF", "Excel → PDF", "Sheets to clean PDF", Icons.Default.PictureAsPdf),
        QuickToolItem("CONVERT", "All Converters", "PPT & more formats", Icons.Default.SwapHoriz)
    )

    val allTools: List<QuickToolItem> = viewerTools + imageAndDesignTools + pdfTools + converterTools

    private val byId: Map<String, QuickToolItem> = allTools.associateBy { it.id }

    fun findById(id: String): QuickToolItem? = byId[id]
}

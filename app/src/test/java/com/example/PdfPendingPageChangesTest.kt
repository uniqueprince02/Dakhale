package com.example

import com.example.service.OcrService
import com.example.service.PdfService
import com.example.ui.components.FeatureTutorialCatalog
import com.example.ui.components.FeatureTutorialId
import com.example.viewmodel.PdfUiState
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPendingPageChangesTest {

    @Test
    fun unchangedPages_reportNoPendingChanges() {
        val state = PdfUiState(
            pageCount = 2,
            pageOrder = listOf(0, 1),
            pageRotations = emptyMap()
        )
        assertFalse(state.hasPendingPageChanges)
        assertFalse(state.hasAnyPendingEdits)
    }

    @Test
    fun deletedPage_reportsPendingPageChanges() {
        val state = PdfUiState(
            pageCount = 2,
            pageOrder = listOf(0),
            pageRotations = emptyMap()
        )
        assertTrue(state.hasPendingPageChanges)
        assertTrue(state.hasAnyPendingEdits)
    }

    @Test
    fun reorderedPages_reportPendingPageChanges() {
        val state = PdfUiState(
            pageCount = 3,
            pageOrder = listOf(1, 0, 2)
        )
        assertTrue(state.hasPendingPageChanges)
        assertTrue(state.hasAnyPendingEdits)
    }

    @Test
    fun rotatedPage_reportsPendingPageChanges_andFullTurnDoesNot() {
        val rotated = PdfUiState(
            pageCount = 2,
            pageOrder = listOf(0, 1),
            pageRotations = mapOf(0 to 90)
        )
        assertTrue(rotated.hasPendingPageChanges)

        val fullTurn = rotated.copy(pageRotations = mapOf(0 to 360))
        assertFalse(fullTurn.hasPendingPageChanges)
    }

    @Test
    fun applyPageOperations_deletingNineOfTenPages_savesOnePagePdf() = runBlocking {
        val src = File.createTempFile("ten_pages_", ".pdf")
        val out = File.createTempFile("one_page_", ".pdf")
        try {
            PDDocument().use { doc ->
                repeat(10) { doc.addPage(PDPage()) }
                doc.save(src)
            }
            val pdfService = PdfService(OcrService())
            pdfService.applyPageOperations(
                sourceFile = src,
                outputFile = out,
                pageOrderIndices = listOf(0),
                rotations = emptyMap()
            )
            PDDocument.load(out).use { resultDoc ->
                assertEquals(1, resultDoc.numberOfPages)
            }
        } finally {
            src.delete()
            out.delete()
        }
    }

    @Test
    fun featureTutorialCatalog_hasStepsForAllRequestedFeatures() {
        val ids = listOf(
            FeatureTutorialId.IMAGE_COMPRESSOR,
            FeatureTutorialId.PDF_LOCK_UNLOCK,
            FeatureTutorialId.PPT_EDITOR,
            FeatureTutorialId.RESUME_BUILDER,
            FeatureTutorialId.IMAGES_TO_PDF,
            FeatureTutorialId.PAGE_COMPOSER,
            FeatureTutorialId.PDF_EDITOR,
            FeatureTutorialId.PDF_PAGES,
            FeatureTutorialId.MERGE_PDF,
            FeatureTutorialId.CONVERT_TOOLS,
            FeatureTutorialId.SCREENSHOT_EDITOR,
            FeatureTutorialId.MICRO_NOTES
        )
        ids.forEach { id ->
            val spec = FeatureTutorialCatalog.forId(id)
            assertEquals(id, spec.id)
            assertTrue("Expected title for $id", spec.title.isNotBlank())
            assertTrue("Expected steps for $id", spec.steps.size >= 3)
            spec.steps.forEach { step ->
                assertTrue(step.title.isNotBlank())
                assertTrue(step.description.isNotBlank())
            }
        }
    }
}

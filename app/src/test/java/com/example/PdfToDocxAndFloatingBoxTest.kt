package com.example

import com.example.model.BlockAlignment
import com.example.model.RichBlock
import com.example.service.DocxOoxmlEditor
import com.example.service.DocxService
import com.example.service.FloatingBoxDesignPreset
import com.example.service.FloatingTextBoxSpec
import com.example.service.PdfService
import com.example.service.PdfService.PdfExtractedLine
import com.example.service.PdfService.PdfHorizontalRuleHint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipFile

class PdfToDocxAndFloatingBoxTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resumeStylePdfLines_preserveHeaderCenterColorSectionRulesSplitDatesAndSinglePage() = runBlocking {
        val lines = listOf(
            PdfExtractedLine(
                text = "PRATHAP R",
                fontSizePt = 17.5f,
                yPos = 58f,
                minX = 242f,
                maxX = 353f,
                isBold = true,
                textColorHex = "#1D4ED8",
                fontFamilyName = "Sans"
            ),
            PdfExtractedLine(
                text = "B.E. Candidate (Lateral Entry) - Electrical & Electronics Engineering",
                fontSizePt = 9.5f,
                yPos = 74f,
                minX = 148f,
                maxX = 447f,
                textColorHex = "#374151"
            ),
            PdfExtractedLine(
                text = "CAREER OBJECTIVE",
                fontSizePt = 10.5f,
                yPos = 106f,
                minX = 36f,
                maxX = 152f,
                isBold = true,
                textColorHex = "#1D4ED8"
            ),
            PdfExtractedLine(
                text = "To secure an internship opportunity in Electrical and Electronics Engineering where academic knowledge can be applied.",
                fontSizePt = 9.5f,
                yPos = 122f,
                minX = 36f,
                maxX = 556f
            ),
            PdfExtractedLine(
                text = "EDUCATION",
                fontSizePt = 10.5f,
                yPos = 158f,
                minX = 36f,
                maxX = 112f,
                isBold = true,
                textColorHex = "#1D4ED8"
            ),
            PdfExtractedLine(
                text = "Global Academy of Technology, Bangalore",
                fontSizePt = 9.8f,
                yPos = 175f,
                minX = 36f,
                maxX = 278f,
                isBold = true,
                rightAlignedText = "2026 - 2029",
                rightAlignedBold = true,
                rightAlignedColorHex = "#1F1A17"
            ),
            PdfExtractedLine(
                text = "• Probability Distributions Using R - 2025",
                fontSizePt = 9.5f,
                yPos = 210f,
                minX = 42f,
                maxX = 280f
            )
        )
        val rules = listOf(
            PdfHorizontalRuleHint(yPos = 110f, minX = 36f, maxX = 558f, colorHex = "#1D4ED8"),
            PdfHorizontalRuleHint(yPos = 162f, minX = 36f, maxX = 558f, colorHex = "#1D4ED8")
        )

        val blocks = PdfService.mapExtractedLinesToRichBlocks(
            lines = lines,
            pageIndex = 0,
            totalPages = 1,
            imagePaths = emptyList(),
            pageWidthPt = 595f,
            pageHeightPt = 842f,
            horizontalRules = rules,
            includePageMarkerHeaders = false
        )

        assertEquals(BlockAlignment.CENTER, blocks[0].alignment)
        assertEquals("#1D4ED8", blocks[0].textColorHex)
        val eduBlock = blocks.first { it.text == "EDUCATION" }
        assertEquals("#1D4ED8", eduBlock.bottomBorderHex)

        val collegeBlock = blocks.first { it.text.contains("Global Academy") }
        assertEquals("2026 - 2029", collegeBlock.rightAlignedText)

        val docxFile = tempFolder.newFile("resume_converted.docx")
        val mediaDir = tempFolder.newFolder("resume_media")
        val docxService = DocxService()
        docxService.writeDocx(blocks, docxFile)

        ZipFile(docxFile).use { zip ->
            val docXml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertTrue(docXml.contains("<w:jc w:val=\"center\"/>"))
            assertTrue(docXml.contains("<w:color w:val=\"1D4ED8\"/>"))
            assertTrue(docXml.contains("<w:pBdr><w:bottom"))
            assertTrue(docXml.contains("<w:tabs><w:tab w:val=\"right\""))
            assertTrue(docXml.contains("<w:tab/>"))
            assertTrue(docXml.contains("2026 - 2029"))
        }

        val rendered = docxService.renderDocxToHtmlDocument(docxFile, mediaDir, fitLandscape = false, editable = true)
        assertEquals(1, rendered.pageCount)
        assertTrue(rendered.html.contains("data-tab-right=\"1\""))
        assertTrue(rendered.html.contains("justify-content:space-between"))
        assertTrue(rendered.html.contains("border-bottom:"))
    }

    @Test
    fun floatingTextBox_insertUpdateMoveRotateStyleAndDeleteRoundTripsOoxmlAndHtml() = runBlocking {
        val docxFile = tempFolder.newFile("floating_box_doc.docx")
        val mediaDir = tempFolder.newFolder("floating_media")
        val docxService = DocxService()

        docxService.writeDocx(
            blocks = listOf(RichBlock(text = "Base document paragraph")),
            outputFile = docxFile
        )

        val initialSpec = FloatingTextBoxSpec(
            text = "Approved Copy",
            xPt = 84f,
            yPt = 140f,
            widthPt = 210f,
            heightPt = 64f,
            rotationDeg = -15f,
            fontFamily = "Serif",
            fontSizePt = 16f,
            bold = true,
            align = "center",
            textColorHex = FloatingBoxDesignPreset.ACCENT_BANNER.textColorHex,
            fillColorHex = FloatingBoxDesignPreset.ACCENT_BANNER.fillColorHex,
            borderColorHex = "#1F1A17",
            cornerStyle = "roundRect"
        )
        val boxId = DocxOoxmlEditor.insertFloatingTextBox(docxFile, docxFile, afterPId = "p_0", spec = initialSpec)
        assertEquals("box_0", boxId)

        val readBack = DocxOoxmlEditor.readFloatingTextBox(docxFile, boxId)
        assertNotNull(readBack)
        assertEquals("Approved Copy", readBack!!.text)
        assertEquals("Serif", readBack.fontFamily)
        assertEquals(16f, readBack.fontSizePt, 0.5f)
        assertEquals(-15f, readBack.rotationDeg, 0.5f)
        assertEquals("#C4501B", readBack.fillColorHex)
        assertEquals("#FFFFFF", readBack.textColorHex)

        assertTrue(DocxOoxmlEditor.moveFloatingTextBox(docxFile, docxFile, boxId, 130f, 380f))
        val moved = DocxOoxmlEditor.readFloatingTextBox(docxFile, boxId)!!
        assertEquals(130f, moved.xPt, 0.5f)
        assertEquals(380f, moved.yPt, 0.5f)

        assertTrue(
            DocxOoxmlEditor.updateFloatingTextBox(
                docxFile,
                docxFile,
                moved.copy(text = "Updated Badge", fontSizePt = 20f, rotationDeg = 25f, cornerStyle = "ellipse")
            )
        )

        val rendered = docxService.renderDocxToHtmlDocument(docxFile, mediaDir, fitLandscape = false, editable = true)
        assertTrue(rendered.html.contains("data-floating-box-id=\"box_0\""))
        assertTrue(rendered.html.contains("Updated Badge"))
        assertTrue(rendered.html.contains("rotate(25.0deg)"))
        assertTrue(rendered.html.contains("border-radius:999pt"))
        assertTrue(rendered.html.contains("top:380.0pt"))

        assertTrue(DocxOoxmlEditor.deleteFloatingTextBox(docxFile, docxFile, boxId))
        assertNull(DocxOoxmlEditor.readFloatingTextBox(docxFile, boxId))
        val afterDeleteHtml = docxService.renderDocxToHtmlDocument(docxFile, mediaDir, fitLandscape = false, editable = true).html
        assertFalse(afterDeleteHtml.contains("Updated Badge"))
    }
}

package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsInfoSliderCatalogTest {

    @Test
    fun catalogHasElevenSlidesWithLatestFeatureFirstAndPageComposerSecond() {
        val slides = ToolsInfoSliderCatalog.slides
        assertEquals(11, slides.size)
        assertEquals(
            listOf(
                "micro_notes_print",
                "page_composer",
                "resume_builder",
                "word_viewer",
                "excel_editor",
                "pdf_security",
                "ppt_all_in_one",
                "screenshot_editor",
                "pdf_merge_compress",
                "ocr_and_sign",
                "images_and_converters"
            ),
            slides.map { it.id }
        )
    }

    @Test
    fun onlyFirstSlideCarriesNewBadgeAndPreviousFeatureBecomesOld() {
        val slides = ToolsInfoSliderCatalog.slides
        val newest = slides.first()
        assertEquals("micro_notes_print", newest.id)
        assertEquals("NEW", newest.badgeText)
        assertEquals(listOf("MICRO_NOTES_PRINT"), newest.actions.map { it.toolId })

        val newBadgeSlides = slides.filter { it.badgeText == "NEW" }
        assertEquals(1, newBadgeSlides.size)

        val resume = slides.first { it.id == "resume_builder" }
        assertEquals(null, resume.badgeText)
    }

    @Test
    fun pageComposerIsSecondSlide() {
        val pageComposer = ToolsInfoSliderCatalog.slides[1]
        assertEquals("page_composer", pageComposer.id)
        assertEquals("Page Composer", pageComposer.title)
        assertEquals(listOf("PAGE_COMPOSER"), pageComposer.actions.map { it.toolId })
    }

    @Test
    fun pptAllInOneGroupsAllThreeExistingRoutesInSingleSlide() {
        val ppt = ToolsInfoSliderCatalog.slides.first { it.id == "ppt_all_in_one" }
        assertEquals(
            listOf("OPEN_PPT", "NEW_PPT", "PPT_TEMPLATES"),
            ppt.actions.map { it.toolId }
        )
    }

    @Test
    fun allSlideActionToolIdsExistInQuickToolsCatalog() {
        ToolsInfoSliderCatalog.slides.forEach { slide ->
            assertTrue("Slide ${slide.id} must have at least one action", slide.actions.isNotEmpty())
            slide.actions.forEach { action ->
                assertNotNull(
                    "Action toolId ${action.toolId} on slide ${slide.id} must exist in QuickToolsCatalog",
                    QuickToolsCatalog.findById(action.toolId)
                )
            }
        }
    }
}

package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsInfoSliderCatalogTest {

    @Test
    fun catalogHasExactlyTenSlidesInExpectedOrder() {
        val slides = ToolsInfoSliderCatalog.slides
        assertEquals(10, slides.size)
        assertEquals(
            listOf(
                "resume_builder",
                "page_composer",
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
    fun resumeBuilderIsFirstSlideWithNewBadge() {
        val resume = ToolsInfoSliderCatalog.slides.first()
        assertEquals("resume_builder", resume.id)
        assertEquals("NEW", resume.badgeText)
        assertEquals(listOf("RESUME_BUILDER"), resume.actions.map { it.toolId })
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

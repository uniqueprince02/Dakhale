package com.example.model

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSmartToolsTest {

    @Test
    fun defaultsToTwoPermanentAndNewDocNewSlides() {
        val result = HomeSmartToolsResolver.resolveFourHomeTools(emptyMap())
        assertEquals(
            listOf(
                HomeSmartToolsResolver.TOOL_IMAGES_TO_PDF,
                HomeSmartToolsResolver.TOOL_SCREENSHOT_EDITOR,
                HomeSmartToolsResolver.TOOL_NEW_DOC,
                HomeSmartToolsResolver.TOOL_NEW_PPT
            ),
            result
        )
    }

    @Test
    fun swapsDynamicSlotsToMostFrequentWhileKeepingPermanentToolsFixed() {
        val usage = mapOf(
            HomeSmartToolsResolver.TOOL_IMAGES_TO_PDF to ToolUsageStat(count = 50, lastUsedMs = 1000L),
            HomeSmartToolsResolver.TOOL_SCREENSHOT_EDITOR to ToolUsageStat(count = 40, lastUsedMs = 900L),
            HomeSmartToolsResolver.TOOL_RESUME_BUILDER to ToolUsageStat(count = 7, lastUsedMs = 500L),
            "MERGE" to ToolUsageStat(count = 4, lastUsedMs = 600L),
            HomeSmartToolsResolver.TOOL_NEW_DOC to ToolUsageStat(count = 2, lastUsedMs = 800L),
            HomeSmartToolsResolver.TOOL_NEW_PPT to ToolUsageStat(count = 1, lastUsedMs = 700L)
        )
        val result = HomeSmartToolsResolver.resolveFourHomeTools(usage)
        assertEquals(
            listOf(
                HomeSmartToolsResolver.TOOL_IMAGES_TO_PDF,
                HomeSmartToolsResolver.TOOL_SCREENSHOT_EDITOR,
                HomeSmartToolsResolver.TOOL_RESUME_BUILDER,
                "MERGE"
            ),
            result
        )
    }

    @Test
    fun fillsSecondDynamicSlotWithDefaultWhenOnlyOneToolUsed() {
        val usage = mapOf(
            HomeSmartToolsResolver.TOOL_NEW_TEXT to ToolUsageStat(count = 3, lastUsedMs = 200L)
        )
        val result = HomeSmartToolsResolver.resolveFourHomeTools(usage)
        assertEquals(
            listOf(
                HomeSmartToolsResolver.TOOL_IMAGES_TO_PDF,
                HomeSmartToolsResolver.TOOL_SCREENSHOT_EDITOR,
                HomeSmartToolsResolver.TOOL_NEW_TEXT,
                HomeSmartToolsResolver.TOOL_NEW_DOC
            ),
            result
        )
    }
}

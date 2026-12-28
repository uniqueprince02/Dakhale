package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class ToolUsageStat(
    val count: Int = 0,
    val lastUsedMs: Long = 0L
)

object HomeSmartToolsResolver {
    const val TOOL_IMAGES_TO_PDF = "IMAGES_TO_PDF"
    const val TOOL_SCREENSHOT_EDITOR = "SCREENSHOT_EDITOR"
    const val TOOL_NEW_DOC = "NEW_DOC"
    const val TOOL_NEW_PPT = "NEW_PPT"
    const val TOOL_NEW_TEXT = "NEW_TEXT"
    const val TOOL_RESUME_BUILDER = "RESUME_BUILDER"

    /** Permanent slots always displayed in the top row of the 2x2 Home tool grid. */
    val permanentToolIds: List<String> = listOf(
        TOOL_IMAGES_TO_PDF,
        TOOL_SCREENSHOT_EDITOR
    )

    /** Default tools for the bottom 2 dynamic slots before the user uses other tools more frequently. */
    val defaultDynamicToolIds: List<String> = listOf(
        TOOL_NEW_DOC,
        TOOL_NEW_PPT
    )

    /** Eligible swappable tools that can take over the 2 dynamic slots based on usage frequency. */
    val eligibleDynamicToolIds: Set<String> = setOf(
        TOOL_NEW_DOC,
        TOOL_NEW_PPT,
        TOOL_NEW_TEXT,
        TOOL_RESUME_BUILDER,
        "NEW_SHEET",
        "PPT_TEMPLATES",
        "PAGE_COMPOSER",
        "MICRO_NOTES_PRINT",
        "MERGE",
        "SPLIT",
        "COMPRESS",
        "OCR",
        "SIGN",
        "UNLOCK_PDF",
        "PROTECT_PDF",
        "CONVERT_PDF_XLSX",
        "CONVERT_XLSX_PDF",
        "CONVERT_PDF_DOCX",
        "CONVERT_DOCX_PDF",
        "BATCH",
        "DIFF"
    )

    fun defaultFourTools(): List<String> = permanentToolIds + defaultDynamicToolIds

    /**
     * Resolves the exact 4 tool IDs shown in the Home screen 2x2 card grid:
     * - First 2 slots are permanent: Images to PDF, Screenshot Editor.
     * - Last 2 slots default to New Doc & New Slides and automatically swap to
     *   the user's most frequently used eligible tools (ties broken by most recent use).
     */
    fun resolveFourHomeTools(usage: Map<String, ToolUsageStat>): List<String> {
        val rankedUsed = usage.entries
            .asSequence()
            .filter { (id, stat) ->
                id in eligibleDynamicToolIds && stat.count > 0
            }
            .sortedWith(
                compareByDescending<Map.Entry<String, ToolUsageStat>> { it.value.count }
                    .thenByDescending { it.value.lastUsedMs }
                    .thenBy { entry ->
                        val defIdx = defaultDynamicToolIds.indexOf(entry.key)
                        if (defIdx >= 0) defIdx else Int.MAX_VALUE
                    }
            )
            .map { it.key }
            .distinct()
            .take(2)
            .toMutableList()

        for (fallbackId in defaultDynamicToolIds) {
            if (rankedUsed.size >= 2) break
            if (fallbackId !in rankedUsed) {
                rankedUsed.add(fallbackId)
            }
        }

        return permanentToolIds + rankedUsed.take(2)
    }
}

package com.example.screenshot.model

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.util.concurrent.ConcurrentHashMap

data class ScreenshotFontMeta(
    val id: String,
    val displayName: String,
    val category: String,
    val resId: Int?
)

object ScreenshotFonts {

    val CATALOG: List<ScreenshotFontMeta> = listOf(
        ScreenshotFontMeta("roboto", "Roboto", "Sans", R.font.roboto),
        ScreenshotFontMeta("inter", "Inter", "UI Sans", R.font.inter),
        ScreenshotFontMeta("noto_sans", "Noto Sans", "Clean", R.font.noto_sans),
        ScreenshotFontMeta("plus_jakarta", "Jakarta Sans", "Modern", R.font.plus_jakarta_sans),
        ScreenshotFontMeta("poppins", "Poppins", "Geometric", R.font.poppins),
        ScreenshotFontMeta("montserrat", "Montserrat", "Display", R.font.montserrat),
        ScreenshotFontMeta("noto_serif", "Noto Serif", "Serif", R.font.noto_serif),
        ScreenshotFontMeta("lora", "Lora", "Editorial", R.font.lora),
        ScreenshotFontMeta("playfair", "Playfair", "Classic", R.font.playfair_display),
        ScreenshotFontMeta("jetbrains_mono", "JetBrains Mono", "Mono", R.font.jetbrains_mono),
        ScreenshotFontMeta("noto_devanagari", "Noto Devanagari", "Indic", R.font.noto_sans_devanagari),
        ScreenshotFontMeta("noto_kannada", "Noto Kannada", "Indic", R.font.noto_sans_kannada),
        ScreenshotFontMeta("noto_tamil", "Noto Tamil", "Indic", R.font.noto_sans_tamil),
        ScreenshotFontMeta("noto_telugu", "Noto Telugu", "Indic", R.font.noto_sans_telugu),
        ScreenshotFontMeta("noto_arabic", "Noto Arabic", "Arabic", R.font.noto_sans_arabic),
        ScreenshotFontMeta("noto_sc", "Noto Sans SC", "Chinese", R.font.noto_sans_sc),
        ScreenshotFontMeta("noto_jp", "Noto Sans JP", "Japanese", R.font.noto_sans_jp),
        ScreenshotFontMeta("noto_kr", "Noto Sans KR", "Korean", R.font.noto_sans_kr)
    )

    private val byId = CATALOG.associateBy { it.id }
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    fun metaForId(id: String?): ScreenshotFontMeta = byId[id] ?: CATALOG.first()

    fun fontFamilyFor(id: String?): FontFamily {
        val meta = metaForId(id)
        val resId = meta.resId ?: return FontFamily.SansSerif
        return FontFamily(Font(resId))
    }

    fun resolveTypeface(
        context: Context?,
        fontId: String?,
        bold: Boolean,
        italic: Boolean
    ): Typeface {
        val meta = metaForId(fontId)
        val style = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val base = if (context != null && meta.resId != null) {
            typefaceCache.getOrPut(meta.id) {
                runCatching { ResourcesCompat.getFont(context, meta.resId) }.getOrNull()
                    ?: fallbackTypeface(meta.id)
            }
        } else {
            fallbackTypeface(meta.id)
        }
        return Typeface.create(base, style)
    }

    fun recommendFontForText(
        text: String,
        scriptLanguage: ScreenshotScriptLanguage = ScreenshotScriptLanguage.AUTO
    ): String {
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x0900..0x097F -> return "noto_devanagari"
                code in 0x0C80..0x0CFF -> return "noto_kannada"
                code in 0x0B80..0x0BFF -> return "noto_tamil"
                code in 0x0C00..0x0C7F -> return "noto_telugu"
                code in 0x0600..0x06FF -> return "noto_arabic"
                code in 0xAC00..0xD7AF || code in 0x1100..0x11FF -> return "noto_kr"
                code in 0x3040..0x30FF -> return "noto_jp"
                code in 0x4E00..0x9FFF -> return "noto_sc"
            }
        }
        return when (scriptLanguage) {
            ScreenshotScriptLanguage.DEVANAGARI -> "noto_devanagari"
            ScreenshotScriptLanguage.KANNADA -> "noto_kannada"
            ScreenshotScriptLanguage.TAMIL -> "noto_tamil"
            ScreenshotScriptLanguage.TELUGU -> "noto_telugu"
            ScreenshotScriptLanguage.ARABIC -> "noto_arabic"
            ScreenshotScriptLanguage.CHINESE -> "noto_sc"
            ScreenshotScriptLanguage.JAPANESE -> "noto_jp"
            ScreenshotScriptLanguage.KOREAN -> "noto_kr"
            else -> "roboto"
        }
    }

    private fun fallbackTypeface(fontId: String): Typeface = when {
        fontId.contains("mono") -> Typeface.MONOSPACE
        fontId.contains("serif") || fontId == "lora" || fontId == "playfair" -> Typeface.SERIF
        else -> Typeface.SANS_SERIF
    }
}

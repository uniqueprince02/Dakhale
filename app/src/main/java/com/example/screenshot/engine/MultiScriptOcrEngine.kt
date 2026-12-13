package com.example.screenshot.engine

import android.graphics.Bitmap
import com.example.screenshot.model.DetectedTextBlock
import com.example.screenshot.model.DetectedWordBox
import com.example.screenshot.model.ExtractedParagraph
import com.example.screenshot.model.ScreenshotScriptLanguage
import com.example.screenshot.model.ScreenshotTextAlign
import com.example.screenshot.model.SensitiveKind
import com.example.screenshot.model.SensitiveMatch
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class TextCleanupAction(val label: String) {
    REMOVE_LINE_BREAKS("Remove line breaks"),
    JOIN_HYPHENATED("Join hyphenated words"),
    FIX_SPACING("Fix spacing"),
    UPPERCASE("UPPERCASE"),
    LOWERCASE("lowercase"),
    TITLE_CASE("Title Case")
}

data class OcrDetectionOutput(
    val blocks: List<DetectedTextBlock>,
    val paragraphs: List<ExtractedParagraph>,
    val tables: List<List<List<String>>>,
    val note: String? = null
)

class MultiScriptOcrEngine(
    private val appearanceEngine: TextInpaintAndRenderEngine = TextInpaintAndRenderEngine()
) {
    private val latinClient: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }
    private val devanagariClient: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }
    private val chineseClient: TextRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }
    private val japaneseClient: TextRecognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }
    private val koreanClient: TextRecognizer by lazy {
        TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
    }

    suspend fun detectTextAndLayout(
        bitmap: Bitmap,
        language: ScreenshotScriptLanguage = ScreenshotScriptLanguage.AUTO,
        onProgress: ((progress: Float, partialBlocks: List<DetectedTextBlock>) -> Unit)? = null
    ): OcrDetectionOutput = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()

        // Downscale oversized screenshots cleanly for snappy detection while scaling boxes back to source pixels
        val maxDetectSide = 1600
        val longSide = max(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scale = if (longSide > maxDetectSide) maxDetectSide.toFloat() / longSide else 1f
        val detectBitmap = if (scale < 0.999f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(64),
                (bitmap.height * scale).toInt().coerceAtLeast(64),
                true
            )
        } else {
            bitmap
        }
        val invScale = 1f / scale

        var note: String? = null
        val recognizerList: List<Pair<ScreenshotScriptLanguage, TextRecognizer>> = when (language) {
            ScreenshotScriptLanguage.LATIN -> listOf(language to latinClient)
            ScreenshotScriptLanguage.DEVANAGARI -> listOf(language to devanagariClient)
            ScreenshotScriptLanguage.CHINESE -> listOf(language to chineseClient)
            ScreenshotScriptLanguage.JAPANESE -> listOf(language to japaneseClient)
            ScreenshotScriptLanguage.KOREAN -> listOf(language to koreanClient)
            ScreenshotScriptLanguage.KANNADA,
            ScreenshotScriptLanguage.TAMIL,
            ScreenshotScriptLanguage.TELUGU,
            ScreenshotScriptLanguage.ARABIC -> {
                note = "On-device offline OCR supports Latin, Devanagari, Chinese, Japanese, and Korean; use Add Text / Replace with bundled ${language.shortLabel} fonts for ${language.shortLabel} edits."
                listOf(ScreenshotScriptLanguage.LATIN to latinClient)
            }
            ScreenshotScriptLanguage.AUTO -> listOf(ScreenshotScriptLanguage.LATIN to latinClient)
        }

        val collectedBlocks = mutableListOf<DetectedTextBlock>()
        try {
            val inputImage = InputImage.fromBitmap(detectBitmap, 0)
            for ((idx, pair) in recognizerList.withIndex()) {
                coroutineContext.ensureActive()
                val visionText = runRecognizer(pair.second, inputImage)
                val parsed = convertVisionText(
                    visionText = visionText,
                    sourceBitmap = bitmap,
                    invScale = invScale,
                    language = pair.first
                )
                mergeUniqueBlocks(collectedBlocks, parsed)
                onProgress?.invoke(
                    0.35f + (idx + 1f) / recognizerList.size * 0.45f,
                    collectedBlocks.toList()
                )
            }

            // In Auto mode, if Latin produced sparse text or garbled high-variance glyphs, probe Devanagari too
            if (language == ScreenshotScriptLanguage.AUTO && collectedBlocks.size < 3) {
                coroutineContext.ensureActive()
                val devText = runRecognizer(devanagariClient, inputImage)
                val devParsed = convertVisionText(
                    visionText = devText,
                    sourceBitmap = bitmap,
                    invScale = invScale,
                    language = ScreenshotScriptLanguage.DEVANAGARI
                )
                mergeUniqueBlocks(collectedBlocks, devParsed)
            }
        } finally {
            if (detectBitmap !== bitmap && !detectBitmap.isRecycled) {
                detectBitmap.recycle()
            }
        }

        val ordered = orderBlocksAndAssignColumns(collectedBlocks)
        val paragraphs = reconstructReadingOrder(ordered)
        val tables = detectTables(ordered)
        onProgress?.invoke(1f, ordered)
        OcrDetectionOutput(blocks = ordered, paragraphs = paragraphs, tables = tables, note = note)
    }

    private suspend fun runRecognizer(recognizer: TextRecognizer, image: InputImage): Text =
        suspendCancellableCoroutine { cont ->
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { exc ->
                    if (cont.isActive) cont.resumeWithException(exc)
                }
        }

    private fun convertVisionText(
        visionText: Text,
        sourceBitmap: Bitmap,
        invScale: Float,
        language: ScreenshotScriptLanguage
    ): List<DetectedTextBlock> {
        val out = mutableListOf<DetectedTextBlock>()
        val imgW = sourceBitmap.width.toFloat()
        val imgH = sourceBitmap.height.toFloat()

        for (block in visionText.textBlocks) {
            val blockBox = block.boundingBox
            val blockMidX = blockBox?.exactCenterX()?.times(invScale)
            for (line in block.lines) {
                val rect = line.boundingBox ?: continue
                val txt = line.text.trim()
                if (txt.isEmpty()) continue
                val l = (rect.left * invScale).coerceIn(0f, imgW - 2f)
                val t = (rect.top * invScale).coerceIn(0f, imgH - 2f)
                val r = (rect.right * invScale).coerceIn(l + 2f, imgW)
                val b = (rect.bottom * invScale).coerceIn(t + 2f, imgH)

                val words = line.elements.mapNotNull { el ->
                    val er = el.boundingBox ?: return@mapNotNull null
                    val wt = el.text.trim()
                    if (wt.isEmpty()) return@mapNotNull null
                    DetectedWordBox(
                        text = wt,
                        left = (er.left * invScale).coerceIn(0f, imgW - 1f),
                        top = (er.top * invScale).coerceIn(0f, imgH - 1f),
                        right = (er.right * invScale).coerceIn(1f, imgW),
                        bottom = (er.bottom * invScale).coerceIn(1f, imgH)
                    )
                }

                val appearance = appearanceEngine.analyzeBlockAppearance(
                    bitmap = sourceBitmap,
                    leftPx = l,
                    topPx = t,
                    rightPx = r,
                    bottomPx = b,
                    text = txt,
                    scriptLanguage = language
                )

                val inferredAlign = if (blockBox != null && blockMidX != null && abs((l + r) * 0.5f - blockMidX) < 18f &&
                    block.lines.size > 1
                ) {
                    ScreenshotTextAlign.CENTER
                } else {
                    appearance.estimatedAlign
                }

                out.add(
                    DetectedTextBlock(
                        originalText = txt,
                        left = l,
                        top = t,
                        right = r,
                        bottom = b,
                        angleDeg = line.angle,
                        words = words,
                        estimatedFontSizePx = appearance.estimatedFontSizePx,
                        estimatedTextColorArgb = appearance.estimatedTextColorArgb,
                        estimatedBold = appearance.estimatedBold,
                        estimatedItalic = appearance.estimatedItalic,
                        estimatedAlign = inferredAlign,
                        estimatedFontId = appearance.estimatedFontId,
                        inpaintSample = appearance.inpaintSample
                    )
                )
            }
        }
        return out
    }

    private fun mergeUniqueBlocks(
        dest: MutableList<DetectedTextBlock>,
        incoming: List<DetectedTextBlock>
    ) {
        for (item in incoming) {
            val dup = dest.any { existing ->
                iou(existing, item) > 0.55f
            }
            if (!dup) dest.add(item)
        }
    }

    private fun iou(a: DetectedTextBlock, b: DetectedTextBlock): Float {
        val il = max(a.left, b.left)
        val it = max(a.top, b.top)
        val ir = min(a.right, b.right)
        val ib = min(a.bottom, b.bottom)
        if (ir <= il || ib <= it) return 0f
        val inter = (ir - il) * (ib - it)
        val union = (a.width * a.height) + (b.width * b.height) - inter
        return if (union > 0f) inter / union else 0f
    }

    /**
     * Groups detected line boxes into vertical reading columns and paragraphs in human reading order.
     */
    fun orderBlocksAndAssignColumns(blocks: List<DetectedTextBlock>): List<DetectedTextBlock> {
        if (blocks.isEmpty()) return emptyList()
        val sortedY = blocks.sortedWith(compareBy({ it.top }, { it.left }))
        val maxX = sortedY.maxOf { it.right }.coerceAtLeast(100f)

        // Detect persistent two-column valley in the middle 30%..70% horizontal zone
        var bestSplitX: Float? = null
        var minCrossings = Int.MAX_VALUE
        val candidateSplits = 9
        for (k in 1..candidateSplits) {
            val sx = maxX * (0.34f + (k / (candidateSplits + 1f)) * 0.32f)
            val crossings = sortedY.count { b -> b.left < sx && b.right > sx && b.width < maxX * 0.65f }
            val leftCnt = sortedY.count { it.right <= sx }
            val rightCnt = sortedY.count { it.left >= sx }
            if (crossings == 0 && leftCnt >= 2 && rightCnt >= 2 && crossings < minCrossings) {
                minCrossings = crossings
                bestSplitX = sx
            }
        }

        val withCols = if (bestSplitX != null) {
            sortedY.map { b ->
                val col = when {
                    b.right <= bestSplitX -> 0
                    b.left >= bestSplitX -> 1
                    else -> 2 // full-width header/footer spanning across columns
                }
                b.copy(columnIndex = col)
            }
        } else {
            sortedY.map { it.copy(columnIndex = 0) }
        }

        // Group reading order: column-by-column inside body, keeping Y order within each column
        val ordered = withCols.sortedWith(
            compareBy<DetectedTextBlock> { if (it.columnIndex == 2) -1 else it.columnIndex }
                .thenBy { it.top }
                .thenBy { it.left }
        )

        var paraId = 0
        val out = ArrayList<DetectedTextBlock>(ordered.size)
        for (i in ordered.indices) {
            val cur = ordered[i]
            if (i > 0) {
                val prev = ordered[i - 1]
                val sameCol = prev.columnIndex == cur.columnIndex
                val lineGap = cur.top - prev.bottom
                val avgH = (prev.height + cur.height) * 0.5f
                if (!sameCol || lineGap > avgH * 1.15f) {
                    paraId++
                }
            }
            out.add(cur.copy(paragraphGroupId = paraId))
        }
        return out
    }

    fun reconstructReadingOrder(blocks: List<DetectedTextBlock>): List<ExtractedParagraph> {
        if (blocks.isEmpty()) return emptyList()
        return blocks
            .groupBy { it.paragraphGroupId }
            .entries
            .sortedBy { it.key }
            .map { (id, grp) ->
                val text = grp.joinToString("\n") { it.originalText }
                ExtractedParagraph(
                    id = id,
                    text = text,
                    columnIndex = grp.first().columnIndex,
                    blockIds = grp.map { it.id }
                )
            }
    }

    /**
     * Detects tabular grids where multiple rows share consistent X-column anchors.
     */
    fun detectTables(blocks: List<DetectedTextBlock>): List<List<List<String>>> {
        if (blocks.size < 4) return emptyList()
        val ySorted = blocks.sortedBy { it.centerY }
        val rows = mutableListOf<MutableList<DetectedTextBlock>>()
        for (blk in ySorted) {
            val matchingRow = rows.lastOrNull()?.takeIf { row ->
                val refY = row.first().centerY
                val tol = max(14f, row.first().height * 0.65f)
                abs(blk.centerY - refY) <= tol
            }
            if (matchingRow != null) {
                matchingRow.add(blk)
            } else {
                rows.add(mutableListOf(blk))
            }
        }
        val multiColRows = rows.filter { it.size >= 2 }.map { row -> row.sortedBy { it.left } }
        if (multiColRows.size < 2) return emptyList()
        val maxCols = multiColRows.maxOf { it.size }.coerceAtMost(8)
        val table = multiColRows.map { row ->
            val cells = row.take(maxCols).map { it.originalText.trim() }.toMutableList()
            while (cells.size < maxCols) cells.add("")
            cells
        }
        return listOf(table)
    }

    fun findMatchingBlockIds(
        blocks: List<DetectedTextBlock>,
        query: String,
        matchCase: Boolean,
        wholeWord: Boolean
    ): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val pattern = buildSearchRegex(q, matchCase, wholeWord)
        return blocks.filter { pattern.containsMatchIn(it.originalText) }.map { it.id }
    }

    fun replaceTextInString(
        input: String,
        find: String,
        replacement: String,
        matchCase: Boolean,
        wholeWord: Boolean
    ): String {
        if (find.isEmpty()) return input
        val pattern = buildSearchRegex(find, matchCase, wholeWord)
        return pattern.replace(input) { replacement }
    }

    private fun buildSearchRegex(query: String, matchCase: Boolean, wholeWord: Boolean): Regex {
        val escaped = Regex.escape(query)
        val expr = if (wholeWord) "\\b$escaped\\b" else escaped
        val opts = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        return Regex(expr, opts)
    }

    fun cleanExtractedText(text: String, action: TextCleanupAction): String {
        return when (action) {
            TextCleanupAction.JOIN_HYPHENATED ->
                text.replace(Regex("([\\p{L}])-\\s*\\n\\s*([\\p{L}])"), "$1$2")
            TextCleanupAction.REMOVE_LINE_BREAKS ->
                text.replace(Regex("(?<!\\n)\\n(?!\\n)"), " ")
                    .replace(Regex(" {2,}"), " ")
                    .trim()
            TextCleanupAction.FIX_SPACING ->
                text.lines().joinToString("\n") { it.replace(Regex("\\s+"), " ").trim() }.trim()
            TextCleanupAction.UPPERCASE -> text.uppercase(Locale.getDefault())
            TextCleanupAction.LOWERCASE -> text.lowercase(Locale.getDefault())
            TextCleanupAction.TITLE_CASE -> Regex("\\S+").replace(text) { m ->
                m.value.lowercase(Locale.getDefault())
                    .replaceFirstChar { ch -> ch.titlecase(Locale.getDefault()) }
            }
        }
    }

    /**
     * Scans detected text blocks on-device for sensitive PII candidates (Email, Phone, Luhn Card,
     * URL, UPI ID, and labeled Names) without logging or storing any scanned text.
     */
    fun detectSensitiveMatches(blocks: List<DetectedTextBlock>): List<SensitiveMatch> {
        val matches = mutableListOf<SensitiveMatch>()
        val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        val upiRegex = Regex("\\b[a-zA-Z0-9._-]{2,}@(okaxis|okicici|okhdfcbank|oksbi|ybl|ibl|axl|paytm|upi|icici|sbi|hdfcbank)\\b", RegexOption.IGNORE_CASE)
        val urlRegex = Regex("(https?://|www\\.)[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/[^\\s]*)?", RegexOption.IGNORE_CASE)
        val phoneRegex = Regex("(\\+?\\d{1,3}[\\s.-]?)?(\\(?\\d{3,4}\\)?[\\s.-]?)?\\d{3}[\\s.-]?\\d{4}")
        val cardRegex = Regex("\\b(?:\\d[ -]*?){13,19}\\b")
        val labeledNameRegex = Regex("^(?:Name|From|To|Recipient|Customer|Sender)\\s*[:\\-]\\s*([A-Z][a-z]+(?:\\s+[A-Z][a-z]+){0,2})$")

        for (blk in blocks) {
            val txt = blk.originalText.trim()
            if (txt.isEmpty()) continue

            fun addCandidate(kind: SensitiveKind, value: String, startChar: Int, endChar: Int) {
                val len = txt.length.coerceAtLeast(1).toFloat()
                val fracL = (startChar / len).coerceIn(0f, 0.92f)
                val fracR = (endChar / len).coerceIn(fracL + 0.06f, 1f)
                val boxL = blk.left + blk.width * fracL
                val boxR = blk.left + blk.width * fracR
                matches.add(
                    SensitiveMatch(
                        kind = kind,
                        matchedText = value,
                        blockId = blk.id,
                        leftPx = boxL,
                        topPx = blk.top,
                        rightPx = boxR,
                        bottomPx = blk.bottom
                    )
                )
            }

            emailRegex.findAll(txt).forEach { m ->
                addCandidate(SensitiveKind.EMAIL, m.value, m.range.first, m.range.last + 1)
            }
            upiRegex.findAll(txt).forEach { m ->
                if (!m.value.contains(".") || m.value.endsWith("@upi", ignoreCase = true)) {
                    addCandidate(SensitiveKind.UPI, m.value, m.range.first, m.range.last + 1)
                }
            }
            urlRegex.findAll(txt).forEach { m ->
                addCandidate(SensitiveKind.URL, m.value, m.range.first, m.range.last + 1)
            }
            cardRegex.findAll(txt).forEach { m ->
                val digits = m.value.filter { it.isDigit() }
                if (digits.length in 13..19 && passesLuhnCheck(digits)) {
                    addCandidate(SensitiveKind.CARD, m.value, m.range.first, m.range.last + 1)
                }
            }
            phoneRegex.findAll(txt).forEach { m ->
                val digits = m.value.filter { it.isDigit() }
                if (digits.length in 10..13 && !passesLuhnCheck(digits)) {
                    addCandidate(SensitiveKind.PHONE, m.value, m.range.first, m.range.last + 1)
                }
            }
            labeledNameRegex.find(txt)?.let { m ->
                val g = m.groups[1]
                if (g != null) {
                    addCandidate(SensitiveKind.NAME, g.value, g.range.first, g.range.last + 1)
                }
            }
        }
        return matches.distinctBy { "${it.blockId}:${it.matchedText}:${it.kind}" }
    }

    fun passesLuhnCheck(digits: String): Boolean {
        if (digits.length < 13) return false
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            val ch = digits[i]
            if (!ch.isDigit()) return false
            var n = ch - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}

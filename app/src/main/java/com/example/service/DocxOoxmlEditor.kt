package com.example.service

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.IdentityHashMap
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.math.roundToLong

@Serializable
data class EditableRunSpec(
    val text: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorHex: String? = null,
    val bgHex: String? = null,
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val linkUrl: String? = null
)

@Serializable
data class EditableParagraphUpdate(
    val pId: String,
    val runs: List<EditableRunSpec> = emptyList(),
    val align: String? = null,
    val listKind: String? = null,
    val indentPt: Float? = null
)

@Serializable
data class EditableParagraphInsert(
    val newId: String,
    val afterId: String,
    val runs: List<EditableRunSpec> = emptyList(),
    val align: String? = null,
    val listKind: String? = null,
    val indentPt: Float? = null
)

@Serializable
data class EditableBatchPatch(
    val updates: List<EditableParagraphUpdate> = emptyList(),
    val inserts: List<EditableParagraphInsert> = emptyList(),
    val deletions: List<String> = emptyList()
)

@Serializable
data class SelectionStyleState(
    val activePId: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val align: String = "left",
    val listKind: String = "none",
    val fontName: String = "Sans",
    val fontSizePt: Float = 11f,
    val colorHex: String = "#1F1A17",
    val highlightHex: String? = null,
    val inTable: Boolean = false,
    val wordCount: Int = 0,
    val charCount: Int = 0
)

@Serializable
enum class FloatingBoxDesignPreset(
    val label: String,
    val fillColorHex: String?,
    val borderColorHex: String?,
    val textColorHex: String,
    val cornerStyle: String,
    val bold: Boolean = false
) {
    WARM_CARD("Warm Card", "#FFF3E0", "#C4501B", "#1F1A17", "roundRect", false),
    GLASS_NOTE("Slate Note", "#F1F5F9", "#64748B", "#0F172A", "roundRect", false),
    ACCENT_BANNER("Accent", "#C4501B", null, "#FFFFFF", "roundRect", true),
    ROYAL_CALLOUT("Royal", "#EFF6FF", "#1D4ED8", "#1E3A8A", "roundRect", false),
    BADGE_PILL("Pill", "#ECFDF5", "#15803D", "#14532D", "ellipse", true),
    OUTLINE_STAMP("Stamp", null, "#1F1A17", "#1F1A17", "rect", true),
    CLEAN_TEXT("Free Text", null, null, "#1F1A17", "rect", false)
}

@Serializable
data class FloatingTextBoxSpec(
    val boxId: String = "",
    val text: String = "Double-tap or edit text",
    val xPt: Float = 42f,
    val yPt: Float = 16f,
    val widthPt: Float = 190f,
    val heightPt: Float = 56f,
    val rotationDeg: Float = 0f,
    val fontFamily: String = "Sans",
    val fontSizePt: Float = 14f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: String = "center",
    val textColorHex: String = "#1F1A17",
    val fillColorHex: String? = "#FFF3E0",
    val borderColorHex: String? = "#C4501B",
    val cornerStyle: String = "roundRect"
)

data class OoxmlBodyIndex(
    val paragraphIds: IdentityHashMap<Element, String>,
    val idToParagraph: LinkedHashMap<String, Element>,
    val tableIds: IdentityHashMap<Element, String>,
    val idToTable: LinkedHashMap<String, Element>,
    val drawingIds: IdentityHashMap<Element, String> = IdentityHashMap(),
    val idToDrawing: LinkedHashMap<String, Element> = LinkedHashMap()
)

data class BatchPatchResult(
    val changed: Boolean,
    val idRemap: Map<String, String> = emptyMap()
)

object DocxOoxmlEditor {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val R_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val WP_NS = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
    private const val A_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val PIC_NS = "http://schemas.openxmlformats.org/drawingml/2006/picture"
    private const val WPS_NS = "http://schemas.microsoft.com/office/word/2010/wordprocessingShape"
    private const val XML_NS = "http://www.w3.org/XML/1998/namespace"
    private const val REL_IMAGE_TYPE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
    private const val REL_HYPERLINK_TYPE = "http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink"

    /**
     * Walks `w:body` in deterministic DOM order to assign stable IDs (`p_0`, `t_0`, `box_0`, ...)
     * shared identically by HTML rendering in [DocxService] and OOXML DOM patching here.
     */
    fun indexBodyElements(body: Element): OoxmlBodyIndex {
        val paragraphIds = IdentityHashMap<Element, String>()
        val idToParagraph = LinkedHashMap<String, Element>()
        val tableIds = IdentityHashMap<Element, String>()
        val idToTable = LinkedHashMap<String, Element>()
        val drawingIds = IdentityHashMap<Element, String>()
        val idToDrawing = LinkedHashMap<String, Element>()
        var pCounter = 0
        var tCounter = 0
        var boxCounter = 0

        fun indexDrawingsInParagraph(p: Element) {
            fun scanContainer(node: Element) {
                val kids = node.childNodes
                for (i in 0 until kids.length) {
                    val child = kids.item(i) as? Element ?: continue
                    when (child.tagName) {
                        "w:drawing" -> {
                            val hasBlip = firstDescendant(child, "a:blip") != null
                            val hasBox = firstDescendant(child, "w:txbxContent") != null || firstDescendant(child, "wps:wsp") != null
                            if (!hasBlip && hasBox) {
                                val bId = "box_${boxCounter++}"
                                drawingIds[child] = bId
                                idToDrawing[bId] = child
                            }
                        }
                        "w:r", "w:hyperlink", "w:ins", "w:smartTag", "w:customXml" -> scanContainer(child)
                        "w:sdt" -> firstChild(child, "w:sdtContent")?.let { scanContainer(it) }
                        "mc:AlternateContent" -> {
                            val choice = firstChild(child, "mc:Choice")
                            val fallback = firstChild(child, "mc:Fallback")
                            if (choice != null && firstDescendant(choice, "w:drawing") != null) {
                                scanContainer(choice)
                            } else if (fallback != null) {
                                scanContainer(fallback)
                            }
                        }
                    }
                }
            }
            scanContainer(p)
        }

        fun visitContainer(parent: Element) {
            val children = parent.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i) as? Element ?: continue
                when (child.tagName) {
                    "w:p" -> {
                        val id = "p_${pCounter++}"
                        paragraphIds[child] = id
                        idToParagraph[id] = child
                        indexDrawingsInParagraph(child)
                    }
                    "w:tbl" -> {
                        val id = "t_${tCounter++}"
                        tableIds[child] = id
                        idToTable[id] = child
                        for (tr in directChildren(child, "w:tr")) {
                            for (tc in directChildren(tr, "w:tc")) {
                                visitContainer(tc)
                            }
                        }
                    }
                    "w:sdt" -> firstChild(child, "w:sdtContent")?.let { visitContainer(it) }
                    "mc:AlternateContent" -> {
                        val choice = firstChild(child, "mc:Choice") ?: firstChild(child, "mc:Fallback")
                        if (choice != null) visitContainer(choice)
                    }
                }
            }
        }

        visitContainer(body)
        return OoxmlBodyIndex(paragraphIds, idToParagraph, tableIds, idToTable, drawingIds, idToDrawing)
    }

    fun applyBatchPatch(
        sourceFile: File,
        outputFile: File,
        patch: EditableBatchPatch
    ): BatchPatchResult {
        if (patch.updates.isEmpty() && patch.inserts.isEmpty() && patch.deletions.isEmpty()) {
            if (sourceFile.absolutePath != outputFile.absolutePath) {
                sourceFile.copyTo(outputFile, overwrite = true)
            }
            return BatchPatchResult(changed = false)
        }

        val entries = loadZipEntries(sourceFile)
        val docXmlBytes = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")

        val doc = parseDom(docXmlBytes)
        val body = firstChild(doc.documentElement, "w:body")
            ?: throw IllegalStateException("Invalid DOCX: missing w:body")

        val index = indexBodyElements(body)
        val idToParagraph = LinkedHashMap(index.idToParagraph)
        val replacements = linkedMapOf<String, ByteArray>()

        // Ensure numbering definitions exist when inserting bullet or numbered lists
        val needsBullet = patch.updates.any { it.listKind == "bullet" } ||
            patch.inserts.any { it.listKind == "bullet" }
        val needsOrdered = patch.updates.any { it.listKind == "number" } ||
            patch.inserts.any { it.listKind == "number" }

        var bulletNumId: String? = null
        var orderedNumId: String? = null
        if (needsBullet || needsOrdered) {
            val (updatedNumberingBytes, bId, oId) = ensureNumberingIds(entries["word/numbering.xml"], needsBullet, needsOrdered)
            bulletNumId = bId
            orderedNumId = oId
            if (updatedNumberingBytes != null) {
                replacements["word/numbering.xml"] = updatedNumberingBytes
                entries["[Content_Types].xml"]?.let { ctBytes ->
                    ensureOverrideContentType(
                        ctBytes,
                        "/word/numbering.xml",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"
                    )?.let { replacements["[Content_Types].xml"] = it }
                }
                entries["word/_rels/document.xml.rels"]?.let { relBytes ->
                    ensureRelationship(
                        relBytes,
                        "http://schemas.openxmlformats.org/officeDocument/2006/relationships/numbering",
                        "numbering.xml",
                        external = false
                    ).first?.let { replacements["word/_rels/document.xml.rels"] = it }
                }
            }
        }

        var relsBytesWorking = replacements["word/_rels/document.xml.rels"]
            ?: entries["word/_rels/document.xml.rels"]
            ?: emptyRelationshipsXml()

        var changed = false

        // 1. Apply updates to existing paragraphs
        for (upd in patch.updates) {
            val pEl = idToParagraph[upd.pId] ?: continue
            val (nextRels, relChanged) = patchParagraphElement(
                doc = doc,
                pEl = pEl,
                runs = upd.runs,
                align = upd.align,
                listKind = upd.listKind,
                indentPt = upd.indentPt,
                bulletNumId = bulletNumId,
                orderedNumId = orderedNumId,
                relsBytes = relsBytesWorking
            )
            if (relChanged) {
                relsBytesWorking = nextRels
                replacements["word/_rels/document.xml.rels"] = nextRels
            }
            changed = true
        }

        // 2. Apply insertions in order (registers newId so chained Enters work cleanly)
        val sectPr = findLastChild(body, "w:sectPr")
        for (ins in patch.inserts) {
            val anchor = idToParagraph[ins.afterId]
            val targetParent = anchor?.parentNode as? Element ?: body
            val newP = doc.createElement("w:p")
            val nextSibling = anchor?.nextSibling
            if (anchor != null && nextSibling != null) {
                targetParent.insertBefore(newP, nextSibling)
            } else if (targetParent === body && sectPr != null) {
                body.insertBefore(newP, sectPr)
            } else {
                targetParent.appendChild(newP)
            }
            val (nextRels, relChanged) = patchParagraphElement(
                doc = doc,
                pEl = newP,
                runs = ins.runs,
                align = ins.align,
                listKind = ins.listKind,
                indentPt = ins.indentPt,
                bulletNumId = bulletNumId,
                orderedNumId = orderedNumId,
                relsBytes = relsBytesWorking
            )
            if (relChanged) {
                relsBytesWorking = nextRels
                replacements["word/_rels/document.xml.rels"] = nextRels
            }
            idToParagraph[ins.newId] = newP
            changed = true
        }

        // 3. Apply deletions (keep at least one empty <w:p> inside <w:tc> / <w:body> per OOXML spec)
        for (delId in patch.deletions) {
            val pEl = idToParagraph[delId] ?: continue
            val parent = pEl.parentNode as? Element ?: continue
            val siblingParas = directChildren(parent, "w:p")
            if (siblingParas.size <= 1) {
                clearEditableContentKeepDrawings(pEl)
            } else {
                parent.removeChild(pEl)
                idToParagraph.remove(delId)
            }
            changed = true
        }

        if (!changed) return BatchPatchResult(changed = false)

        val afterIndex = indexBodyElements(body)
        val remap = linkedMapOf<String, String>()
        for ((oldId, el) in idToParagraph) {
            val canonicalId = afterIndex.paragraphIds[el]
            if (canonicalId != null && canonicalId != oldId) {
                remap[oldId] = canonicalId
            }
        }

        replacements["word/document.xml"] = serializeDom(doc)
        writeZipPreservingEntries(entries, replacements, outputFile)
        return BatchPatchResult(changed = true, idRemap = remap)
    }

    fun insertTableAfter(
        sourceFile: File,
        outputFile: File,
        afterPId: String?,
        rows: Int = 2,
        cols: Int = 2
    ) {
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        val doc = parseDom(docXml)
        val body = firstChild(doc.documentElement, "w:body")
            ?: throw IllegalStateException("Invalid DOCX: missing w:body")
        val index = indexBodyElements(body)
        val anchor = afterPId?.let { index.idToParagraph[it] }

        val tbl = doc.createElement("w:tbl")
        val tblPr = doc.createElement("w:tblPr").apply {
            appendChild(doc.createElement("w:tblW").apply {
                setAttribute("w:w", "5000")
                setAttribute("w:type", "pct")
            })
            val borders = doc.createElement("w:tblBorders")
            for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV")) {
                borders.appendChild(doc.createElement("w:$side").apply {
                    setAttribute("w:val", "single")
                    setAttribute("w:sz", "6")
                    setAttribute("w:space", "0")
                    setAttribute("w:color", "D5CEC6")
                })
            }
            appendChild(borders)
        }
        tbl.appendChild(tblPr)

        val safeCols = cols.coerceIn(1, 8)
        val safeRows = rows.coerceIn(1, 20)
        val colWidthTwips = (9360 / safeCols).coerceAtLeast(600)
        val grid = doc.createElement("w:tblGrid")
        repeat(safeCols) {
            grid.appendChild(doc.createElement("w:gridCol").apply {
                setAttribute("w:w", colWidthTwips.toString())
            })
        }
        tbl.appendChild(grid)

        for (r in 0 until safeRows) {
            val tr = doc.createElement("w:tr")
            for (c in 0 until safeCols) {
                val tc = doc.createElement("w:tc")
                val tcPr = doc.createElement("w:tcPr").apply {
                    appendChild(doc.createElement("w:tcW").apply {
                        setAttribute("w:w", colWidthTwips.toString())
                        setAttribute("w:type", "dxa")
                    })
                    if (r == 0) {
                        appendChild(doc.createElement("w:shd").apply {
                            setAttribute("w:val", "clear")
                            setAttribute("w:color", "auto")
                            setAttribute("w:fill", "F7F3EE")
                        })
                    }
                }
                tc.appendChild(tcPr)
                val cellP = doc.createElement("w:p")
                val cellRun = doc.createElement("w:r")
                if (r == 0) {
                    cellRun.appendChild(doc.createElement("w:rPr").apply {
                        appendChild(doc.createElement("w:b"))
                    })
                }
                val txt = doc.createElement("w:t").apply {
                    textContent = if (r == 0) "Header ${c + 1}" else "Cell ${r},${c + 1}"
                }
                cellRun.appendChild(txt)
                cellP.appendChild(cellRun)
                tc.appendChild(cellP)
                tr.appendChild(tc)
            }
            tbl.appendChild(tr)
        }

        insertElementIntoBodyAfter(doc, body, anchor, tbl)
        writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)
    }

    fun insertHorizontalRuleAfter(
        sourceFile: File,
        outputFile: File,
        afterPId: String?
    ) {
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        val doc = parseDom(docXml)
        val body = firstChild(doc.documentElement, "w:body")
            ?: throw IllegalStateException("Invalid DOCX: missing w:body")
        val index = indexBodyElements(body)
        val anchor = afterPId?.let { index.idToParagraph[it] }

        val hrP = doc.createElement("w:p").apply {
            appendChild(doc.createElement("w:pPr").apply {
                appendChild(doc.createElement("w:pBdr").apply {
                    appendChild(doc.createElement("w:bottom").apply {
                        setAttribute("w:val", "single")
                        setAttribute("w:sz", "12")
                        setAttribute("w:space", "1")
                        setAttribute("w:color", "C4501B")
                    })
                })
            })
        }
        insertElementIntoBodyAfter(doc, body, anchor, hrP)
        writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)
    }

    fun insertImageAfter(
        sourceFile: File,
        outputFile: File,
        afterPId: String?,
        imageFile: File,
        widthPercent: Int = 75,
        isSignature: Boolean = false
    ) {
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        val doc = parseDom(docXml)
        val root = doc.documentElement
        ensureDocNamespaces(root)
        val body = firstChild(root, "w:body")
            ?: throw IllegalStateException("Invalid DOCX: missing w:body")
        val index = indexBodyElements(body)
        val anchor = afterPId?.let { index.idToParagraph[it] }

        val rawBytes = imageFile.readBytes()
        val ext = imageFile.extension.lowercase(Locale.US).let {
            if (it in setOf("png", "jpg", "jpeg")) it else "png"
        }
        val mediaName = "img_${System.currentTimeMillis()}_${(entries.size + 1)}.$ext"
        val mediaZipPath = "word/media/$mediaName"

        val relsBase = entries["word/_rels/document.xml.rels"] ?: emptyRelationshipsXml()
        val (newRelsBytes, rId) = ensureRelationship(
            relsBytes = relsBase,
            relType = REL_IMAGE_TYPE,
            target = "media/$mediaName",
            external = false
        )

        val contentTypesBase = entries["[Content_Types].xml"]
        val newContentTypesBytes = contentTypesBase?.let { ct ->
            val mime = if (ext == "png") "image/png" else "image/jpeg"
            ensureDefaultContentType(ct, ext, mime)
        }

        val (wPx, hPx) = readImageSize(rawBytes)
        val maxContentWidthEmu = 5_715_000L * widthPercent.coerceIn(15, 100) / 100L
        val cx = maxContentWidthEmu.coerceAtLeast(914_400L)
        val cy = (cx.toDouble() * (hPx.toDouble() / wPx.coerceAtLeast(1).toDouble()))
            .roundToLong()
            .coerceIn(300_000L, 6_858_000L)
        val docPrId = (entries.keys.count { it.startsWith("word/media/") } + 100).toString()

        val pEl = doc.createElement("w:p")
        pEl.appendChild(doc.createElement("w:pPr").apply {
            appendChild(doc.createElement("w:jc").apply {
                setAttribute("w:val", if (isSignature) "right" else "center")
            })
        })
        val rEl = doc.createElement("w:r")
        val drawing = doc.createElement("w:drawing")
        val inline = doc.createElement("wp:inline").apply {
            setAttribute("distT", "0")
            setAttribute("distB", "0")
            setAttribute("distL", "0")
            setAttribute("distR", "0")
            appendChild(doc.createElement("wp:extent").apply {
                setAttribute("cx", cx.toString())
                setAttribute("cy", cy.toString())
            })
            appendChild(doc.createElement("wp:docPr").apply {
                setAttribute("id", docPrId)
                setAttribute("name", if (isSignature) "Signature" else "Picture")
            })
            appendChild(doc.createElement("a:graphic").apply {
                setAttribute("xmlns:a", A_NS)
                appendChild(doc.createElement("a:graphicData").apply {
                    setAttribute("uri", PIC_NS)
                    appendChild(doc.createElement("pic:pic").apply {
                        setAttribute("xmlns:pic", PIC_NS)
                        appendChild(doc.createElement("pic:nvPicPr").apply {
                            appendChild(doc.createElement("pic:cNvPr").apply {
                                setAttribute("id", docPrId)
                                setAttribute("name", mediaName)
                            })
                            appendChild(doc.createElement("pic:cNvPicPr"))
                        })
                        appendChild(doc.createElement("pic:blipFill").apply {
                            appendChild(doc.createElement("a:blip").apply {
                                setAttribute("r:embed", rId)
                            })
                            appendChild(doc.createElement("a:stretch").apply {
                                appendChild(doc.createElement("a:fillRect"))
                            })
                        })
                        appendChild(doc.createElement("pic:spPr").apply {
                            appendChild(doc.createElement("a:xfrm").apply {
                                appendChild(doc.createElement("a:off").apply {
                                    setAttribute("x", "0")
                                    setAttribute("y", "0")
                                })
                                appendChild(doc.createElement("a:ext").apply {
                                    setAttribute("cx", cx.toString())
                                    setAttribute("cy", cy.toString())
                                })
                            })
                            appendChild(doc.createElement("a:prstGeom").apply {
                                setAttribute("prst", "rect")
                                appendChild(doc.createElement("a:avLst"))
                            })
                        })
                    })
                })
            })
        }
        drawing.appendChild(inline)
        rEl.appendChild(drawing)
        pEl.appendChild(rEl)

        insertElementIntoBodyAfter(doc, body, anchor, pEl)

        val replacements = linkedMapOf<String, ByteArray>(
            "word/document.xml" to serializeDom(doc),
            mediaZipPath to rawBytes
        )
        if (newRelsBytes != null) replacements["word/_rels/document.xml.rels"] = newRelsBytes
        if (newContentTypesBytes != null) replacements["[Content_Types].xml"] = newContentTypesBytes
        writeZipPreservingEntries(entries, replacements, outputFile)
    }

    fun readFloatingTextBox(sourceFile: File, boxId: String): FloatingTextBoxSpec? {
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"] ?: return null
        val doc = parseDom(docXml)
        val body = firstChild(doc.documentElement, "w:body") ?: return null
        val index = indexBodyElements(body)
        val drawing = index.idToDrawing[boxId] ?: return null
        return parseFloatingTextBoxSpec(drawing, boxId)
    }

    fun insertFloatingTextBox(
        sourceFile: File,
        outputFile: File,
        afterPId: String?,
        spec: FloatingTextBoxSpec
    ): String {
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        val doc = parseDom(docXml)
        val root = doc.documentElement
        ensureDocNamespaces(root)
        val body = firstChild(root, "w:body")
            ?: throw IllegalStateException("Invalid DOCX: missing w:body")
        val index = indexBodyElements(body)
        val anchor = afterPId?.let { index.idToParagraph[it] } ?: firstChild(body, "w:p")

        val nextBoxIdNum = index.idToDrawing.size + 100
        val pEl = doc.createElement("w:p").apply {
            appendChild(doc.createElement("w:pPr").apply {
                appendChild(doc.createElement("w:spacing").apply {
                    setAttribute("w:before", "0")
                    setAttribute("w:after", "0")
                })
            })
            val rEl = doc.createElement("w:r")
            val drawing = buildFloatingTextBoxDrawing(doc, spec, nextBoxIdNum)
            rEl.appendChild(drawing)
            appendChild(rEl)
        }

        insertElementIntoBodyAfter(doc, body, anchor, pEl)
        writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)

        val updatedIndex = indexBodyElements(body)
        val newDrawing = firstDescendant(pEl, "w:drawing")
        return if (newDrawing != null) {
            updatedIndex.drawingIds[newDrawing] ?: "box_${(updatedIndex.idToDrawing.size - 1).coerceAtLeast(0)}"
        } else {
            "box_${(updatedIndex.idToDrawing.size - 1).coerceAtLeast(0)}"
        }
    }

    fun updateFloatingTextBox(
        sourceFile: File,
        outputFile: File,
        spec: FloatingTextBoxSpec
    ): Boolean {
        if (spec.boxId.isBlank()) return false
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"] ?: return false
        val doc = parseDom(docXml)
        val root = doc.documentElement
        ensureDocNamespaces(root)
        val body = firstChild(root, "w:body") ?: return false
        val index = indexBodyElements(body)
        val existingDrawing = index.idToDrawing[spec.boxId] ?: return false
        val parent = existingDrawing.parentNode ?: return false

        val docPrId = existingDrawing.let { firstDescendant(it, "wp:docPr") }?.getAttribute("id")?.toIntOrNull()
            ?: (index.idToDrawing.size + 100)
        val replacement = buildFloatingTextBoxDrawing(doc, spec, docPrId)
        parent.replaceChild(replacement, existingDrawing)

        writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)
        return true
    }

    fun moveFloatingTextBox(
        sourceFile: File,
        outputFile: File,
        boxId: String,
        xPt: Float,
        yPt: Float
    ): Boolean {
        val current = readFloatingTextBox(sourceFile, boxId) ?: return false
        return updateFloatingTextBox(
            sourceFile = sourceFile,
            outputFile = outputFile,
            spec = current.copy(
                xPt = xPt.coerceIn(-64f, 650f),
                yPt = yPt.coerceIn(-350f, 860f)
            )
        )
    }

    fun deleteFloatingTextBox(
        sourceFile: File,
        outputFile: File,
        boxId: String
    ): Boolean {
        if (boxId.isBlank()) return false
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"] ?: return false
        val doc = parseDom(docXml)
        val body = firstChild(doc.documentElement, "w:body") ?: return false
        val index = indexBodyElements(body)
        val existingDrawing = index.idToDrawing[boxId] ?: return false

        var ancestor: Node? = existingDrawing
        var hostPara: Element? = null
        while (ancestor != null && ancestor !== body) {
            if (ancestor is Element && ancestor.tagName == "w:p") {
                hostPara = ancestor
                break
            }
            ancestor = ancestor.parentNode
        }
        val rNode = existingDrawing.parentNode as? Element
        if (rNode != null && rNode.parentNode != null) {
            rNode.parentNode.removeChild(rNode)
        }
        if (hostPara != null && hostPara.parentNode != null) {
            val remainingText = hostPara.getElementsByTagName("w:t").let { list ->
                (0 until list.length).joinToString("") { list.item(it).textContent.orEmpty() }
            }
            if (remainingText.isBlank() &&
                hostPara.getElementsByTagName("w:drawing").length == 0 &&
                hostPara.getElementsByTagName("w:pict").length == 0
            ) {
                hostPara.parentNode.removeChild(hostPara)
            }
        }
        writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)
        return true
    }

    private fun parseFloatingTextBoxSpec(drawing: Element, boxId: String): FloatingTextBoxSpec {
        val anchor = firstChild(drawing, "wp:anchor")
        val container = anchor ?: firstChild(drawing, "wp:inline") ?: drawing
        val extent = firstChild(container, "wp:extent")
        val wsp = firstDescendant(container, "wps:wsp")
        val spPr = wsp?.let { firstChild(it, "wps:spPr") }
        val spXfrm = spPr?.let { firstChild(it, "a:xfrm") }
        val spExt = spXfrm?.let { firstChild(it, "a:ext") }

        val wPt = ((extent?.getAttribute("cx") ?: spExt?.getAttribute("cx"))?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 180f)
            .coerceIn(40f, 560f)
        val hPt = ((extent?.getAttribute("cy") ?: spExt?.getAttribute("cy"))?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 52f)
            .coerceIn(22f, 680f)
        val rotDeg = spXfrm?.getAttribute("rot")?.toDoubleOrNull()?.div(60000.0)?.toFloat() ?: 0f

        val xPt = anchor?.let { firstChild(it, "wp:positionH") }?.let { firstChild(it, "wp:posOffset") }
            ?.textContent?.trim()?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 36f
        val yPt = anchor?.let { firstChild(it, "wp:positionV") }?.let { firstChild(it, "wp:posOffset") }
            ?.textContent?.trim()?.toDoubleOrNull()?.div(12700.0)?.toFloat() ?: 16f

        val prst = spPr?.let { firstChild(it, "a:prstGeom") }?.getAttribute("prst")
            ?.takeIf { it in setOf("rect", "roundRect", "ellipse") } ?: "roundRect"
        val fillHex = spPr?.let { firstChild(it, "a:solidFill") }?.let { firstChild(it, "a:srgbClr") }
            ?.getAttribute("val")?.takeIf { it.length == 6 }?.let { "#${it.uppercase(Locale.US)}" }
        val lnEl = spPr?.let { firstChild(it, "a:ln") }
        val borderHex = if (lnEl != null && firstChild(lnEl, "a:noFill") == null) {
            firstChild(lnEl, "a:solidFill")?.let { firstChild(it, "a:srgbClr") }
                ?.getAttribute("val")?.takeIf { it.length == 6 }?.let { "#${it.uppercase(Locale.US)}" } ?: "#1F1A17"
        } else null

        val txbx = firstDescendant(container, "w:txbxContent")
        val pEls = txbx?.let { directChildren(it, "w:p") }.orEmpty()
        val lines = pEls.map { p ->
            val ts = p.getElementsByTagName("w:t")
            buildString {
                for (i in 0 until ts.length) {
                    append((ts.item(i) as? Element)?.textContent.orEmpty())
                }
            }
        }
        val fullText = lines.joinToString("\n")
        val firstP = pEls.firstOrNull()
        val firstAlign = firstP?.let { firstChild(it, "w:pPr") }?.let { firstChild(it, "w:jc") }
            ?.getAttribute("w:val")?.let { v ->
                when (v.lowercase(Locale.US)) {
                    "center" -> "center"
                    "right", "end" -> "right"
                    else -> "left"
                }
            } ?: "center"
        val firstRPr = firstP?.let { firstDescendant(it, "w:rPr") }
        val fontSizePt = firstRPr?.let { firstChild(it, "w:sz") }?.getAttribute("w:val")
            ?.toFloatOrNull()?.div(2f)?.coerceIn(8f, 64f) ?: 14f
        val bold = firstRPr?.let { firstChild(it, "w:b") } != null
        val italic = firstRPr?.let { firstChild(it, "w:i") } != null
        val underline = firstRPr?.let { firstChild(it, "w:u") }?.getAttribute("w:val")
            ?.let { it.isNotBlank() && !it.equals("none", true) } ?: false
        val textColorHex = firstRPr?.let { firstChild(it, "w:color") }?.getAttribute("w:val")
            ?.takeIf { it.length == 6 && !it.equals("auto", true) }?.let { "#${it.uppercase(Locale.US)}" } ?: "#1F1A17"
        val rawFont = firstRPr?.let { firstChild(it, "w:rFonts") }?.getAttribute("w:ascii").orEmpty()
        val fontFamily = when {
            "georgia" in rawFont.lowercase(Locale.US) -> "Serif"
            "times" in rawFont.lowercase(Locale.US) -> "Classic"
            "courier" in rawFont.lowercase(Locale.US) -> "Mono"
            "arial" in rawFont.lowercase(Locale.US) -> "Clean"
            "comic" in rawFont.lowercase(Locale.US) || "script" in rawFont.lowercase(Locale.US) -> "Script"
            else -> "Sans"
        }

        return FloatingTextBoxSpec(
            boxId = boxId,
            text = fullText,
            xPt = xPt,
            yPt = yPt,
            widthPt = wPt,
            heightPt = hPt,
            rotationDeg = rotDeg,
            fontFamily = fontFamily,
            fontSizePt = fontSizePt,
            bold = bold,
            italic = italic,
            underline = underline,
            align = firstAlign,
            textColorHex = textColorHex,
            fillColorHex = fillHex,
            borderColorHex = borderHex,
            cornerStyle = prst
        )
    }

    private fun buildFloatingTextBoxDrawing(
        doc: Document,
        spec: FloatingTextBoxSpec,
        docPrId: Int
    ): Element {
        val cxEmu = (spec.widthPt.coerceIn(48f, 560f) * 12700f).roundToLong()
        val cyEmu = (spec.heightPt.coerceIn(22f, 680f) * 12700f).roundToLong()
        val offXEmu = (spec.xPt.coerceIn(-64f, 650f) * 12700f).roundToLong()
        val offYEmu = (spec.yPt.coerceIn(-350f, 860f) * 12700f).roundToLong()
        val rot60k = (spec.rotationDeg.coerceIn(-180f, 180f) * 60000f).roundToLong()
        val prst = spec.cornerStyle.takeIf { it in setOf("rect", "roundRect", "ellipse") } ?: "roundRect"

        val drawing = doc.createElement("w:drawing")
        val anchorEl = doc.createElement("wp:anchor").apply {
            setAttribute("distT", "0")
            setAttribute("distB", "0")
            setAttribute("distL", "0")
            setAttribute("distR", "0")
            setAttribute("simplePos", "0")
            setAttribute("relativeHeight", "251659264")
            setAttribute("behindDoc", "0")
            setAttribute("locked", "0")
            setAttribute("layoutInCell", "1")
            setAttribute("allowOverlap", "1")
            appendChild(doc.createElement("wp:simplePos").apply {
                setAttribute("x", "0")
                setAttribute("y", "0")
            })
            appendChild(doc.createElement("wp:positionH").apply {
                setAttribute("relativeFrom", "margin")
                appendChild(doc.createElement("wp:posOffset").apply { textContent = offXEmu.toString() })
            })
            appendChild(doc.createElement("wp:positionV").apply {
                setAttribute("relativeFrom", "margin")
                appendChild(doc.createElement("wp:posOffset").apply { textContent = offYEmu.toString() })
            })
            appendChild(doc.createElement("wp:extent").apply {
                setAttribute("cx", cxEmu.toString())
                setAttribute("cy", cyEmu.toString())
            })
            appendChild(doc.createElement("wp:wrapNone"))
            appendChild(doc.createElement("wp:docPr").apply {
                setAttribute("id", docPrId.toString())
                setAttribute("name", "TextBox $docPrId")
            })
            appendChild(doc.createElement("a:graphic").apply {
                setAttribute("xmlns:a", A_NS)
                appendChild(doc.createElement("a:graphicData").apply {
                    setAttribute("uri", WPS_NS)
                    appendChild(doc.createElement("wps:wsp").apply {
                        setAttribute("xmlns:wps", WPS_NS)
                        appendChild(doc.createElement("wps:cNvSpPr").apply {
                            setAttribute("txBox", "1")
                        })
                        appendChild(doc.createElement("wps:spPr").apply {
                            appendChild(doc.createElement("a:xfrm").apply {
                                if (rot60k != 0L) setAttribute("rot", rot60k.toString())
                                appendChild(doc.createElement("a:off").apply {
                                    setAttribute("x", "0")
                                    setAttribute("y", "0")
                                })
                                appendChild(doc.createElement("a:ext").apply {
                                    setAttribute("cx", cxEmu.toString())
                                    setAttribute("cy", cyEmu.toString())
                                })
                            })
                            appendChild(doc.createElement("a:prstGeom").apply {
                                setAttribute("prst", prst)
                                appendChild(doc.createElement("a:avLst"))
                            })
                            val fillClean = spec.fillColorHex?.removePrefix("#")?.takeIf { it.length == 6 }
                            if (fillClean != null) {
                                appendChild(doc.createElement("a:solidFill").apply {
                                    appendChild(doc.createElement("a:srgbClr").apply {
                                        setAttribute("val", fillClean.uppercase(Locale.US))
                                    })
                                })
                            } else {
                                appendChild(doc.createElement("a:noFill"))
                            }
                            val borderClean = spec.borderColorHex?.removePrefix("#")?.takeIf { it.length == 6 }
                            appendChild(doc.createElement("a:ln").apply {
                                setAttribute("w", "15875")
                                if (borderClean != null) {
                                    appendChild(doc.createElement("a:solidFill").apply {
                                        appendChild(doc.createElement("a:srgbClr").apply {
                                            setAttribute("val", borderClean.uppercase(Locale.US))
                                        })
                                    })
                                } else {
                                    appendChild(doc.createElement("a:noFill"))
                                }
                            })
                        })
                        appendChild(doc.createElement("wps:txbx").apply {
                            appendChild(doc.createElement("w:txbxContent").apply {
                                val lines = spec.text.split("\n").ifEmpty { listOf("") }
                                for (line in lines) {
                                    val boxP = doc.createElement("w:p")
                                    boxP.appendChild(doc.createElement("w:pPr").apply {
                                        appendChild(doc.createElement("w:spacing").apply {
                                            setAttribute("w:before", "0")
                                            setAttribute("w:after", "20")
                                        })
                                        appendChild(doc.createElement("w:jc").apply {
                                            setAttribute("w:val", mapHtmlAlignToWord(spec.align))
                                        })
                                    })
                                    boxP.appendChild(
                                        buildRunElement(
                                            doc,
                                            EditableRunSpec(
                                                text = line,
                                                bold = spec.bold,
                                                italic = spec.italic,
                                                underline = spec.underline,
                                                colorHex = spec.textColorHex,
                                                fontFamily = spec.fontFamily,
                                                fontSizePt = spec.fontSizePt.coerceIn(8f, 64f)
                                            )
                                        )
                                    )
                                    appendChild(boxP)
                                }
                            })
                        })
                        appendChild(doc.createElement("wps:bodyPr").apply {
                            setAttribute("wrap", "square")
                            setAttribute("anchor", "ctr")
                        })
                    })
                })
            })
        }
        drawing.appendChild(anchorEl)
        return drawing
    }

    fun findAndReplaceInDocx(
        sourceFile: File,
        outputFile: File,
        find: String,
        replace: String,
        caseSensitive: Boolean
    ): Int {
        if (find.isEmpty()) return 0
        val entries = loadZipEntries(sourceFile)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalStateException("Invalid DOCX: missing word/document.xml")
        val doc = parseDom(docXml)
        val tNodes = doc.getElementsByTagName("w:t")
        var totalHits = 0
        for (i in 0 until tNodes.length) {
            val tEl = tNodes.item(i) as? Element ?: continue
            val orig = tEl.textContent.orEmpty()
            if (orig.isEmpty()) continue
            val count = countMatches(orig, find, caseSensitive)
            if (count > 0) {
                totalHits += count
                val updated = orig.replace(find, replace, ignoreCase = !caseSensitive)
                tEl.textContent = updated
                if (updated.startsWith(" ") || updated.endsWith(" ")) {
                    tEl.setAttribute("xml:space", "preserve")
                }
            }
        }
        if (totalHits > 0) {
            writeZipPreservingEntries(entries, mapOf("word/document.xml" to serializeDom(doc)), outputFile)
        }
        return totalHits
    }

    private fun countMatches(text: String, query: String, caseSensitive: Boolean): Int {
        var idx = 0
        var hits = 0
        while (true) {
            val found = text.indexOf(query, startIndex = idx, ignoreCase = !caseSensitive)
            if (found < 0) break
            hits++
            idx = found + query.length.coerceAtLeast(1)
        }
        return hits
    }

    private fun insertElementIntoBodyAfter(
        doc: Document,
        body: Element,
        anchorParagraph: Element?,
        newElement: Element
    ) {
        val sectPr = findLastChild(body, "w:sectPr")
        // Walk up from anchorParagraph to find direct child of `body` when inserting a block-level element
        var topLevelAnchor: Element? = anchorParagraph
        while (topLevelAnchor != null && topLevelAnchor.parentNode !== body) {
            topLevelAnchor = topLevelAnchor.parentNode as? Element
        }
        val next = topLevelAnchor?.nextSibling
        when {
            topLevelAnchor != null && next != null && next !== sectPr -> body.insertBefore(newElement, next)
            sectPr != null -> body.insertBefore(newElement, sectPr)
            else -> body.appendChild(newElement)
        }
        // Ensure body still has at least one paragraph if table inserted as last element
        if (newElement.tagName == "w:tbl") {
            val trailingP = doc.createElement("w:p")
            if (sectPr != null) body.insertBefore(trailingP, sectPr) else body.appendChild(trailingP)
        }
    }

    private fun patchParagraphElement(
        doc: Document,
        pEl: Element,
        runs: List<EditableRunSpec>,
        align: String?,
        listKind: String?,
        indentPt: Float?,
        bulletNumId: String?,
        orderedNumId: String?,
        relsBytes: ByteArray
    ): Pair<ByteArray, Boolean> {
        var currentRels = relsBytes
        var relChanged = false

        // 1. Update paragraph properties while preserving existing pStyle, spacing, borders, tabs, etc.
        if (align != null || listKind != null || indentPt != null) {
            val pPr = firstChild(pEl, "w:pPr") ?: doc.createElement("w:pPr").also {
                pEl.insertBefore(it, pEl.firstChild)
            }
            if (align != null) {
                val jc = firstChild(pPr, "w:jc") ?: doc.createElement("w:jc").also { pPr.appendChild(it) }
                jc.setAttribute("w:val", mapHtmlAlignToWord(align))
            }
            if (indentPt != null) {
                val twips = (indentPt.coerceIn(0f, 360f) * 20f).toInt()
                val ind = firstChild(pPr, "w:ind")
                if (twips == 0 && ind != null) {
                    pPr.removeChild(ind)
                } else if (twips > 0) {
                    val target = ind ?: doc.createElement("w:ind").also { pPr.appendChild(it) }
                    target.setAttribute("w:left", twips.toString())
                }
            }
            if (listKind != null) {
                val existingNum = firstChild(pPr, "w:numPr")
                when (listKind) {
                    "none" -> if (existingNum != null) pPr.removeChild(existingNum)
                    "bullet", "number" -> {
                        val targetId = if (listKind == "number") orderedNumId else bulletNumId
                        if (!targetId.isNullOrBlank()) {
                            val numPr = existingNum ?: doc.createElement("w:numPr").also { pPr.appendChild(it) }
                            val ilvl = firstChild(numPr, "w:ilvl") ?: doc.createElement("w:ilvl").also { numPr.appendChild(it) }
                            if (ilvl.getAttribute("w:val").isBlank()) ilvl.setAttribute("w:val", "0")
                            val numIdEl = firstChild(numPr, "w:numId") ?: doc.createElement("w:numId").also { numPr.appendChild(it) }
                            numIdEl.setAttribute("w:val", targetId)
                        }
                    }
                }
            }
        }

        // 2. Preserve existing drawings / pict / explicit page breaks, rebuild text/hyperlink runs
        val preservedNodes = clearEditableContentKeepDrawings(pEl)

        for (spec in runs) {
            val runEl = buildRunElement(doc, spec)
            if (!spec.linkUrl.isNullOrBlank()) {
                val (nextRels, rId) = ensureRelationship(
                    relsBytes = currentRels,
                    relType = REL_HYPERLINK_TYPE,
                    target = spec.linkUrl,
                    external = true
                )
                if (nextRels != null) {
                    currentRels = nextRels
                    relChanged = true
                }
                ensureDocNamespaces(doc.documentElement)
                val linkEl = doc.createElement("w:hyperlink").apply {
                    setAttribute("r:id", rId)
                    appendChild(runEl)
                }
                pEl.appendChild(linkEl)
            } else {
                pEl.appendChild(runEl)
            }
        }

        for (preserved in preservedNodes) {
            pEl.appendChild(preserved)
        }

        return currentRels to relChanged
    }

    private fun clearEditableContentKeepDrawings(pEl: Element): List<Element> {
        val preserved = mutableListOf<Element>()
        val toRemove = mutableListOf<Node>()
        val children = pEl.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.tagName == "w:pPr" || node.tagName == "w:bookmarkStart" || node.tagName == "w:bookmarkEnd") {
                continue
            }
            if ((node.tagName == "w:r" && runContainsPreservedObject(node)) ||
                node.tagName == "m:oMath" ||
                node.tagName == "m:oMathPara"
            ) {
                preserved.add(node)
            }
            toRemove.add(node)
        }
        for (n in toRemove) {
            pEl.removeChild(n)
        }
        return preserved
    }

    private fun runContainsPreservedObject(rEl: Element): Boolean {
        val list = rEl.childNodes
        for (i in 0 until list.length) {
            val c = list.item(i) as? Element ?: continue
            if (c.tagName in setOf("w:drawing", "w:pict", "w:object", "w:footnoteReference", "w:endnoteReference")) {
                return true
            }
            if (c.tagName == "w:br" && c.getAttribute("w:type").equals("page", ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun buildRunElement(doc: Document, spec: EditableRunSpec): Element {
        val r = doc.createElement("w:r")
        val hasProps = spec.bold || spec.italic || spec.underline || spec.strike ||
            !spec.colorHex.isNullOrBlank() || !spec.bgHex.isNullOrBlank() ||
            !spec.fontFamily.isNullOrBlank() || spec.fontSizePt != null

        if (hasProps) {
            val rPr = doc.createElement("w:rPr")
            if (!spec.fontFamily.isNullOrBlank()) {
                val wordFont = mapFontToWordName(spec.fontFamily)
                rPr.appendChild(doc.createElement("w:rFonts").apply {
                    setAttribute("w:ascii", wordFont)
                    setAttribute("w:hAnsi", wordFont)
                    setAttribute("w:cs", wordFont)
                })
            }
            if (spec.bold) rPr.appendChild(doc.createElement("w:b"))
            if (spec.italic) rPr.appendChild(doc.createElement("w:i"))
            if (spec.underline) {
                rPr.appendChild(doc.createElement("w:u").apply { setAttribute("w:val", "single") })
            }
            if (spec.strike) rPr.appendChild(doc.createElement("w:strike"))
            spec.colorHex?.removePrefix("#")?.takeIf { it.length == 6 }?.let { hex ->
                rPr.appendChild(doc.createElement("w:color").apply { setAttribute("w:val", hex.uppercase(Locale.US)) })
            }
            spec.fontSizePt?.takeIf { it > 4f && it < 144f }?.let { pt ->
                val halfPt = (pt * 2f).toInt().toString()
                rPr.appendChild(doc.createElement("w:sz").apply { setAttribute("w:val", halfPt) })
                rPr.appendChild(doc.createElement("w:szCs").apply { setAttribute("w:val", halfPt) })
            }
            spec.bgHex?.removePrefix("#")?.takeIf { it.length == 6 }?.let { hex ->
                rPr.appendChild(doc.createElement("w:shd").apply {
                    setAttribute("w:val", "clear")
                    setAttribute("w:color", "auto")
                    setAttribute("w:fill", hex.uppercase(Locale.US))
                })
            }
            r.appendChild(rPr)
        }

        val parts = spec.text.split("\n")
        for ((idx, part) in parts.withIndex()) {
            if (idx > 0) r.appendChild(doc.createElement("w:br"))
            if (part.isNotEmpty() || parts.size == 1) {
                val tabSegs = part.split("\t")
                for ((tIdx, seg) in tabSegs.withIndex()) {
                    if (tIdx > 0) r.appendChild(doc.createElement("w:tab"))
                    if (seg.isNotEmpty() || (parts.size == 1 && tabSegs.size == 1)) {
                        val t = doc.createElement("w:t").apply {
                            if (seg.startsWith(" ") || seg.endsWith(" ")) {
                                setAttribute("xml:space", "preserve")
                            }
                            textContent = seg
                        }
                        r.appendChild(t)
                    }
                }
            }
        }
        return r
    }

    private fun mapHtmlAlignToWord(align: String): String = when (align.lowercase(Locale.US)) {
        "center" -> "center"
        "right", "end" -> "right"
        "justify", "both" -> "both"
        else -> "left"
    }

    private fun mapFontToWordName(font: String): String {
        val f = font.lowercase(Locale.US)
        return when {
            "serif" in f && "sans" !in f -> "Georgia"
            "times" in f || "classic" in f -> "Times New Roman"
            "mono" in f || "courier" in f || "jetbrains" in f -> "Courier New"
            "arial" in f || "clean" in f || "helvetica" in f -> "Arial"
            "script" in f || "cursive" in f || "comic" in f -> "Comic Sans MS"
            else -> "Calibri"
        }
    }

    fun loadZipEntries(file: File): LinkedHashMap<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(FileInputStream(file)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    map[entry.name] = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }
        return map
    }

    fun writeZipPreservingEntries(
        baseEntries: Map<String, ByteArray>,
        replacements: Map<String, ByteArray>,
        outputFile: File
    ) {
        outputFile.parentFile?.mkdirs()
        val tempOut = File(outputFile.parentFile, "${outputFile.name}.tmp")
        val mergedReplacements = replacements.toMutableMap()
        if (baseEntries.containsKey("docProps/app.xml") && !mergedReplacements.containsKey("docProps/app.xml")) {
            mergedReplacements["docProps/app.xml"] =
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>Dakhale</Application></Properties>"""
                    .toByteArray(Charsets.UTF_8)
        }
        ZipOutputStream(FileOutputStream(tempOut)).use { zos ->
            for ((name, origBytes) in baseEntries) {
                val bytesToWrite = mergedReplacements[name] ?: origBytes
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytesToWrite)
                zos.closeEntry()
            }
            for ((name, newBytes) in mergedReplacements) {
                if (!baseEntries.containsKey(name)) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(newBytes)
                    zos.closeEntry()
                }
            }
        }
        if (outputFile.exists()) outputFile.delete()
        if (!tempOut.renameTo(outputFile)) {
            tempOut.copyTo(outputFile, overwrite = true)
            tempOut.delete()
        }
    }

    private data class NumberingEnsureResult(
        val numberingXmlBytes: ByteArray?,
        val bulletNumId: String,
        val orderedNumId: String
    )

    private fun ensureNumberingIds(
        existingBytes: ByteArray?,
        needBullet: Boolean,
        needOrdered: Boolean
    ): NumberingEnsureResult {
        val doc = if (existingBytes != null) {
            parseDom(existingBytes)
        } else {
            val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
            val fresh = dbf.newDocumentBuilder().newDocument()
            val root = fresh.createElement("w:numbering").apply {
                setAttribute("xmlns:w", W_NS)
            }
            fresh.appendChild(root)
            fresh
        }
        val root = doc.documentElement
        var modified = existingBytes == null

        var foundBulletNumId: String? = null
        var foundOrderedNumId: String? = null
        val absFmt = mutableMapOf<String, String>()
        var maxAbsId = 0
        var maxNumId = 0

        val children = root.childNodes
        for (i in 0 until children.length) {
            val el = children.item(i) as? Element ?: continue
            when (el.tagName) {
                "w:abstractNum" -> {
                    val absIdStr = el.getAttribute("w:abstractNumId")
                    absIdStr.toIntOrNull()?.let { if (it > maxAbsId) maxAbsId = it }
                    val lvl0 = directChildren(el, "w:lvl").firstOrNull()
                    val fmt = lvl0?.let { firstChild(it, "w:numFmt") }?.getAttribute("w:val").orEmpty()
                    if (absIdStr.isNotBlank() && fmt.isNotBlank()) absFmt[absIdStr] = fmt
                }
                "w:num" -> {
                    val numIdStr = el.getAttribute("w:numId")
                    numIdStr.toIntOrNull()?.let { if (it > maxNumId) maxNumId = it }
                    val absRef = firstChild(el, "w:abstractNumId")?.getAttribute("w:val").orEmpty()
                    val fmt = absFmt[absRef]
                    if (fmt == "bullet" && foundBulletNumId == null) foundBulletNumId = numIdStr
                    if ((fmt == "decimal" || fmt == "lowerLetter") && foundOrderedNumId == null) foundOrderedNumId = numIdStr
                }
            }
        }

        if (needBullet && foundBulletNumId == null) {
            val absId = (++maxAbsId).toString()
            val numId = (++maxNumId).toString()
            appendAbstractAndNum(doc, root, absId, numId, isBullet = true)
            foundBulletNumId = numId
            modified = true
        }
        if (needOrdered && foundOrderedNumId == null) {
            val absId = (++maxAbsId).toString()
            val numId = (++maxNumId).toString()
            appendAbstractAndNum(doc, root, absId, numId, isBullet = false)
            foundOrderedNumId = numId
            modified = true
        }

        return NumberingEnsureResult(
            numberingXmlBytes = if (modified) serializeDom(doc) else null,
            bulletNumId = foundBulletNumId ?: "1",
            orderedNumId = foundOrderedNumId ?: "2"
        )
    }

    private fun appendAbstractAndNum(
        doc: Document,
        root: Element,
        absId: String,
        numId: String,
        isBullet: Boolean
    ) {
        val abs = doc.createElement("w:abstractNum").apply {
            setAttribute("w:abstractNumId", absId)
            appendChild(doc.createElement("w:lvl").apply {
                setAttribute("w:ilvl", "0")
                appendChild(doc.createElement("w:start").apply { setAttribute("w:val", "1") })
                appendChild(doc.createElement("w:numFmt").apply { setAttribute("w:val", if (isBullet) "bullet" else "decimal") })
                appendChild(doc.createElement("w:lvlText").apply { setAttribute("w:val", if (isBullet) "•" else "%1.") })
                appendChild(doc.createElement("w:lvlJc").apply { setAttribute("w:val", "left") })
            })
        }
        val num = doc.createElement("w:num").apply {
            setAttribute("w:numId", numId)
            appendChild(doc.createElement("w:abstractNumId").apply { setAttribute("w:val", absId) })
        }
        root.appendChild(abs)
        root.appendChild(num)
    }

    private fun ensureRelationship(
        relsBytes: ByteArray,
        relType: String,
        target: String,
        external: Boolean
    ): Pair<ByteArray?, String> {
        val doc = parseDom(relsBytes)
        val root = doc.documentElement
        val existing = root.getElementsByTagName("Relationship")
        var maxIdNum = 0
        for (i in 0 until existing.length) {
            val el = existing.item(i) as? Element ?: continue
            val idAttr = el.getAttribute("Id")
            idAttr.removePrefix("rId").toIntOrNull()?.let { if (it > maxIdNum) maxIdNum = it }
            if (el.getAttribute("Type") == relType && el.getAttribute("Target") == target) {
                return null to idAttr
            }
        }
        val newId = "rId${maxIdNum + 1}"
        val rel = doc.createElement("Relationship").apply {
            setAttribute("Id", newId)
            setAttribute("Type", relType)
            setAttribute("Target", target)
            if (external) setAttribute("TargetMode", "External")
        }
        root.appendChild(rel)
        return serializeDom(doc) to newId
    }

    private fun ensureDefaultContentType(ctBytes: ByteArray, ext: String, contentType: String): ByteArray? {
        val doc = parseDom(ctBytes)
        val root = doc.documentElement
        val defaults = root.getElementsByTagName("Default")
        for (i in 0 until defaults.length) {
            val el = defaults.item(i) as? Element ?: continue
            if (el.getAttribute("Extension").equals(ext, ignoreCase = true)) return null
        }
        root.appendChild(doc.createElement("Default").apply {
            setAttribute("Extension", ext)
            setAttribute("ContentType", contentType)
        })
        return serializeDom(doc)
    }

    private fun ensureOverrideContentType(ctBytes: ByteArray, partName: String, contentType: String): ByteArray? {
        val doc = parseDom(ctBytes)
        val root = doc.documentElement
        val overrides = root.getElementsByTagName("Override")
        for (i in 0 until overrides.length) {
            val el = overrides.item(i) as? Element ?: continue
            if (el.getAttribute("PartName") == partName) return null
        }
        root.appendChild(doc.createElement("Override").apply {
            setAttribute("PartName", partName)
            setAttribute("ContentType", contentType)
        })
        return serializeDom(doc)
    }

    private fun ensureDocNamespaces(root: Element) {
        if (root.getAttribute("xmlns:w").isBlank()) root.setAttribute("xmlns:w", W_NS)
        if (root.getAttribute("xmlns:r").isBlank()) root.setAttribute("xmlns:r", R_NS)
        if (root.getAttribute("xmlns:wp").isBlank()) root.setAttribute("xmlns:wp", WP_NS)
        if (root.getAttribute("xmlns:a").isBlank()) root.setAttribute("xmlns:a", A_NS)
        if (root.getAttribute("xmlns:pic").isBlank()) root.setAttribute("xmlns:pic", PIC_NS)
        if (root.getAttribute("xmlns:wps").isBlank()) root.setAttribute("xmlns:wps", WPS_NS)
        if (root.getAttribute("xmlns:xml").isBlank()) root.setAttribute("xmlns:xml", XML_NS)
    }

    private fun emptyRelationshipsXml(): ByteArray =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"></Relationships>"""
            .toByteArray(Charsets.UTF_8)

    private fun parseDom(xmlBytes: ByteArray): Document {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        return dbf.newDocumentBuilder().parse(xmlBytes.inputStream())
    }

    private fun serializeDom(doc: Document): ByteArray {
        val tf = TransformerFactory.newInstance()
        val transformer = tf.newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.INDENT, "no")
        }
        val bos = ByteArrayOutputStream()
        transformer.transform(DOMSource(doc), StreamResult(bos))
        return bos.toByteArray()
    }

    private fun firstChild(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) return n
        }
        return null
    }

    private fun firstDescendant(parent: Element, tagName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val el = list.item(i) as? Element ?: continue
            if (el.tagName == tagName) return el
            firstDescendant(el, tagName)?.let { return it }
        }
        return null
    }

    private fun findLastChild(parent: Element, tagName: String): Element? {
        var found: Element? = null
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) found = n
        }
        return found
    }

    private fun directChildren(parent: Element, tagName: String): List<Element> {
        val out = mutableListOf<Element>()
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).tagName == tagName) out.add(n)
        }
        return out
    }

    private fun readImageSize(bytes: ByteArray): Pair<Int, Int> {
        if (bytes.size >= 24 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        ) {
            val w = ((bytes[16].toInt() and 0xFF) shl 24) or
                ((bytes[17].toInt() and 0xFF) shl 16) or
                ((bytes[18].toInt() and 0xFF) shl 8) or
                (bytes[19].toInt() and 0xFF)
            val h = ((bytes[20].toInt() and 0xFF) shl 24) or
                ((bytes[21].toInt() and 0xFF) shl 16) or
                ((bytes[22].toInt() and 0xFF) shl 8) or
                (bytes[23].toInt() and 0xFF)
            if (w > 0 && h > 0) return w to h
        }
        return 800 to 520
    }
}

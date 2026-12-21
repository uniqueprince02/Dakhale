package com.example.service.resume

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real, richly styled OOXML (.docx) resume documents compatible with
 * Microsoft Word, Google Docs, LibreOffice, and Dakhale's built-in DocxWorkspaceScreen editor.
 */
object ResumeDocxGenerator {

    private const val PAGE_W_TWIPS = 11906
    private const val PAGE_H_TWIPS = 16838

    suspend fun generate(
        template: ResumeTemplate,
        palette: ResumeColorPalette,
        data: ResumeData,
        outputFile: File,
        profilePhotoBytes: ByteArray? = null,
        profilePhotoExt: String = "png"
    ): File = withContext(Dispatchers.IO) {
        outputFile.parentFile?.mkdirs()
        val font = template.fontFamily.ifBlank { "Calibri" }
        val forceReverseChrono = template.style in setOf(
            ResumeStyle.REVERSE_CHRONOLOGICAL,
            ResumeStyle.TIMELINE_CHRONO,
            ResumeStyle.CLASSIC_CHRONO
        )
        val orderedData = data.orderedForOutput(forceReverseChronological = forceReverseChrono)
        val safeExt = profilePhotoExt.lowercase().let { if (it == "jpg" || it == "jpeg") "jpg" else "png" }
        val hasPhoto = profilePhotoBytes != null && profilePhotoBytes.isNotEmpty()
        val photoRelId = if (hasPhoto) "rIdPhoto" else null

        val bodyXml = when (template.style) {
            ResumeStyle.MODERN_SIDEBAR -> buildModernSidebarBody(palette, orderedData, font)
            ResumeStyle.EXECUTIVE_BANNER -> buildExecutiveBannerBody(palette, orderedData, font)
            ResumeStyle.CLASSIC_SERIF -> buildClassicSerifBody(palette, orderedData, font)
            ResumeStyle.MINIMAL_CLEAN -> buildMinimalCleanBody(palette, orderedData, font)
            ResumeStyle.CREATIVE_ACCENT -> buildCreativeAccentBody(palette, orderedData, font)
            ResumeStyle.TECH_DEVELOPER -> buildTechDeveloperBody(palette, orderedData, font)
            ResumeStyle.ACADEMIC_CV -> buildAcademicCvBody(palette, orderedData, font)
            ResumeStyle.FRESHER_COMPACT -> buildFresherCompactBody(palette, orderedData, font)
            ResumeStyle.REVERSE_CHRONOLOGICAL -> ResumeChronoDocxLayouts.buildReverseChronologicalBody(palette, orderedData, font)
            ResumeStyle.TIMELINE_CHRONO -> ResumeChronoDocxLayouts.buildTimelineChronoBody(palette, orderedData, font)
            ResumeStyle.BOARDROOM_EXECUTIVE -> ResumeChronoDocxLayouts.buildBoardroomExecutiveBody(palette, orderedData, font)
            ResumeStyle.TWO_COLUMN_CLEAN -> ResumeChronoDocxLayouts.buildTwoColumnCleanBody(palette, orderedData, font)
            ResumeStyle.COMPACT_PRO -> ResumeChronoDocxLayouts.buildCompactProBody(palette, orderedData, font)
            ResumeStyle.CLASSIC_CHRONO -> ResumeChronoDocxLayouts.buildClassicChronoBody(palette, orderedData, font)
            ResumeStyle.PHOTO_BANNER_SIDEBAR -> ResumePhotoDocxLayouts.buildPhotoBannerSidebarBody(palette, orderedData, font, photoRelId)
            ResumeStyle.PHOTO_MINIMAL_SIDEBAR -> ResumePhotoDocxLayouts.buildPhotoMinimalSidebarBody(palette, orderedData, font, photoRelId)
            ResumeStyle.PHOTO_DUOTONE_SPLIT -> ResumePhotoDocxLayouts.buildPhotoDuotoneSplitBody(palette, orderedData, font, photoRelId)
        }

        val (marginTop, marginSide, marginBottom) = when (template.style) {
            ResumeStyle.MODERN_SIDEBAR,
            ResumeStyle.EXECUTIVE_BANNER -> Triple(0, 0, 560)
            ResumeStyle.PHOTO_BANNER_SIDEBAR,
            ResumeStyle.PHOTO_MINIMAL_SIDEBAR,
            ResumeStyle.PHOTO_DUOTONE_SPLIT -> Triple(0, 0, 0)
            ResumeStyle.FRESHER_COMPACT, ResumeStyle.COMPACT_PRO -> Triple(520, 620, 480)
            else -> Triple(680, 760, 640)
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
            xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
            xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
            xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:body>
$bodyXml
    <w:sectPr>
      <w:pgSz w:w="$PAGE_W_TWIPS" w:h="$PAGE_H_TWIPS"/>
      <w:pgMar w:top="$marginTop" w:right="$marginSide" w:bottom="$marginBottom" w:left="$marginSide" w:header="360" w:footer="360" w:gutter="0"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        val contentTypesPhotoDefault = if (hasPhoto) {
            val mime = if (safeExt == "jpg") "image/jpeg" else "image/png"
            "\n  <Default Extension=\"$safeExt\" ContentType=\"$mime\"/>"
        } else ""
        val photoRelXml = if (hasPhoto) {
            "\n  <Relationship Id=\"rIdPhoto\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/profile_photo.$safeExt\"/>"
        } else ""

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            fun putXml(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            putXml(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>$contentTypesPhotoDefault
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
  <Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>
</Types>"""
            )
            putXml(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>
</Relationships>"""
            )
            putXml(
                "docProps/app.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties"><Application>Dakhale Resume Builder</Application></Properties>"""
            )
            putXml(
                "word/_rels/document.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdStyles" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>$photoRelXml
</Relationships>"""
            )
            putXml(
                "word/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/><w:sz w:val="20"/><w:color w:val="22252A"/></w:rPr></w:rPrDefault>
    <w:pPrDefault><w:pPr><w:spacing w:before="0" w:after="40" w:line="264" w:lineRule="auto"/></w:pPr></w:pPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/><w:rPr><w:b/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:basedOn w:val="Normal"/><w:rPr><w:b/></w:rPr></w:style>
</w:styles>"""
            )
            if (hasPhoto && profilePhotoBytes != null) {
                zos.putNextEntry(ZipEntry("word/media/profile_photo.$safeExt"))
                zos.write(profilePhotoBytes)
                zos.closeEntry()
            }
            putXml("word/document.xml", documentXml)
        }
        outputFile
    }

    // =========================================================================
    // 1. MODERN SIDEBAR (2-column colored sidebar + clean main body)
    // =========================================================================
    private fun buildModernSidebarBody(p: ResumeColorPalette, d: ResumeData, font: String): String {
        val leftW = 4040
        val rightW = PAGE_W_TWIPS - leftW
        val primary = hexNoHash(p.primaryHex)
        val lightText = "FFFFFF"
        val softText = "E6EEF6"

        val sidebarContent = buildString {
            // Name & Title block inside sidebar top
            append(
                para(
                    text = d.fullName.ifBlank { "Your Name" },
                    font = font, sizeHalfPt = 38, bold = true, colorHex = lightText,
                    spaceBefore = 80, spaceAfter = 40, line = 250, styleId = "Heading1"
                )
            )
            if (d.jobTitle.isNotBlank()) {
                append(
                    para(
                        text = d.jobTitle.uppercase(),
                        font = font, sizeHalfPt = 18, bold = true, colorHex = softText,
                        spaceAfter = 220, bottomBorderHex = "FFFFFF", bottomBorderSize = 6
                    )
                )
            }
            if (d.hasContactInfo()) {
                append(sidebarHeading("CONTACT", font, lightText, "FFFFFF"))
                listOf(d.email, d.phone, d.location, d.linkedin, d.website)
                    .filter { it.isNotBlank() }
                    .forEach { append(para(it, font, 17, colorHex = softText, spaceAfter = 55, line = 240)) }
                append(spacer(140))
            }
            val cleanSkills = d.skills.map { it.trim() }.filter { it.isNotEmpty() }
            if (cleanSkills.isNotEmpty()) {
                append(sidebarHeading("SKILLS", font, lightText, "FFFFFF"))
                cleanSkills.forEach { skill ->
                    append(bulletPara(skill, font, 17, textHex = softText, bulletHex = lightText, spaceAfter = 40))
                }
                append(spacer(140))
            }
            val cleanCerts = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
            if (cleanCerts.isNotEmpty()) {
                append(sidebarHeading("CERTIFICATIONS", font, lightText, "FFFFFF"))
                cleanCerts.forEach { cert ->
                    append(bulletPara(cert, font, 16, textHex = softText, bulletHex = lightText, spaceAfter = 45))
                }
                append(spacer(140))
            }
            val cleanLangs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
            if (cleanLangs.isNotEmpty()) {
                append(sidebarHeading("LANGUAGES", font, lightText, "FFFFFF"))
                cleanLangs.forEach { lang ->
                    append(para(lang, font, 17, colorHex = softText, spaceAfter = 40))
                }
            }
        }

        val mainContent = buildString {
            if (d.summary.isNotBlank()) {
                append(sectionHeader("PROFILE", font, p.primaryHex, p.primaryHex, spaceBefore = 80))
                append(para(d.summary, font, 19, colorHex = "2B3038", spaceAfter = 140, line = 280))
            }
            append(renderExperienceSection(d.experience, font, p, heading = "EXPERIENCE"))
            append(renderProjectsSection(d.projects, font, p, heading = "PROJECTS"))
            append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        }

        return borderlessTable(
            colWidths = listOf(leftW, rightW),
            rows = listOf(
                listOf(
                    TableCellSpec(
                        contentXml = sidebarContent,
                        widthTwips = leftW,
                        fillHex = primary,
                        padTop = 620, padBottom = 680, padLeft = 420, padRight = 340
                    ),
                    TableCellSpec(
                        contentXml = mainContent.ifBlank { para("Add your resume details...", font, 19, colorHex = "555A64") },
                        widthTwips = rightW,
                        fillHex = "FFFFFF",
                        padTop = 620, padBottom = 680, padLeft = 440, padRight = 560
                    )
                )
            )
        )
    }

    // =========================================================================
    // 2. EXECUTIVE BANNER (Full-width colored top banner + clean body)
    // =========================================================================
    private fun buildExecutiveBannerBody(p: ResumeColorPalette, d: ResumeData, font: String): String {
        val sb = StringBuilder()
        val primary = hexNoHash(p.primaryHex)

        val bannerText = buildString {
            append(
                para(
                    text = d.fullName.ifBlank { "Your Name" },
                    font = font, sizeHalfPt = 52, bold = true, colorHex = "FFFFFF",
                    spaceBefore = 20, spaceAfter = 40, line = 260, styleId = "Heading1"
                )
            )
            if (d.jobTitle.isNotBlank()) {
                append(para(d.jobTitle, font, 24, colorHex = "E9EEF5", spaceAfter = 110))
            }
            val contactLine = d.contactSummaryLine("   |   ")
            if (contactLine.isNotBlank()) {
                append(para(contactLine, font, 17, colorHex = "DCE4EE", spaceAfter = 20))
            }
        }
        sb.append(
            borderlessTable(
                colWidths = listOf(PAGE_W_TWIPS),
                rows = listOf(
                    listOf(
                        TableCellSpec(
                            contentXml = bannerText,
                            widthTwips = PAGE_W_TWIPS,
                            fillHex = primary,
                            padTop = 580, padBottom = 500, padLeft = 720, padRight = 720
                        )
                    )
                )
            )
        )

        val inner = buildString {
            if (d.summary.isNotBlank()) {
                append(sectionHeader("EXECUTIVE SUMMARY", font, p.primaryHex, p.primaryHex, spaceBefore = 80))
                append(para(d.summary, font, 19, colorHex = "2B3038", spaceAfter = 130, line = 285))
            }
            append(renderExperienceSection(d.experience, font, p, heading = "PROFESSIONAL EXPERIENCE"))
            append(renderSkillsGrid(d.skills, font, p, heading = "CORE COMPETENCIES", cols = 3))
            append(renderProjectsSection(d.projects, font, p, heading = "SELECTED PROJECTS"))
            append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
            append(renderCertificationsAndLanguages(d, font, p))
        }
        sb.append(
            borderlessTable(
                colWidths = listOf(PAGE_W_TWIPS),
                rows = listOf(
                    listOf(
                        TableCellSpec(
                            contentXml = inner,
                            widthTwips = PAGE_W_TWIPS,
                            fillHex = "FFFFFF",
                            padTop = 360, padBottom = 320, padLeft = 720, padRight = 720
                        )
                    )
                )
            )
        )
        return sb.toString()
    }

    // =========================================================================
    // 3. CLASSIC SERIF (Timeless centered header, crisp horizontal rules)
    // =========================================================================
    private fun buildClassicSerifBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 48, bold = true, colorHex = hexNoHash(p.primaryHex),
                align = "center", spaceAfter = 35, styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(
                para(
                    text = d.jobTitle,
                    font = font, sizeHalfPt = 22, italic = true, colorHex = "4A4F57",
                    align = "center", spaceAfter = 60
                )
            )
        }
        val contact = d.contactSummaryLine("  •  ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact,
                    font = font, sizeHalfPt = 17, colorHex = "4A4F57",
                    align = "center", spaceAfter = 170,
                    bottomBorderHex = hexNoHash(p.primaryHex), bottomBorderSize = 10
                )
            )
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("PROFESSIONAL SUMMARY", font, p.primaryHex, p.primaryHex))
            append(para(d.summary, font, 19, colorHex = "26292E", spaceAfter = 120, line = 285))
        }
        append(renderExperienceSection(d.experience, font, p, heading = "EXPERIENCE"))
        append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        append(renderSkillsInline(d.skills, font, p, heading = "SKILLS"))
        append(renderProjectsSection(d.projects, font, p, heading = "PROJECTS"))
        append(renderCertificationsAndLanguages(d, font, p))
    }

    // =========================================================================
    // 4. MINIMAL CLEAN (Generous whitespace, crisp typographic hierarchy)
    // =========================================================================
    private fun buildMinimalCleanBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 52, bold = true, colorHex = "181A1F",
                spaceAfter = 24, styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 23, bold = true, colorHex = hexNoHash(p.primaryHex), spaceAfter = 80))
        }
        val contact = d.contactSummaryLine("   ·   ")
        if (contact.isNotBlank()) {
            append(para(contact, font, 17, colorHex = "626873", spaceAfter = 220))
        }
        if (d.summary.isNotBlank()) {
            append(para(d.summary, font, 19, colorHex = "2B3038", spaceAfter = 200, line = 290))
        }
        append(renderExperienceSection(d.experience, font, p, heading = "Experience", uppercase = false, subtleRule = true))
        append(renderEducationSection(d.education, font, p, heading = "Education", uppercase = false, subtleRule = true))
        append(renderProjectsSection(d.projects, font, p, heading = "Projects", uppercase = false, subtleRule = true))
        append(renderSkillsInline(d.skills, font, p, heading = "Skills", uppercase = false))
        append(renderCertificationsAndLanguages(d, font, p, uppercase = false))
    }

    // =========================================================================
    // 5. CREATIVE ACCENT (Thick left accent bar + tinted skill matrix)
    // =========================================================================
    private fun buildCreativeAccentBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val headerXml = buildString {
            append(
                para(
                    text = d.fullName.ifBlank { "Your Name" },
                    font = font, sizeHalfPt = 50, bold = true, colorHex = hexNoHash(p.primaryHex),
                    spaceAfter = 24, styleId = "Heading1"
                )
            )
            if (d.jobTitle.isNotBlank()) {
                append(para(d.jobTitle.uppercase(), font, 20, bold = true, colorHex = hexNoHash(p.secondaryHex), spaceAfter = 60))
            }
            val contact = d.contactSummaryLine("  |  ")
            if (contact.isNotBlank()) {
                append(para(contact, font, 17, colorHex = "4A4F57", spaceAfter = 10))
            }
        }
        val contentW = PAGE_W_TWIPS - 1520
        append(
            borderlessTable(
                colWidths = listOf(contentW),
                rows = listOf(
                    listOf(
                        TableCellSpec(
                            contentXml = headerXml,
                            widthTwips = contentW,
                            fillHex = hexNoHash(p.lightBgHex),
                            leftBorderHex = hexNoHash(p.primaryHex),
                            leftBorderSize = 36,
                            padTop = 260, padBottom = 240, padLeft = 320, padRight = 260
                        )
                    )
                )
            )
        )
        append(spacer(160))
        if (d.summary.isNotBlank()) {
            append(sectionHeader("ABOUT ME", font, p.primaryHex, p.secondaryHex))
            append(para(d.summary, font, 19, colorHex = "2B3038", spaceAfter = 130, line = 285))
        }
        append(renderExperienceSection(d.experience, font, p, heading = "EXPERIENCE"))
        append(renderSkillsGrid(d.skills, font, p, heading = "TOOLKIT & SKILLS", cols = 3))
        append(renderProjectsSection(d.projects, font, p, heading = "FEATURED WORK"))
        append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        append(renderCertificationsAndLanguages(d, font, p))
    }

    // =========================================================================
    // 6. TECH DEVELOPER (Skills & Projects promoted first, crisp accent rule)
    // =========================================================================
    private fun buildTechDeveloperBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 48, bold = true, colorHex = "14171D",
                spaceAfter = 20, styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(para("// ${d.jobTitle}", font, 21, bold = true, colorHex = hexNoHash(p.primaryHex), spaceAfter = 55))
        }
        val contact = d.contactSummaryLine("   •   ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact,
                    font = font, sizeHalfPt = 17, colorHex = "4D5461",
                    spaceAfter = 150, bottomBorderHex = hexNoHash(p.primaryHex), bottomBorderSize = 12
                )
            )
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("SUMMARY", font, p.primaryHex, p.borderHex))
            append(para(d.summary, font, 18, colorHex = "252A32", spaceAfter = 110, line = 270))
        }
        append(renderSkillsGrid(d.skills, font, p, heading = "TECHNICAL STACK", cols = 3))
        append(renderProjectsSection(d.projects, font, p, heading = "KEY PROJECTS"))
        append(renderExperienceSection(d.experience, font, p, heading = "ENGINEERING EXPERIENCE"))
        append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        append(renderCertificationsAndLanguages(d, font, p))
    }

    // =========================================================================
    // 7. ACADEMIC CV (Education & Research first, formal scholarly styling)
    // =========================================================================
    private fun buildAcademicCvBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 46, bold = true, colorHex = hexNoHash(p.primaryHex),
                align = "center", spaceAfter = 30, styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 20, colorHex = "3E444D", align = "center", spaceAfter = 45))
        }
        val contact = d.contactSummaryLine("  |  ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact, font = font, sizeHalfPt = 16, colorHex = "555B65",
                    align = "center", spaceAfter = 160,
                    bottomBorderHex = hexNoHash(p.borderHex), bottomBorderSize = 8
                )
            )
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("RESEARCH INTERESTS", font, p.primaryHex, p.primaryHex))
            append(para(d.summary, font, 19, colorHex = "26292E", spaceAfter = 120, line = 285))
        }
        append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        append(renderExperienceSection(d.experience, font, p, heading = "ACADEMIC APPOINTMENTS & TEACHING"))
        append(renderProjectsSection(d.projects, font, p, heading = "PUBLICATIONS & RESEARCH PROJECTS"))
        append(renderSkillsInline(d.skills, font, p, heading = "METHODS & TOOLS"))
        append(renderCertificationsAndLanguages(d, font, p, certHeading = "AWARDS & HONORS"))
    }

    // =========================================================================
    // 8. FRESHER COMPACT (Tight 1-page layout, Education & Projects highlighted)
    // =========================================================================
    private fun buildFresherCompactBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 44, bold = true, colorHex = hexNoHash(p.primaryHex),
                spaceAfter = 20, styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 20, bold = true, colorHex = "363B42", spaceAfter = 40))
        }
        val contact = d.contactSummaryLine("  •  ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact, font = font, sizeHalfPt = 16, colorHex = "525864",
                    spaceAfter = 120, bottomBorderHex = hexNoHash(p.primaryHex), bottomBorderSize = 10
                )
            )
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("CAREER OBJECTIVE", font, p.primaryHex, p.borderHex, spaceBefore = 60))
            append(para(d.summary, font, 18, colorHex = "26292E", spaceAfter = 100, line = 260))
        }
        append(renderEducationSection(d.education, font, p, heading = "EDUCATION"))
        append(renderSkillsGrid(d.skills, font, p, heading = "SKILLS", cols = 4))
        append(renderProjectsSection(d.projects, font, p, heading = "PROJECTS"))
        append(renderExperienceSection(d.experience, font, p, heading = "INTERNSHIPS & EXPERIENCE"))
        append(renderCertificationsAndLanguages(d, font, p, certHeading = "ACHIEVEMENTS & CERTIFICATIONS"))
    }

    // =========================================================================
    // Shared OOXML section builders
    // =========================================================================
    private fun renderExperienceSection(
        items: List<ResumeExperience>,
        font: String,
        p: ResumeColorPalette,
        heading: String,
        uppercase: Boolean = true,
        subtleRule: Boolean = false
    ): String {
        val valid = items.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
        if (valid.isEmpty()) return ""
        return buildString {
            append(sectionHeader(if (uppercase) heading.uppercase() else heading, font, p.primaryHex, if (subtleRule) p.borderHex else p.primaryHex))
            valid.forEachIndexed { idx, exp ->
                val title = exp.role.ifBlank { "Role" }
                val metaRight = exp.period.trim()
                val titleLine = if (metaRight.isNotEmpty()) "$title   •   $metaRight" else title
                append(para(titleLine, font, 20, bold = true, colorHex = "181A1F", spaceAfter = 18, line = 250))
                val companyLine = listOf(exp.company, exp.location).filter { it.isNotBlank() }.joinToString(" — ")
                if (companyLine.isNotEmpty()) {
                    append(para(companyLine, font, 18, italic = true, colorHex = hexNoHash(p.primaryHex), spaceAfter = 35))
                }
                splitBullets(exp.highlights).forEach { bullet ->
                    append(bulletPara(bullet, font, 18, textHex = "2B3038", bulletHex = hexNoHash(p.primaryHex), spaceAfter = 28))
                }
                if (idx < valid.lastIndex) append(spacer(75)) else append(spacer(115))
            }
        }
    }

    private fun renderEducationSection(
        items: List<ResumeEducation>,
        font: String,
        p: ResumeColorPalette,
        heading: String,
        uppercase: Boolean = true,
        subtleRule: Boolean = false
    ): String {
        val valid = items.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
        if (valid.isEmpty()) return ""
        return buildString {
            append(sectionHeader(if (uppercase) heading.uppercase() else heading, font, p.primaryHex, if (subtleRule) p.borderHex else p.primaryHex))
            valid.forEachIndexed { idx, edu ->
                val deg = edu.degree.ifBlank { "Degree" }
                val line = if (edu.year.isNotBlank()) "$deg   •   ${edu.year.trim()}" else deg
                append(para(line, font, 19, bold = true, colorHex = "181A1F", spaceAfter = 16))
                val school = listOf(edu.institution, edu.location).filter { it.isNotBlank() }.joinToString(", ")
                if (school.isNotEmpty()) {
                    append(para(school, font, 18, colorHex = hexNoHash(p.primaryHex), spaceAfter = 20))
                }
                if (edu.details.isNotBlank()) {
                    append(para(edu.details, font, 17, colorHex = "4D5461", spaceAfter = 20))
                }
                if (idx < valid.lastIndex) append(spacer(55)) else append(spacer(110))
            }
        }
    }

    private fun renderProjectsSection(
        items: List<ResumeProject>,
        font: String,
        p: ResumeColorPalette,
        heading: String,
        uppercase: Boolean = true,
        subtleRule: Boolean = false
    ): String {
        val valid = items.filter { it.name.isNotBlank() || it.description.isNotBlank() }
        if (valid.isEmpty()) return ""
        return buildString {
            append(sectionHeader(if (uppercase) heading.uppercase() else heading, font, p.primaryHex, if (subtleRule) p.borderHex else p.primaryHex))
            valid.forEachIndexed { idx, proj ->
                val header = listOf(proj.name.ifBlank { "Project" }, proj.linkOrYear)
                    .filter { it.isNotBlank() }
                    .joinToString("   •   ")
                append(para(header, font, 19, bold = true, colorHex = "181A1F", spaceAfter = 16))
                if (proj.roleOrTech.isNotBlank()) {
                    append(para(proj.roleOrTech, font, 17, italic = true, colorHex = hexNoHash(p.primaryHex), spaceAfter = 22))
                }
                if (proj.description.isNotBlank()) {
                    append(para(proj.description, font, 18, colorHex = "2B3038", spaceAfter = 28, line = 260))
                }
                if (idx < valid.lastIndex) append(spacer(50)) else append(spacer(110))
            }
        }
    }

    private fun renderSkillsGrid(
        skills: List<String>,
        font: String,
        p: ResumeColorPalette,
        heading: String,
        cols: Int = 3
    ): String {
        val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        val chunked = clean.chunked(cols)
        val tableWidth = PAGE_W_TWIPS - 1520
        val colW = tableWidth / cols
        val rows = chunked.map { rowItems ->
            List(cols) { cIdx ->
                val label = rowItems.getOrNull(cIdx).orEmpty()
                TableCellSpec(
                    contentXml = if (label.isNotEmpty()) {
                        para(label, font, 17, bold = true, colorHex = hexNoHash(p.primaryHex), align = "center", spaceAfter = 0, line = 220)
                    } else {
                        para("", font, 17, spaceAfter = 0)
                    },
                    widthTwips = colW,
                    fillHex = if (label.isNotEmpty()) hexNoHash(p.lightBgHex) else "FFFFFF",
                    padTop = 70, padBottom = 70, padLeft = 80, padRight = 80,
                    allBorderHex = if (label.isNotEmpty()) hexNoHash(p.borderHex) else null
                )
            }
        }
        return buildString {
            append(sectionHeader(heading.uppercase(), font, p.primaryHex, p.primaryHex))
            append(borderlessTable(colWidths = List(cols) { colW }, rows = rows))
            append(spacer(110))
        }
    }

    private fun renderSkillsInline(
        skills: List<String>,
        font: String,
        p: ResumeColorPalette,
        heading: String,
        uppercase: Boolean = true
    ): String {
        val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        return buildString {
            append(sectionHeader(if (uppercase) heading.uppercase() else heading, font, p.primaryHex, p.primaryHex))
            append(para(clean.joinToString("   •   "), font, 18, colorHex = "2B3038", spaceAfter = 120, line = 280))
        }
    }

    private fun renderCertificationsAndLanguages(
        d: ResumeData,
        font: String,
        p: ResumeColorPalette,
        certHeading: String = "CERTIFICATIONS",
        uppercase: Boolean = true
    ): String = buildString {
        val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
        if (certs.isNotEmpty()) {
            append(sectionHeader(if (uppercase) certHeading.uppercase() else certHeading, font, p.primaryHex, p.borderHex))
            certs.forEach { append(bulletPara(it, font, 18, textHex = "2B3038", bulletHex = hexNoHash(p.primaryHex), spaceAfter = 28)) }
            append(spacer(90))
        }
        val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
        if (langs.isNotEmpty()) {
            append(sectionHeader(if (uppercase) "LANGUAGES" else "Languages", font, p.primaryHex, p.borderHex))
            append(para(langs.joinToString("   •   "), font, 18, colorHex = "2B3038", spaceAfter = 80))
        }
    }

    // =========================================================================
    // OOXML low-level helpers
    // =========================================================================
    private data class TableCellSpec(
        val contentXml: String,
        val widthTwips: Int,
        val fillHex: String = "FFFFFF",
        val padTop: Int = 80,
        val padBottom: Int = 80,
        val padLeft: Int = 100,
        val padRight: Int = 100,
        val leftBorderHex: String? = null,
        val leftBorderSize: Int = 24,
        val allBorderHex: String? = null
    )

    private fun borderlessTable(colWidths: List<Int>, rows: List<List<TableCellSpec>>): String {
        val totalW = colWidths.sum()
        return buildString {
            append("""<w:tbl><w:tblPr><w:tblW w:w="$totalW" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
            append("""<w:tblBorders><w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/></w:tblBorders>""")
            append("""</w:tblPr><w:tblGrid>""")
            colWidths.forEach { append("""<w:gridCol w:w="$it"/>""") }
            append("</w:tblGrid>")
            rows.forEach { row ->
                append("<w:tr>")
                row.forEach { cell ->
                    append("""<w:tc><w:tcPr><w:tcW w:w="${cell.widthTwips}" w:type="dxa"/>""")
                    append("""<w:shd w:val="clear" w:color="auto" w:fill="${cell.fillHex}"/>""")
                    val leftBdr = if (cell.leftBorderHex != null) {
                        """<w:left w:val="single" w:sz="${cell.leftBorderSize}" w:space="0" w:color="${cell.leftBorderHex}"/>"""
                    } else if (cell.allBorderHex != null) {
                        """<w:left w:val="single" w:sz="6" w:space="0" w:color="${cell.allBorderHex}"/>"""
                    } else {
                        """<w:left w:val="none"/>"""
                    }
                    val otherBdr = if (cell.allBorderHex != null) {
                        """<w:top w:val="single" w:sz="6" w:space="0" w:color="${cell.allBorderHex}"/><w:right w:val="single" w:sz="6" w:space="0" w:color="${cell.allBorderHex}"/><w:bottom w:val="single" w:sz="6" w:space="0" w:color="${cell.allBorderHex}"/>"""
                    } else {
                        """<w:top w:val="none"/><w:right w:val="none"/><w:bottom w:val="none"/>"""
                    }
                    append("<w:tcBorders>$leftBdr$otherBdr</w:tcBorders>")
                    append("""<w:tcMar><w:top w:w="${cell.padTop}" w:type="dxa"/><w:left w:w="${cell.padLeft}" w:type="dxa"/><w:bottom w:w="${cell.padBottom}" w:type="dxa"/><w:right w:w="${cell.padRight}" w:type="dxa"/></w:tcMar>""")
                    append("</w:tcPr>")
                    append(cell.contentXml.ifBlank { """<w:p/>""" })
                    append("</w:tc>")
                }
                append("</w:tr>")
            }
            append("</w:tbl>")
        }
    }

    private fun sidebarHeading(title: String, font: String, textHex: String, ruleHex: String): String =
        para(
            text = title, font = font, sizeHalfPt = 19, bold = true, colorHex = textHex,
            spaceBefore = 60, spaceAfter = 75,
            bottomBorderHex = ruleHex, bottomBorderSize = 6
        )

    private fun sectionHeader(
        title: String,
        font: String,
        colorHex: String,
        ruleHex: String,
        spaceBefore: Int = 110
    ): String = para(
        text = title, font = font, sizeHalfPt = 21, bold = true, colorHex = hexNoHash(colorHex),
        spaceBefore = spaceBefore, spaceAfter = 70,
        bottomBorderHex = hexNoHash(ruleHex), bottomBorderSize = 8,
        styleId = "Heading2"
    )

    private fun para(
        text: String,
        font: String,
        sizeHalfPt: Int = 20,
        bold: Boolean = false,
        italic: Boolean = false,
        colorHex: String = "22252A",
        align: String = "left",
        spaceBefore: Int = 0,
        spaceAfter: Int = 40,
        line: Int = 260,
        bottomBorderHex: String? = null,
        bottomBorderSize: Int = 6,
        styleId: String? = null
    ): String {
        val pStyle = if (styleId != null) """<w:pStyle w:val="$styleId"/>""" else ""
        val jc = if (align != "left") """<w:jc w:val="$align"/>""" else ""
        val pBdr = if (bottomBorderHex != null) {
            """<w:pBdr><w:bottom w:val="single" w:sz="$bottomBorderSize" w:space="4" w:color="${hexNoHash(bottomBorderHex)}"/></w:pBdr>"""
        } else ""
        val b = if (bold) "<w:b/>" else ""
        val i = if (italic) "<w:i/>" else ""
        return """<w:p><w:pPr>$pStyle$jc$pBdr<w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="$line" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/>$b$i<w:color w:val="${hexNoHash(colorHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""
    }

    private fun bulletPara(
        text: String,
        font: String,
        sizeHalfPt: Int,
        textHex: String,
        bulletHex: String,
        spaceAfter: Int = 30
    ): String =
        """<w:p><w:pPr><w:ind w:left="220" w:hanging="140"/><w:spacing w:before="0" w:after="$spaceAfter" w:line="252" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}"/><w:b/><w:color w:val="${hexNoHash(bulletHex)}"/><w:sz w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">• </w:t></w:r><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/><w:color w:val="${hexNoHash(textHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""

    private fun spacer(afterTwips: Int): String =
        """<w:p><w:pPr><w:spacing w:before="0" w:after="$afterTwips" w:line="80" w:lineRule="exact"/></w:pPr></w:p>"""

    private fun splitBullets(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }
            .toList()

    private fun hexNoHash(hex: String): String = hex.trim().removePrefix("#").uppercase().take(6).padStart(6, '0')

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

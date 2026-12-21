package com.example.service.resume

/**
 * Additional professional and reverse-chronological OOXML (.docx) resume layouts
 * supporting right-aligned date columns, vertical accent timelines, executive double-rules,
 * clean white split two-column layouts, compact pro 1-pagers, and classic corporate chronos.
 */
internal object ResumeChronoDocxLayouts {

    private const val PAGE_W_TWIPS = 11906

    // =========================================================================
    // 9. CHRONICLE — Pure ATS Reverse-Chronological with right-aligned date column
    // =========================================================================
    fun buildReverseChronologicalBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1520
        val primary = hex(p.primaryHex)
        append(para(d.fullName.ifBlank { "Your Name" }, font, 48, bold = true, colorHex = primary, spaceAfter = 16, styleId = "Heading1"))
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 22, bold = true, colorHex = "2B3038", spaceAfter = 50))
        }
        val contact = d.contactSummaryLine("   |   ")
        if (contact.isNotBlank()) {
            append(para(contact, font, 17, colorHex = "4D5461", spaceAfter = 140, bottomBorderHex = primary, bottomBorderSize = 14))
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("PROFESSIONAL SUMMARY", font, primary, primary))
            append(para(d.summary, font, 18, colorHex = "26292E", spaceAfter = 120, line = 276))
        }
        append(renderSplitDateExperience(d.experience, font, p, contentW, "WORK EXPERIENCE"))
        append(renderSplitDateEducation(d.education, font, p, contentW, "EDUCATION"))
        append(renderSkillsInline(d.skills, font, p, "CORE SKILLS"))
        append(renderProjectsCompact(d.projects, font, p, contentW, "PROJECTS"))
        append(renderCertsAndLangs(d, font, p))
    }

    // =========================================================================
    // 10. CASCADE — Reverse-Chronological Vertical Accent Timeline
    // =========================================================================
    fun buildTimelineChronoBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1520
        val primary = hex(p.primaryHex)
        val lightBg = hex(p.lightBgHex)
        append(para(d.fullName.ifBlank { "Your Name" }, font, 50, bold = true, colorHex = "181A1F", spaceAfter = 18, styleId = "Heading1"))
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle.uppercase(), font, 19, bold = true, colorHex = primary, spaceAfter = 45))
        }
        val contact = d.contactSummaryLine("   •   ")
        if (contact.isNotBlank()) {
            append(para(contact, font, 17, colorHex = "525864", spaceAfter = 150, bottomBorderHex = hex(p.borderHex), bottomBorderSize = 8))
        }
        if (d.summary.isNotBlank()) {
            append(para(d.summary, font, 18, colorHex = "2B3038", spaceAfter = 140, line = 280))
        }

        val validExp = d.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
        if (validExp.isNotEmpty()) {
            append(sectionHeader("CAREER TIMELINE", font, primary, primary))
            val dateW = 2400
            val detailW = contentW - dateW
            val rows = validExp.map { exp ->
                val dateXml = para(exp.period.ifBlank { "—" }, font, 17, bold = true, colorHex = primary, spaceAfter = 12, line = 240) +
                    if (exp.location.isNotBlank()) para(exp.location, font, 15, colorHex = "626873", spaceAfter = 0) else ""
                val detailXml = buildString {
                    append(para(exp.role.ifBlank { "Role" }, font, 20, bold = true, colorHex = "181A1F", spaceAfter = 14))
                    if (exp.company.isNotBlank()) {
                        append(para(exp.company, font, 18, italic = true, colorHex = hex(p.secondaryHex), spaceAfter = 34))
                    }
                    splitBullets(exp.highlights).forEach { b ->
                        append(bulletPara(b, font, 17, "2B3038", primary, spaceAfter = 24))
                    }
                }
                listOf(
                    Cell(dateXml, dateW, fill = lightBg, padTop = 90, padBottom = 100, padLeft = 100, padRight = 100),
                    Cell(detailXml, detailW, fill = "FFFFFF", leftBorderHex = primary, leftBorderSize = 18, padTop = 80, padBottom = 110, padLeft = 180, padRight = 40)
                )
            }
            append(table(listOf(dateW, detailW), rows))
            append(spacer(110))
        }

        append(renderSplitDateEducation(d.education, font, p, contentW, "EDUCATION"))
        append(renderSkillsInline(d.skills, font, p, "KEY SKILLS"))
        append(renderProjectsCompact(d.projects, font, p, contentW, "KEY PROJECTS"))
        append(renderCertsAndLangs(d, font, p))
    }

    // =========================================================================
    // 11. MONARCH — Boardroom / C-Suite Executive Resume
    // =========================================================================
    fun buildBoardroomExecutiveBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1520
        val primary = hex(p.primaryHex)
        append(
            para(
                text = d.fullName.ifBlank { "Your Name" }.uppercase(),
                font = font, sizeHalfPt = 48, bold = true, colorHex = primary,
                align = "center", spaceAfter = 24,
                topBorderHex = primary, topBorderSize = 16,
                styleId = "Heading1"
            )
        )
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle.uppercase(), font, 20, bold = true, colorHex = "363B42", align = "center", spaceAfter = 35))
        }
        val contact = d.contactSummaryLine("  •  ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact, font = font, sizeHalfPt = 16, colorHex = "4D5461",
                    align = "center", spaceAfter = 160,
                    bottomBorderHex = primary, bottomBorderSize = 16
                )
            )
        }
        if (d.summary.isNotBlank()) {
            val bandXml = para("EXECUTIVE PROFILE", font, 17, bold = true, colorHex = primary, spaceAfter = 36) +
                para(d.summary, font, 18, colorHex = "26292E", spaceAfter = 0, line = 280)
            append(
                table(
                    listOf(contentW),
                    listOf(listOf(Cell(bandXml, contentW, fill = hex(p.lightBgHex), padTop = 140, padBottom = 140, padLeft = 200, padRight = 200, allBorderHex = hex(p.borderHex))))
                )
            )
            append(spacer(130))
        }
        append(renderSkillsThreeColumn(d.skills, font, p, contentW, "EXECUTIVE COMPETENCIES"))
        append(renderSplitDateExperience(d.experience, font, p, contentW, "LEADERSHIP EXPERIENCE"))
        append(renderSplitDateEducation(d.education, font, p, contentW, "EDUCATION & CREDENTIALS"))
        append(renderProjectsCompact(d.projects, font, p, contentW, "STRATEGIC INITIATIVES"))
        append(renderCertsAndLangs(d, font, p, certHeading = "BOARD HONORS & CERTIFICATIONS"))
    }

    // =========================================================================
    // 12. EDITORIAL — Clean Split Two-Column (White Main + Tinted Right Column)
    // =========================================================================
    fun buildTwoColumnCleanBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1520
        val primary = hex(p.primaryHex)
        val rightW = (contentW * 0.34).toInt()
        val leftW = contentW - rightW

        append(para(d.fullName.ifBlank { "Your Name" }, font, 50, bold = true, colorHex = "181A1F", spaceAfter = 18, styleId = "Heading1"))
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 22, bold = true, colorHex = primary, spaceAfter = 40))
        }
        val contact = d.contactSummaryLine("  ·  ")
        if (contact.isNotBlank()) {
            append(para(contact, font, 16, colorHex = "5A606B", spaceAfter = 150, bottomBorderHex = primary, bottomBorderSize = 10))
        }

        val leftXml = buildString {
            if (d.summary.isNotBlank()) {
                append(sectionHeader("PROFILE", font, primary, hex(p.borderHex), spaceBefore = 40))
                append(para(d.summary, font, 18, colorHex = "2B3038", spaceAfter = 120, line = 276))
            }
            append(renderCompactExperience(d.experience, font, p, "EXPERIENCE"))
            append(renderProjectsCompact(d.projects, font, p, leftW - 180, "PROJECTS"))
        }

        val rightXml = buildString {
            append(renderCompactEducation(d.education, font, p, "EDUCATION"))
            val skills = d.skills.map { it.trim() }.filter { it.isNotEmpty() }
            if (skills.isNotEmpty()) {
                append(sectionHeader("SKILLS", font, primary, primary, spaceBefore = 80))
                skills.forEach { append(bulletPara(it, font, 16, "2B3038", primary, spaceAfter = 28)) }
                append(spacer(80))
            }
            val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
            if (certs.isNotEmpty()) {
                append(sectionHeader("CERTIFICATIONS", font, primary, hex(p.borderHex), spaceBefore = 60))
                certs.forEach { append(para(it, font, 16, colorHex = "2B3038", spaceAfter = 34, line = 236)) }
                append(spacer(80))
            }
            val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
            if (langs.isNotEmpty()) {
                append(sectionHeader("LANGUAGES", font, primary, hex(p.borderHex), spaceBefore = 60))
                langs.forEach { append(para(it, font, 16, colorHex = "2B3038", spaceAfter = 28)) }
            }
        }

        append(
            table(
                listOf(leftW, rightW),
                listOf(
                    listOf(
                        Cell(leftXml, leftW, fill = "FFFFFF", padTop = 60, padBottom = 60, padLeft = 0, padRight = 220),
                        Cell(rightXml, rightW, fill = hex(p.lightBgHex), leftBorderHex = hex(p.borderHex), leftBorderSize = 8, padTop = 100, padBottom = 120, padLeft = 180, padRight = 140)
                    )
                )
            )
        )
    }

    // =========================================================================
    // 13. BLUEPRINT — High-Density 1-Page Compact Pro
    // =========================================================================
    fun buildCompactProBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1240
        val primary = hex(p.primaryHex)
        val headerLeft = para(d.fullName.ifBlank { "Your Name" }, font, 40, bold = true, colorHex = primary, spaceAfter = 10, styleId = "Heading1") +
            if (d.jobTitle.isNotBlank()) para(d.jobTitle, font, 18, bold = true, colorHex = "333840", spaceAfter = 0) else ""
        val headerRight = listOf(d.email, d.phone, d.location, d.linkedin, d.website)
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .let { lines ->
                lines.lineSequence().joinToString("") { line ->
                    para(line, font, 15, colorHex = "4D5461", align = "right", spaceAfter = 12, line = 200)
                }
            }
        append(
            table(
                listOf((contentW * 0.56).toInt(), contentW - (contentW * 0.56).toInt()),
                listOf(
                    listOf(
                        Cell(headerLeft, (contentW * 0.56).toInt(), padTop = 20, padBottom = 80, padLeft = 0, padRight = 80),
                        Cell(headerRight, contentW - (contentW * 0.56).toInt(), padTop = 20, padBottom = 80, padLeft = 80, padRight = 0)
                    )
                )
            )
        )
        append(para("", font, 8, spaceAfter = 60, bottomBorderHex = primary, bottomBorderSize = 10))
        if (d.summary.isNotBlank()) {
            append(para(d.summary, font, 17, colorHex = "2B3038", spaceAfter = 80, line = 240))
        }
        append(renderSkillsThreeColumn(d.skills, font, p, contentW, "TECHNICAL & CORE SKILLS"))
        append(renderSplitDateExperience(d.experience, font, p, contentW, "EXPERIENCE"))
        append(renderProjectsCompact(d.projects, font, p, contentW, "PROJECTS"))
        append(renderSplitDateEducation(d.education, font, p, contentW, "EDUCATION"))
        append(renderCertsAndLangs(d, font, p))
    }

    // =========================================================================
    // 14. VERITAS — Traditional Corporate Reverse-Chronological
    // =========================================================================
    fun buildClassicChronoBody(p: ResumeColorPalette, d: ResumeData, font: String): String = buildString {
        val contentW = PAGE_W_TWIPS - 1520
        val primary = hex(p.primaryHex)
        append(para(d.fullName.ifBlank { "Your Name" }, font, 46, bold = true, colorHex = "181A1F", spaceAfter = 18, styleId = "Heading1"))
        if (d.jobTitle.isNotBlank()) {
            append(para(d.jobTitle, font, 20, italic = true, colorHex = primary, spaceAfter = 40))
        }
        val contact = d.contactSummaryLine("  •  ")
        if (contact.isNotBlank()) {
            append(
                para(
                    text = contact, font = font, sizeHalfPt = 17, colorHex = "464B54",
                    spaceAfter = 150,
                    topBorderHex = hex(p.borderHex), topBorderSize = 6,
                    bottomBorderHex = primary, bottomBorderSize = 12
                )
            )
        }
        if (d.summary.isNotBlank()) {
            append(sectionHeader("SUMMARY", font, primary, primary))
            append(para(d.summary, font, 18, colorHex = "26292E", spaceAfter = 115, line = 280))
        }
        append(renderSplitDateExperience(d.experience, font, p, contentW, "PROFESSIONAL EXPERIENCE"))
        append(renderSplitDateEducation(d.education, font, p, contentW, "EDUCATION"))
        append(renderSkillsInline(d.skills, font, p, "SKILLS"))
        append(renderProjectsCompact(d.projects, font, p, contentW, "SELECTED PROJECTS"))
        append(renderCertsAndLangs(d, font, p))
    }

    // =========================================================================
    // Shared section builders
    // =========================================================================
    private fun renderSplitDateExperience(
        items: List<ResumeExperience>,
        font: String,
        p: ResumeColorPalette,
        contentW: Int,
        heading: String
    ): String {
        val valid = items.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
        if (valid.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        val dateW = 2400
        val leftW = contentW - dateW
        return buildString {
            append(sectionHeader(heading, font, primary, primary))
            valid.forEachIndexed { idx, exp ->
                val titleXml = para(exp.role.ifBlank { "Role" }, font, 19, bold = true, colorHex = "181A1F", spaceAfter = 8, line = 236) +
                    listOf(exp.company, exp.location).filter { it.isNotBlank() }.joinToString(" — ").let { sub ->
                        if (sub.isNotEmpty()) para(sub, font, 17, italic = true, colorHex = primary, spaceAfter = 0, line = 224) else ""
                    }
                val dateXml = para(exp.period, font, 17, bold = true, colorHex = "4D5461", align = "right", spaceAfter = 0, line = 236)
                append(
                    table(
                        listOf(leftW, dateW),
                        listOf(
                            listOf(
                                Cell(titleXml, leftW, padTop = 20, padBottom = 30, padLeft = 0, padRight = 60),
                                Cell(dateXml, dateW, padTop = 20, padBottom = 30, padLeft = 40, padRight = 0)
                            )
                        )
                    )
                )
                splitBullets(exp.highlights).forEach { b ->
                    append(bulletPara(b, font, 17, "2B3038", primary, spaceAfter = 24))
                }
                if (idx < valid.lastIndex) append(spacer(65)) else append(spacer(105))
            }
        }
    }

    private fun renderSplitDateEducation(
        items: List<ResumeEducation>,
        font: String,
        p: ResumeColorPalette,
        contentW: Int,
        heading: String
    ): String {
        val valid = items.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
        if (valid.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        val dateW = 2200
        val leftW = contentW - dateW
        return buildString {
            append(sectionHeader(heading, font, primary, primary))
            valid.forEachIndexed { idx, edu ->
                val titleXml = para(edu.degree.ifBlank { "Degree" }, font, 18, bold = true, colorHex = "181A1F", spaceAfter = 6) +
                    listOf(edu.institution, edu.location).filter { it.isNotBlank() }.joinToString(", ").let { school ->
                        if (school.isNotEmpty()) para(school, font, 17, colorHex = primary, spaceAfter = 0) else ""
                    }
                val dateXml = para(edu.year, font, 17, bold = true, colorHex = "4D5461", align = "right", spaceAfter = 0)
                append(
                    table(
                        listOf(leftW, dateW),
                        listOf(
                            listOf(
                                Cell(titleXml, leftW, padTop = 18, padBottom = 18, padLeft = 0, padRight = 60),
                                Cell(dateXml, dateW, padTop = 18, padBottom = 18, padLeft = 40, padRight = 0)
                            )
                        )
                    )
                )
                if (edu.details.isNotBlank()) {
                    append(para(edu.details, font, 16, colorHex = "4D5461", spaceAfter = 20))
                }
                if (idx < valid.lastIndex) append(spacer(45)) else append(spacer(95))
            }
        }
    }

    private fun renderCompactExperience(items: List<ResumeExperience>, font: String, p: ResumeColorPalette, heading: String): String {
        val valid = items.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
        if (valid.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        return buildString {
            append(sectionHeader(heading, font, primary, primary, spaceBefore = 40))
            valid.forEachIndexed { idx, exp ->
                val line = listOf(exp.role.ifBlank { "Role" }, exp.period).filter { it.isNotBlank() }.joinToString("  •  ")
                append(para(line, font, 18, bold = true, colorHex = "181A1F", spaceAfter = 10))
                if (exp.company.isNotBlank()) {
                    append(para(exp.company, font, 16, italic = true, colorHex = primary, spaceAfter = 22))
                }
                splitBullets(exp.highlights).forEach { b ->
                    append(bulletPara(b, font, 16, "2B3038", primary, spaceAfter = 22))
                }
                if (idx < valid.lastIndex) append(spacer(55)) else append(spacer(85))
            }
        }
    }

    private fun renderCompactEducation(items: List<ResumeEducation>, font: String, p: ResumeColorPalette, heading: String): String {
        val valid = items.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
        if (valid.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        return buildString {
            append(sectionHeader(heading, font, primary, primary, spaceBefore = 20))
            valid.forEach { edu ->
                append(para(edu.degree.ifBlank { "Degree" }, font, 17, bold = true, colorHex = "181A1F", spaceAfter = 8))
                val meta = listOf(edu.institution, edu.year).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotEmpty()) append(para(meta, font, 16, colorHex = primary, spaceAfter = 12))
                if (edu.details.isNotBlank()) append(para(edu.details, font, 15, colorHex = "4D5461", spaceAfter = 35))
            }
        }
    }

    private fun renderProjectsCompact(
        items: List<ResumeProject>,
        font: String,
        p: ResumeColorPalette,
        contentW: Int,
        heading: String
    ): String {
        val valid = items.filter { it.name.isNotBlank() || it.description.isNotBlank() }
        if (valid.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        val dateW = 1400.coerceAtMost((contentW * 0.25).toInt())
        val leftW = (contentW - dateW).coerceAtLeast(1800)
        return buildString {
            append(sectionHeader(heading, font, primary, primary))
            valid.forEachIndexed { idx, proj ->
                val titleXml = para(proj.name.ifBlank { "Project" }, font, 18, bold = true, colorHex = "181A1F", spaceAfter = 6) +
                    if (proj.roleOrTech.isNotBlank()) para(proj.roleOrTech, font, 16, italic = true, colorHex = primary, spaceAfter = 0) else ""
                val yearXml = para(proj.linkOrYear, font, 16, colorHex = "4D5461", align = "right", spaceAfter = 0)
                append(
                    table(
                        listOf(leftW, dateW),
                        listOf(listOf(Cell(titleXml, leftW, padTop = 14, padBottom = 14, padLeft = 0, padRight = 50), Cell(yearXml, dateW, padTop = 14, padBottom = 14, padLeft = 20, padRight = 0)))
                    )
                )
                if (proj.description.isNotBlank()) {
                    append(para(proj.description, font, 17, colorHex = "2B3038", spaceAfter = 22, line = 250))
                }
                if (idx < valid.lastIndex) append(spacer(40)) else append(spacer(85))
            }
        }
    }

    private fun renderSkillsThreeColumn(
        skills: List<String>,
        font: String,
        p: ResumeColorPalette,
        contentW: Int,
        heading: String
    ): String {
        val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        val cols = 3
        val colW = contentW / cols
        val rows = clean.chunked(cols).map { chunk ->
            List(cols) { i ->
                val label = chunk.getOrNull(i).orEmpty()
                Cell(
                    content = if (label.isNotEmpty()) para("• $label", font, 16, colorHex = "26292E", spaceAfter = 0, line = 216) else para("", font, 14, spaceAfter = 0),
                    width = colW,
                    padTop = 28, padBottom = 28, padLeft = 40, padRight = 40
                )
            }
        }
        return buildString {
            append(sectionHeader(heading, font, primary, primary))
            append(table(List(cols) { colW }, rows))
            append(spacer(90))
        }
    }

    private fun renderSkillsInline(skills: List<String>, font: String, p: ResumeColorPalette, heading: String): String {
        val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return ""
        val primary = hex(p.primaryHex)
        return sectionHeader(heading, font, primary, primary) +
            para(clean.joinToString("   •   "), font, 17, colorHex = "2B3038", spaceAfter = 100, line = 270)
    }

    private fun renderCertsAndLangs(d: ResumeData, font: String, p: ResumeColorPalette, certHeading: String = "CERTIFICATIONS"): String = buildString {
        val primary = hex(p.primaryHex)
        val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
        if (certs.isNotEmpty()) {
            append(sectionHeader(certHeading, font, primary, hex(p.borderHex)))
            certs.forEach { append(bulletPara(it, font, 17, "2B3038", primary, spaceAfter = 22)) }
            append(spacer(70))
        }
        val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
        if (langs.isNotEmpty()) {
            append(sectionHeader("LANGUAGES", font, primary, hex(p.borderHex)))
            append(para(langs.joinToString("   •   "), font, 17, colorHex = "2B3038", spaceAfter = 60))
        }
    }

    private data class Cell(
        val content: String,
        val width: Int,
        val fill: String = "FFFFFF",
        val padTop: Int = 50,
        val padBottom: Int = 50,
        val padLeft: Int = 60,
        val padRight: Int = 60,
        val leftBorderHex: String? = null,
        val leftBorderSize: Int = 18,
        val allBorderHex: String? = null
    )

    private fun table(colWidths: List<Int>, rows: List<List<Cell>>): String = buildString {
        append("""<w:tbl><w:tblPr><w:tblW w:w="${colWidths.sum()}" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        append("""<w:tblBorders><w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/></w:tblBorders>""")
        append("""</w:tblPr><w:tblGrid>""")
        colWidths.forEach { append("""<w:gridCol w:w="$it"/>""") }
        append("</w:tblGrid>")
        rows.forEach { row ->
            append("<w:tr>")
            row.forEach { c ->
                append("""<w:tc><w:tcPr><w:tcW w:w="${c.width}" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="${c.fill}"/>""")
                val lBdr = when {
                    c.leftBorderHex != null -> """<w:left w:val="single" w:sz="${c.leftBorderSize}" w:space="0" w:color="${c.leftBorderHex}"/>"""
                    c.allBorderHex != null -> """<w:left w:val="single" w:sz="6" w:space="0" w:color="${c.allBorderHex}"/>"""
                    else -> """<w:left w:val="none"/>"""
                }
                val rest = if (c.allBorderHex != null) {
                    """<w:top w:val="single" w:sz="6" w:space="0" w:color="${c.allBorderHex}"/><w:right w:val="single" w:sz="6" w:space="0" w:color="${c.allBorderHex}"/><w:bottom w:val="single" w:sz="6" w:space="0" w:color="${c.allBorderHex}"/>"""
                } else """<w:top w:val="none"/><w:right w:val="none"/><w:bottom w:val="none"/>"""
                append("<w:tcBorders>$lBdr$rest</w:tcBorders>")
                append("""<w:tcMar><w:top w:w="${c.padTop}" w:type="dxa"/><w:left w:w="${c.padLeft}" w:type="dxa"/><w:bottom w:w="${c.padBottom}" w:type="dxa"/><w:right w:w="${c.padRight}" w:type="dxa"/></w:tcMar>""")
                append("</w:tcPr>${c.content.ifBlank { "<w:p/>" }}</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun sectionHeader(title: String, font: String, colorHex: String, ruleHex: String, spaceBefore: Int = 90): String =
        para(title, font, 19, bold = true, colorHex = colorHex, spaceBefore = spaceBefore, spaceAfter = 58, bottomBorderHex = ruleHex, bottomBorderSize = 8, styleId = "Heading2")

    private fun para(
        text: String,
        font: String,
        sizeHalfPt: Int = 18,
        bold: Boolean = false,
        italic: Boolean = false,
        colorHex: String = "22252A",
        align: String = "left",
        spaceBefore: Int = 0,
        spaceAfter: Int = 34,
        line: Int = 250,
        topBorderHex: String? = null,
        topBorderSize: Int = 6,
        bottomBorderHex: String? = null,
        bottomBorderSize: Int = 6,
        styleId: String? = null
    ): String {
        val pStyle = if (styleId != null) """<w:pStyle w:val="$styleId"/>""" else ""
        val jc = if (align != "left") """<w:jc w:val="$align"/>""" else ""
        val borders = buildString {
            if (topBorderHex != null) append("""<w:top w:val="single" w:sz="$topBorderSize" w:space="6" w:color="${hex(topBorderHex)}"/>""")
            if (bottomBorderHex != null) append("""<w:bottom w:val="single" w:sz="$bottomBorderSize" w:space="4" w:color="${hex(bottomBorderHex)}"/>""")
        }
        val pBdr = if (borders.isNotEmpty()) "<w:pBdr>$borders</w:pBdr>" else ""
        val b = if (bold) "<w:b/>" else ""
        val i = if (italic) "<w:i/>" else ""
        return """<w:p><w:pPr>$pStyle$jc$pBdr<w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="$line" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/>$b$i<w:color w:val="${hex(colorHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""
    }

    private fun bulletPara(text: String, font: String, sizeHalfPt: Int, textHex: String, bulletHex: String, spaceAfter: Int = 24): String =
        """<w:p><w:pPr><w:ind w:left="220" w:hanging="140"/><w:spacing w:before="0" w:after="$spaceAfter" w:line="246" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}"/><w:b/><w:color w:val="${hex(bulletHex)}"/><w:sz w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">• </w:t></w:r><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/><w:color w:val="${hex(textHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""

    private fun spacer(afterTwips: Int): String =
        """<w:p><w:pPr><w:spacing w:before="0" w:after="$afterTwips" w:line="60" w:lineRule="exact"/></w:pPr></w:p>"""

    private fun splitBullets(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }
            .toList()

    private fun hex(raw: String): String = raw.trim().removePrefix("#").uppercase().take(6).padStart(6, '0')

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

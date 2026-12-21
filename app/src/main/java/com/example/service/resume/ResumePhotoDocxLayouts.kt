package com.example.service.resume

/**
 * Three photo-enabled OOXML (.docx) resume layouts inspired by modern executive,
 * minimalist portrait sidebar, and duotone split designs.
 */
internal object ResumePhotoDocxLayouts {

    private const val PAGE_W_TWIPS = 11906
    private const val EMU_PER_INCH = 914400

    // =========================================================================
    // 15. SOVEREIGN — Dark banner header + circular portrait + tinted sidebar
    // =========================================================================
    fun buildPhotoBannerSidebarBody(
        p: ResumeColorPalette,
        d: ResumeData,
        font: String,
        photoRelId: String?
    ): String = buildString {
        val leftW = 3900
        val rightW = PAGE_W_TWIPS - leftW
        val primary = hex(p.primaryHex)
        val sidebarBg = "ECEFF3"

        // Top dark header row with circular portrait on left + uppercase name/title on right
        val photoCellXml = if (photoRelId != null) {
            val sizeEmu = (1.52 * EMU_PER_INCH).toInt()
            inlineImagePara(photoRelId, sizeEmu, sizeEmu, align = "center", docPrId = 101, name = "ProfilePhoto")
        } else {
            para(" ", font, 28, colorHex = "FFFFFF", align = "center", spaceAfter = 0)
        }

        val bannerTitleXml = buildString {
            append(
                para(
                    text = d.fullName.ifBlank { "Your Name" }.uppercase(),
                    font = font, sizeHalfPt = 48, bold = true, colorHex = "FFFFFF",
                    spaceBefore = 180, spaceAfter = 35, line = 250, styleId = "Heading1"
                )
            )
            if (d.jobTitle.isNotBlank()) {
                append(
                    para(
                        text = d.jobTitle.uppercase(),
                        font = font, sizeHalfPt = 19, colorHex = "DCE4EE",
                        spaceAfter = 60
                    )
                )
            }
        }

        append(
            table(
                listOf(leftW, rightW),
                listOf(
                    listOf(
                        Cell(photoCellXml, leftW, fill = primary, padTop = 260, padBottom = 220, padLeft = 240, padRight = 180),
                        Cell(bannerTitleXml, rightW, fill = primary, padTop = 320, padBottom = 220, padLeft = 300, padRight = 500)
                    )
                )
            )
        )

        // Two-column main content below banner
        val sidebarXml = buildString {
            if (d.hasContactInfo()) {
                append(sectionHeading("CONTACT", font, primary, primary, spaceBefore = 40))
                listOf(d.phone, d.email, d.location, d.website, d.linkedin)
                    .filter { it.isNotBlank() }
                    .forEach { append(para(it, font, 16, colorHex = "2B3038", spaceAfter = 45, line = 230)) }
                append(spacer(110))
            }
            val skills = d.skills.map { it.trim() }.filter { it.isNotEmpty() }
            if (skills.isNotEmpty()) {
                append(sectionHeading("SKILLS", font, primary, primary))
                skills.forEach { append(bulletPara(it, font, 16, "2B3038", primary, spaceAfter = 30)) }
                append(spacer(110))
            }
            val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
            if (langs.isNotEmpty()) {
                append(sectionHeading("LANGUAGES", font, primary, primary))
                langs.forEach { append(bulletPara(it, font, 16, "2B3038", primary, spaceAfter = 28)) }
                append(spacer(110))
            }
            val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
            if (certs.isNotEmpty()) {
                append(sectionHeading("REFERENCE & CERTS", font, primary, primary))
                certs.forEach { append(para(it, font, 15, colorHex = "363B42", spaceAfter = 35, line = 226)) }
            }
        }

        val mainW = rightW - 760
        val mainXml = buildString {
            if (d.summary.isNotBlank()) {
                append(sectionHeading("PROFILE", font, primary, primary, spaceBefore = 40))
                append(para(d.summary, font, 17, colorHex = "2B3038", spaceAfter = 120, line = 270))
            }
            append(renderRightDateExperience(d.experience, font, primary, mainW, "WORK EXPERIENCE"))
            append(renderRightDateEducation(d.education, font, primary, mainW, "EDUCATION"))
            append(renderProjectsList(d.projects, font, primary, "PROJECTS"))
        }

        append(
            table(
                listOf(leftW, rightW),
                listOf(
                    listOf(
                        Cell(sidebarXml, leftW, fill = sidebarBg, padTop = 300, padBottom = 640, padLeft = 380, padRight = 280),
                        Cell(mainXml, rightW, fill = "FFFFFF", padTop = 300, padBottom = 640, padLeft = 360, padRight = 400)
                    )
                )
            )
        )
    }

    // =========================================================================
    // 16. VELVET — Soft blush vertical sidebar + rectangular portrait
    // =========================================================================
    fun buildPhotoMinimalSidebarBody(
        p: ResumeColorPalette,
        d: ResumeData,
        font: String,
        photoRelId: String?
    ): String {
        val leftW = 4150
        val rightW = PAGE_W_TWIPS - leftW
        val primary = hex(p.primaryHex)
        val sidebarBg = hex(p.lightBgHex)
        val mainBg = "F7F6F5"

        val leftXml = buildString {
            if (photoRelId != null) {
                val wEmu = (1.92 * EMU_PER_INCH).toInt()
                val hEmu = (2.34 * EMU_PER_INCH).toInt()
                append(inlineImagePara(photoRelId, wEmu, hEmu, align = "center", docPrId = 102, name = "PortraitPhoto"))
                append(spacer(160))
            } else {
                append(spacer(220))
            }
            if (d.summary.isNotBlank()) {
                append(para("PROFILE", font, 19, bold = true, colorHex = "22252A", spaceBefore = 40, spaceAfter = 55))
                append(para(d.summary, font, 17, colorHex = "3A3E44", spaceAfter = 200, line = 270))
            }
            if (d.hasContactInfo()) {
                append(para("CONTACT ME", font, 19, bold = true, colorHex = "22252A", spaceBefore = 80, spaceAfter = 55))
                listOf(d.phone, d.email, d.location, d.linkedin, d.website)
                    .filter { it.isNotBlank() }
                    .forEach { append(para(it, font, 16, colorHex = "3A3E44", spaceAfter = 55, line = 236)) }
                append(spacer(140))
            }
            val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
            if (certs.isNotEmpty()) {
                append(para("CERTIFICATIONS", font, 19, bold = true, colorHex = "22252A", spaceBefore = 60, spaceAfter = 50))
                certs.forEach { append(bulletPara(it, font, 16, "3A3E44", primary, spaceAfter = 32)) }
            }
        }

        val rightXml = buildString {
            append(
                para(
                    text = d.fullName.ifBlank { "Your Name" }.uppercase(),
                    font = font, sizeHalfPt = 52, bold = true, colorHex = "181A1F",
                    spaceBefore = 320, spaceAfter = 25, line = 265, styleId = "Heading1"
                )
            )
            if (d.jobTitle.isNotBlank()) {
                append(para(d.jobTitle, font, 24, italic = true, colorHex = primary, spaceAfter = 280))
            }
            val validEdu = d.education.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
            if (validEdu.isNotEmpty()) {
                append(para("EDUCATION", font, 20, bold = true, colorHex = "1D2024", spaceBefore = 40, spaceAfter = 60))
                validEdu.forEach { edu ->
                    if (edu.institution.isNotBlank()) {
                        append(para(edu.institution.uppercase(), font, 18, italic = true, colorHex = "2B2F36", spaceAfter = 10))
                    }
                    if (edu.year.isNotBlank()) {
                        append(para(edu.year, font, 16, colorHex = primary, spaceAfter = 10))
                    }
                    append(para(edu.degree.ifBlank { "Degree" }, font, 17, bold = true, colorHex = "2B2F36", spaceAfter = 14))
                    if (edu.details.isNotBlank()) {
                        append(para(edu.details, font, 16, italic = true, colorHex = "4D5461", spaceAfter = 95))
                    } else {
                        append(spacer(70))
                    }
                }
            }
            val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
            if (langs.isNotEmpty()) {
                append(para("LANGUAGE", font, 20, bold = true, colorHex = "1D2024", spaceBefore = 110, spaceAfter = 55))
                langs.forEach { append(para(it, font, 17, colorHex = "333840", spaceAfter = 34)) }
                append(spacer(90))
            }
            val skills = d.skills.map { it.trim() }.filter { it.isNotEmpty() }
            if (skills.isNotEmpty()) {
                append(para("COMPUTER SKILLS", font, 20, bold = true, colorHex = "1D2024", spaceBefore = 90, spaceAfter = 55))
                skills.forEach { append(para(it, font, 17, colorHex = "333840", spaceAfter = 30)) }
                append(spacer(90))
            }
            val validExp = d.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
            if (validExp.isNotEmpty()) {
                append(para("EXPERIENCE", font, 20, bold = true, colorHex = "1D2024", spaceBefore = 90, spaceAfter = 60))
                validExp.forEach { exp ->
                    if (exp.company.isNotBlank()) {
                        append(para(exp.company.uppercase(), font, 17, italic = true, colorHex = "2B2F36", spaceAfter = 10))
                    }
                    val roleLine = listOf(exp.role, exp.period).filter { it.isNotBlank() }.joinToString("  •  ")
                    if (roleLine.isNotEmpty()) {
                        append(para(roleLine, font, 17, bold = true, colorHex = primary, spaceAfter = 20))
                    }
                    splitBullets(exp.highlights).forEach { b ->
                        append(para(b, font, 16, colorHex = "3A3E44", spaceAfter = 28, line = 240))
                    }
                    append(spacer(65))
                }
            }
            append(renderProjectsList(d.projects, font, primary, "PROJECTS"))
        }

        return table(
            listOf(leftW, rightW),
            listOf(
                listOf(
                    Cell(leftXml, leftW, fill = sidebarBg, padTop = 440, padBottom = 680, padLeft = 360, padRight = 320),
                    Cell(rightXml, rightW, fill = mainBg, padTop = 360, padBottom = 680, padLeft = 460, padRight = 480)
                )
            )
        )
    }

    // =========================================================================
    // 17. MOSAIC — Duotone teal sidebar + warm amber accent header card
    // =========================================================================
    fun buildPhotoDuotoneSplitBody(
        p: ResumeColorPalette,
        d: ResumeData,
        font: String,
        photoRelId: String?
    ): String {
        val leftW = 3850
        val rightW = PAGE_W_TWIPS - leftW
        val primary = hex(p.primaryHex)
        val secondary = hex(p.secondaryHex)
        val onSecondary = if (isDarkHex(secondary)) "FFFFFF" else "1E2226"

        val sidebarXml = buildString {
            if (photoRelId != null) {
                val wEmu = (1.88 * EMU_PER_INCH).toInt()
                val hEmu = (2.10 * EMU_PER_INCH).toInt()
                append(inlineImagePara(photoRelId, wEmu, hEmu, align = "center", docPrId = 103, name = "SplitPortrait"))
                append(spacer(150))
            } else {
                append(spacer(140))
            }
            if (d.hasContactInfo()) {
                listOf(d.email, d.phone, d.linkedin, d.website, d.location)
                    .filter { it.isNotBlank() }
                    .forEach { append(para("●  $it", font, 15, colorHex = "FFFFFF", spaceAfter = 52, line = 224)) }
                append(spacer(120))
            }
            val skills = d.skills.map { it.trim() }.filter { it.isNotEmpty() }
            if (skills.isNotEmpty()) {
                append(sectionHeading("SKILLS", font, "FFFFFF", "D9E7E9", spaceBefore = 40))
                skills.forEach { append(bulletPara(it, font, 15, "F2F7F7", secondary, spaceAfter = 28)) }
                append(spacer(110))
            }
            val certs = d.certifications.map { it.trim() }.filter { it.isNotEmpty() }
            if (certs.isNotEmpty()) {
                append(sectionHeading("CERTIFICATIONS", font, "FFFFFF", "D9E7E9"))
                certs.forEach { append(bulletPara(it, font, 15, "F2F7F7", secondary, spaceAfter = 30)) }
                append(spacer(110))
            }
            val langs = d.languages.map { it.trim() }.filter { it.isNotEmpty() }
            if (langs.isNotEmpty()) {
                append(sectionHeading("LANGUAGES", font, "FFFFFF", "D9E7E9"))
                langs.forEach { append(bulletPara(it, font, 15, "F2F7F7", secondary, spaceAfter = 26)) }
            }
        }

        val innerW = rightW - 720
        val labelColW = (innerW * 0.34).toInt()
        val detailColW = innerW - labelColW

        val mainXml = buildString {
            // Warm secondary rounded-feel banner card at top of right column
            val bannerInner = para(
                text = d.fullName.ifBlank { "Your Name" },
                font = font, sizeHalfPt = 48, bold = true, colorHex = onSecondary,
                spaceBefore = 20, spaceAfter = 18, line = 250, styleId = "Heading1"
            ) + if (d.jobTitle.isNotBlank()) {
                para(d.jobTitle, font, 22, colorHex = onSecondary, spaceAfter = 10)
            } else ""
            append(
                table(
                    listOf(innerW),
                    listOf(
                        listOf(
                            Cell(bannerInner, innerW, fill = secondary, padTop = 300, padBottom = 280, padLeft = 280, padRight = 240)
                        )
                    )
                )
            )
            append(spacer(140))

            if (d.summary.isNotBlank()) {
                append(sectionHeading("CAREER OBJECTIVE", font, primary, hex(p.borderHex), spaceBefore = 40))
                append(para(d.summary, font, 17, colorHex = "2B3038", spaceAfter = 120, line = 268))
            }

            // 2-column EDUCATION rows
            val validEdu = d.education.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
            if (validEdu.isNotEmpty()) {
                append(sectionHeading("EDUCATION", font, primary, hex(p.borderHex)))
                val eduRows = validEdu.map { edu ->
                    val leftCell = para(edu.institution.ifBlank { "Institution" }, font, 16, bold = true, colorHex = "22252A", spaceAfter = 8) +
                        if (edu.year.isNotBlank()) para(edu.year, font, 15, colorHex = "5A606B", spaceAfter = 0) else ""
                    val rightCell = para(edu.degree.ifBlank { "Degree" }, font, 16, bold = true, colorHex = "22252A", spaceAfter = 10) +
                        if (edu.details.isNotBlank()) para(edu.details, font, 15, colorHex = "3E444E", spaceAfter = 0, line = 224) else ""
                    listOf(
                        Cell(leftCell, labelColW, padTop = 40, padBottom = 70, padLeft = 0, padRight = 100),
                        Cell(rightCell, detailColW, padTop = 40, padBottom = 70, padLeft = 60, padRight = 0)
                    )
                }
                append(table(listOf(labelColW, detailColW), eduRows))
                append(spacer(90))
            }

            // 2-column PROJECT EXPERIENCE rows
            val validProj = d.projects.filter { it.name.isNotBlank() || it.description.isNotBlank() }
            if (validProj.isNotEmpty()) {
                append(sectionHeading("PROJECT EXPERIENCE", font, primary, hex(p.borderHex)))
                val projRows = validProj.map { proj ->
                    val leftCell = para(proj.name.ifBlank { "Project" }, font, 16, bold = true, colorHex = "22252A", spaceAfter = 8) +
                        if (proj.roleOrTech.isNotBlank()) para(proj.roleOrTech, font, 14, colorHex = primary, spaceAfter = 0) else ""
                    val rightCell = if (proj.description.isNotBlank()) {
                        splitBullets(proj.description).joinToString("") { bulletPara(it, font, 15, "2B3038", primary, spaceAfter = 20) }
                    } else para("", font, 14, spaceAfter = 0)
                    listOf(
                        Cell(leftCell, labelColW, padTop = 45, padBottom = 75, padLeft = 0, padRight = 100),
                        Cell(rightCell, detailColW, padTop = 45, padBottom = 75, padLeft = 60, padRight = 0)
                    )
                }
                append(table(listOf(labelColW, detailColW), projRows))
                append(spacer(90))
            }

            // 2-column EXPERIENCE / INTERNSHIP rows
            val validExp = d.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
            if (validExp.isNotEmpty()) {
                append(sectionHeading("INTERNSHIP & EXPERIENCE", font, primary, hex(p.borderHex)))
                val expRows = validExp.map { exp ->
                    val leftCell = para(exp.period.ifBlank { "Recent" }, font, 15, bold = true, colorHex = "2B3038", spaceAfter = 0)
                    val rightCell = buildString {
                        val header = listOf(exp.role, exp.company).filter { it.isNotBlank() }.joinToString(" at ")
                        if (header.isNotEmpty()) append(para(header, font, 16, bold = true, colorHex = "1E2226", spaceAfter = 14))
                        splitBullets(exp.highlights).forEach { b ->
                            append(para(b, font, 15, colorHex = "3E444E", spaceAfter = 20, line = 228))
                        }
                    }
                    listOf(
                        Cell(leftCell, labelColW, padTop = 40, padBottom = 70, padLeft = 0, padRight = 100),
                        Cell(rightCell, detailColW, padTop = 40, padBottom = 70, padLeft = 60, padRight = 0)
                    )
                }
                append(table(listOf(labelColW, detailColW), expRows))
            }
        }

        return table(
            listOf(leftW, rightW),
            listOf(
                listOf(
                    Cell(sidebarXml, leftW, fill = primary, padTop = 260, padBottom = 640, padLeft = 280, padRight = 240),
                    Cell(mainXml, rightW, fill = "F4F5F5", padTop = 260, padBottom = 640, padLeft = 340, padRight = 380)
                )
            )
        )
    }

    // =========================================================================
    // Shared OOXML helpers
    // =========================================================================
    private fun inlineImagePara(
        rId: String,
        cxEmu: Int,
        cyEmu: Int,
        align: String = "center",
        docPrId: Int = 101,
        name: String = "ProfilePhoto"
    ): String {
        val jc = if (align != "left") """<w:jc w:val="$align"/>""" else ""
        return """<w:p><w:pPr>$jc<w:spacing w:before="0" w:after="20"/></w:pPr><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="$cxEmu" cy="$cyEmu"/><wp:docPr id="$docPrId" name="${esc(name)}" descr="Profile Photo"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="$docPrId" name="${esc(name)}"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cxEmu" cy="$cyEmu"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
    }

    private fun renderRightDateExperience(
        items: List<ResumeExperience>,
        font: String,
        primary: String,
        contentW: Int,
        heading: String
    ): String {
        val valid = items.filter { it.role.isNotBlank() || it.company.isNotBlank() || it.highlights.isNotBlank() }
        if (valid.isEmpty()) return ""
        val dateW = 1950
        val leftW = (contentW - dateW).coerceAtLeast(2200)
        return buildString {
            append(sectionHeading(heading, font, primary, primary))
            valid.forEachIndexed { idx, exp ->
                val leftXml = para(exp.company.ifBlank { exp.role }, font, 18, bold = true, colorHex = "181A1F", spaceAfter = 6) +
                    para(if (exp.company.isNotBlank()) exp.role else exp.location, font, 16, italic = true, colorHex = primary, spaceAfter = 0)
                val dateXml = para(exp.period, font, 15, bold = true, colorHex = "555B66", align = "right", spaceAfter = 0)
                append(
                    table(
                        listOf(leftW, dateW),
                        listOf(
                            listOf(
                                Cell(leftXml, leftW, leftBorderHex = primary, leftBorderSize = 10, padTop = 20, padBottom = 20, padLeft = 120, padRight = 50),
                                Cell(dateXml, dateW, padTop = 20, padBottom = 20, padLeft = 30, padRight = 0)
                            )
                        )
                    )
                )
                splitBullets(exp.highlights).forEach { b ->
                    append(bulletPara(b, font, 16, "2B3038", primary, spaceAfter = 22))
                }
                if (idx < valid.lastIndex) append(spacer(65)) else append(spacer(105))
            }
        }
    }

    private fun renderRightDateEducation(
        items: List<ResumeEducation>,
        font: String,
        primary: String,
        contentW: Int,
        heading: String
    ): String {
        val valid = items.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
        if (valid.isEmpty()) return ""
        val dateW = 1750
        val leftW = (contentW - dateW).coerceAtLeast(2200)
        return buildString {
            append(sectionHeading(heading, font, primary, primary))
            valid.forEachIndexed { idx, edu ->
                val leftXml = para(edu.degree.ifBlank { "Degree" }, font, 17, bold = true, colorHex = "181A1F", spaceAfter = 6) +
                    if (edu.institution.isNotBlank()) para(edu.institution, font, 16, colorHex = primary, spaceAfter = 0) else ""
                val dateXml = para(edu.year, font, 15, bold = true, colorHex = "555B66", align = "right", spaceAfter = 0)
                append(
                    table(
                        listOf(leftW, dateW),
                        listOf(
                            listOf(
                                Cell(leftXml, leftW, padTop = 18, padBottom = 18, padLeft = 0, padRight = 50),
                                Cell(dateXml, dateW, padTop = 18, padBottom = 18, padLeft = 30, padRight = 0)
                            )
                        )
                    )
                )
                if (edu.details.isNotBlank()) {
                    append(para(edu.details, font, 15, colorHex = "4D5461", spaceAfter = 22))
                }
                if (idx < valid.lastIndex) append(spacer(45)) else append(spacer(90))
            }
        }
    }

    private fun renderProjectsList(items: List<ResumeProject>, font: String, primary: String, heading: String): String {
        val valid = items.filter { it.name.isNotBlank() || it.description.isNotBlank() }
        if (valid.isEmpty()) return ""
        return buildString {
            append(sectionHeading(heading, font, primary, primary))
            valid.forEach { proj ->
                val title = listOf(proj.name, proj.linkOrYear).filter { it.isNotBlank() }.joinToString(" • ")
                append(para(title, font, 17, bold = true, colorHex = "181A1F", spaceAfter = 8))
                if (proj.description.isNotBlank()) {
                    append(para(proj.description, font, 16, colorHex = "2B3038", spaceAfter = 35, line = 236))
                }
            }
        }
    }

    private data class Cell(
        val content: String,
        val width: Int,
        val fill: String = "FFFFFF",
        val padTop: Int = 40,
        val padBottom: Int = 40,
        val padLeft: Int = 60,
        val padRight: Int = 60,
        val leftBorderHex: String? = null,
        val leftBorderSize: Int = 12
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
                val lBdr = if (c.leftBorderHex != null) {
                    """<w:left w:val="single" w:sz="${c.leftBorderSize}" w:space="0" w:color="${c.leftBorderHex}"/>"""
                } else """<w:left w:val="none"/>"""
                append("""<w:tcBorders>$lBdr<w:top w:val="none"/><w:right w:val="none"/><w:bottom w:val="none"/></w:tcBorders>""")
                append("""<w:tcMar><w:top w:w="${c.padTop}" w:type="dxa"/><w:left w:w="${c.padLeft}" w:type="dxa"/><w:bottom w:w="${c.padBottom}" w:type="dxa"/><w:right w:w="${c.padRight}" w:type="dxa"/></w:tcMar>""")
                append("</w:tcPr>${c.content.ifBlank { "<w:p/>" }}</w:tc>")
            }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    private fun sectionHeading(title: String, font: String, colorHex: String, ruleHex: String, spaceBefore: Int = 80): String =
        para(title, font, 18, bold = true, colorHex = colorHex, spaceBefore = spaceBefore, spaceAfter = 52, bottomBorderHex = ruleHex, bottomBorderSize = 8, styleId = "Heading2")

    private fun para(
        text: String,
        font: String,
        sizeHalfPt: Int = 18,
        bold: Boolean = false,
        italic: Boolean = false,
        colorHex: String = "22252A",
        align: String = "left",
        spaceBefore: Int = 0,
        spaceAfter: Int = 30,
        line: Int = 248,
        bottomBorderHex: String? = null,
        bottomBorderSize: Int = 6,
        styleId: String? = null
    ): String {
        val pStyle = if (styleId != null) """<w:pStyle w:val="$styleId"/>""" else ""
        val jc = if (align != "left") """<w:jc w:val="$align"/>""" else ""
        val pBdr = if (bottomBorderHex != null) {
            """<w:pBdr><w:bottom w:val="single" w:sz="$bottomBorderSize" w:space="4" w:color="${hex(bottomBorderHex)}"/></w:pBdr>"""
        } else ""
        val b = if (bold) "<w:b/>" else ""
        val i = if (italic) "<w:i/>" else ""
        return """<w:p><w:pPr>$pStyle$jc$pBdr<w:spacing w:before="$spaceBefore" w:after="$spaceAfter" w:line="$line" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/>$b$i<w:color w:val="${hex(colorHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""
    }

    private fun bulletPara(text: String, font: String, sizeHalfPt: Int, textHex: String, bulletHex: String, spaceAfter: Int = 24): String =
        """<w:p><w:pPr><w:ind w:left="200" w:hanging="120"/><w:spacing w:before="0" w:after="$spaceAfter" w:line="240" w:lineRule="auto"/></w:pPr><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}"/><w:b/><w:color w:val="${hex(bulletHex)}"/><w:sz w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">• </w:t></w:r><w:r><w:rPr><w:rFonts w:ascii="${esc(font)}" w:hAnsi="${esc(font)}" w:cs="${esc(font)}"/><w:color w:val="${hex(textHex)}"/><w:sz w:val="$sizeHalfPt"/><w:szCs w:val="$sizeHalfPt"/></w:rPr><w:t xml:space="preserve">${esc(text)}</w:t></w:r></w:p>"""

    private fun spacer(afterTwips: Int): String =
        """<w:p><w:pPr><w:spacing w:before="0" w:after="$afterTwips" w:line="60" w:lineRule="exact"/></w:pPr></w:p>"""

    private fun splitBullets(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }
            .toList()

    private fun isDarkHex(raw: String): Boolean {
        val clean = hex(raw)
        val r = clean.substring(0, 2).toIntOrNull(16) ?: 0
        val g = clean.substring(2, 4).toIntOrNull(16) ?: 0
        val b = clean.substring(4, 6).toIntOrNull(16) ?: 0
        return (0.299 * r + 0.587 * g + 0.114 * b) < 150
    }

    private fun hex(raw: String): String = raw.trim().removePrefix("#").uppercase().take(6).padStart(6, '0')

    private fun esc(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

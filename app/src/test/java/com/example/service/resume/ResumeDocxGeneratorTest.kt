package com.example.service.resume

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ResumeDocxGeneratorTest {

    @Test
    fun allSeventeenTemplates_generateValidDocxArchivesWithUserContent() = runBlocking {
        assertEquals(17, ResumeTemplateCatalog.templates.size)
        val tempDir = java.nio.file.Files.createTempDirectory("resume_test_").toFile()
        try {
            val customData = ResumeTemplateCatalog.defaultSampleData.copy(
                fullName = "Kiran & Priya <Test>",
                jobTitle = "Principal Architect",
                email = "kiran@example.com",
                summary = "Built scalable offline document tools & systems."
            )

            ResumeTemplateCatalog.templates.forEach { template ->
                val palette = ResumeTemplateCatalog.paletteById(template.defaultPaletteId)
                val out = File(tempDir, "${template.id}.docx")
                ResumeDocxGenerator.generate(template, palette, customData, out)

                assertTrue("Expected non-empty docx for ${template.id}", out.exists() && out.length() > 500L)

                ZipFile(out).use { zip ->
                    val entryNames = zip.entries().toList().map { it.name }.toSet()
                    assertTrue(entryNames.contains("[Content_Types].xml"))
                    assertTrue(entryNames.contains("_rels/.rels"))
                    assertTrue(entryNames.contains("word/styles.xml"))
                    assertTrue(entryNames.contains("word/_rels/document.xml.rels"))
                    val docXml = zip.getInputStream(zip.getEntry("word/document.xml"))
                        .bufferedReader(Charsets.UTF_8)
                        .readText()
                    assertTrue(
                        "XML escaped name missing for ${template.id}",
                        docXml.contains("Kiran &amp; Priya &lt;Test&gt;", ignoreCase = true)
                    )
                    assertTrue("Job title missing for ${template.id}", docXml.contains("Principal Architect", ignoreCase = true))
                    assertTrue("Email missing for ${template.id}", docXml.contains("kiran@example.com"))
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun chronologySorter_ordersPresentAndNewestDatesFirst() {
        val oldest = ResumeExperience(id = "1", role = "Junior Dev", period = "Jun 2016 – Dec 2018")
        val middleEarly = ResumeExperience(id = "2", role = "Dev", period = "Jan 2019 – Mar 2021")
        val middleLate = ResumeExperience(id = "3", role = "Senior Dev", period = "Apr 2021 – Nov 2022")
        val current = ResumeExperience(id = "4", role = "Staff Engineer", period = "01/2023 – Present")
        val undated = ResumeExperience(id = "5", role = "Volunteer", period = "")

        val sorted = ResumeChronologySorter.sortExperience(listOf(undated, oldest, middleLate, middleEarly, current))
        assertEquals(listOf("4", "3", "2", "1", "5"), sorted.map { it.id })
    }

    @Test
    fun reverseChronologicalTemplate_ordersRolesNewestFirstEvenIfInputIsOldestFirst() = runBlocking {
        val template = ResumeTemplateCatalog.templateById("chronicle")
        val palette = ResumeTemplateCatalog.paletteById(template.defaultPaletteId)
        val oldestFirstData = ResumeData(
            fullName = "Neha Kapoor",
            jobTitle = "Engineering Manager",
            email = "neha@example.com",
            reverseChronological = false, // chronicle should still force newest-first
            experience = listOf(
                ResumeExperience(role = "RoleOldest2015", company = "Alpha", period = "2015 – 2018"),
                ResumeExperience(role = "RoleMiddle2019", company = "Beta", period = "2019 – 2021"),
                ResumeExperience(role = "RoleNewestPresent", company = "Gamma", period = "Mar 2022 – Present")
            )
        )
        val tempFile = File.createTempFile("resume_chrono_", ".docx")
        try {
            ResumeDocxGenerator.generate(template, palette, oldestFirstData, tempFile)
            ZipFile(tempFile).use { zip ->
                val docXml = zip.getInputStream(zip.getEntry("word/document.xml"))
                    .bufferedReader(Charsets.UTF_8)
                    .readText()
                val idxNewest = docXml.indexOf("RoleNewestPresent")
                val idxMiddle = docXml.indexOf("RoleMiddle2019")
                val idxOldest = docXml.indexOf("RoleOldest2015")
                assertTrue("All roles should appear in XML", idxNewest >= 0 && idxMiddle >= 0 && idxOldest >= 0)
                assertTrue("Newest role must appear before middle", idxNewest < idxMiddle)
                assertTrue("Middle role must appear before oldest", idxMiddle < idxOldest)
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun photoTemplates_embedProfilePhotoBytesAndRelationshipsInDocx() = runBlocking {
        val fakePngBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D
        )
        listOf("sovereign", "velvet", "mosaic").forEach { id ->
            val template = ResumeTemplateCatalog.templateById(id)
            val palette = ResumeTemplateCatalog.paletteById(template.defaultPaletteId)
            val out = File.createTempFile("resume_photo_${id}_", ".docx")
            try {
                ResumeDocxGenerator.generate(
                    template = template,
                    palette = palette,
                    data = template.sampleData,
                    outputFile = out,
                    profilePhotoBytes = fakePngBytes,
                    profilePhotoExt = "png"
                )
                ZipFile(out).use { zip ->
                    val names = zip.entries().toList().map { it.name }.toSet()
                    assertTrue("Media file missing for $id", names.contains("word/media/profile_photo.png"))
                    val contentTypes = zip.getInputStream(zip.getEntry("[Content_Types].xml")).bufferedReader().readText()
                    assertTrue("PNG content type missing for $id", contentTypes.contains("image/png"))
                    val rels = zip.getInputStream(zip.getEntry("word/_rels/document.xml.rels")).bufferedReader().readText()
                    assertTrue("rIdPhoto missing in rels for $id", rels.contains("rIdPhoto") && rels.contains("media/profile_photo.png"))
                    val docXml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
                    assertTrue("w:drawing missing in document.xml for $id", docXml.contains("<w:drawing>") && docXml.contains("r:embed=\"rIdPhoto\""))
                }
            } finally {
                out.delete()
            }
        }
    }

    @Test
    fun emptyData_stillGeneratesValidDocxWithoutCrash() = runBlocking {
        val tempFile = File.createTempFile("resume_empty_", ".docx")
        try {
            val template = ResumeTemplateCatalog.templates.first()
            val palette = ResumeTemplateCatalog.palettes.first()
            ResumeDocxGenerator.generate(template, palette, ResumeTemplateCatalog.emptyData(), tempFile)
            assertTrue(tempFile.exists() && tempFile.length() > 300L)
            ZipFile(tempFile).use { zip ->
                val docXml = zip.getInputStream(zip.getEntry("word/document.xml"))
                    .bufferedReader(Charsets.UTF_8)
                    .readText()
                assertTrue(docXml.contains("Your Name"))
            }
        } finally {
            tempFile.delete()
        }
    }
}

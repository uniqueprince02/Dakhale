package com.example

import android.content.Intent
import com.example.data.SettingsMigrationEngine
import com.example.model.DocType
import com.example.model.RecentFileItem
import com.example.service.FileNamingEngine
import com.example.service.IncomingIntentParser
import com.example.service.PdfEncryptionCipher
import com.example.service.PdfPermissionConfig
import com.example.service.PdfSecurityEngine
import com.example.service.PdfUnlockStatus
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfSecurityAndUnlockTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createRichSamplePdf(file: File): File {
        PDDocument().use { doc ->
            doc.documentInformation.title = "Quarterly Financial Report"
            doc.documentInformation.author = "Paperly QA"
            doc.documentInformation.subject = "Security Roundtrip"

            val page1 = PDPage(PDRectangle.A4)
            val page2 = PDPage(PDRectangle.A4)
            doc.addPage(page1)
            doc.addPage(page2)

            PDPageContentStream(doc, page1).use { cs ->
                cs.addRect(72f, 680f, 200f, 40f)
                cs.fill()
            }

            val note = PDAnnotationText().apply {
                rectangle = PDRectangle(100f, 620f, 24f, 24f)
                contents = "Reviewed"
            }
            page1.annotations.add(note)

            val outline = PDDocumentOutline()
            val item1 = PDOutlineItem().apply {
                title = "Summary"
                destination = PDPageFitDestination().apply { page = page1 }
            }
            val item2 = PDOutlineItem().apply {
                title = "Appendix"
                destination = PDPageFitDestination().apply { page = page2 }
            }
            outline.addLast(item1)
            outline.addLast(item2)
            doc.documentCatalog.documentOutline = outline

            val acroForm = PDAcroForm(doc)
            val textField = PDTextField(acroForm).apply {
                partialName = "signer_name"
                cosObject.setString(COSName.V, "Alex")
            }
            acroForm.fields.add(textField)
            doc.documentCatalog.acroForm = acroForm

            doc.save(file)
        }
        return file
    }

    private fun createEncryptedPdf(
        sourcePdf: File,
        outFile: File,
        openPassword: String,
        ownerPassword: String,
        keyLengthBits: Int,
        preferAes: Boolean,
        permissions: AccessPermission = AccessPermission()
    ): File {
        PDDocument.load(sourcePdf).use { doc ->
            val policy = StandardProtectionPolicy(ownerPassword, openPassword, permissions).apply {
                encryptionKeyLength = keyLengthBits
                isPreferAES = preferAes
                this.permissions = permissions
            }
            doc.protect(policy)
            doc.save(outFile)
        }
        return outFile
    }

    @Test
    fun inspectAndUnlock_supportsRc4_Aes128_Aes256_andPreservesStructure() {
        val plain = createRichSamplePdf(tempFolder.newFile("plain.pdf"))

        val cases = listOf(
            Triple("rc4_40.pdf", 40 to false, PdfEncryptionCipher.RC4_40),
            Triple("rc4_128.pdf", 128 to false, PdfEncryptionCipher.RC4_128),
            Triple("aes_128.pdf", 128 to true, PdfEncryptionCipher.AES_128),
            Triple("aes_256.pdf", 256 to true, PdfEncryptionCipher.AES_256)
        )

        for ((name, crypto, expectedCipher) in cases) {
            val (bits, preferAes) = crypto
            val encrypted = createEncryptedPdf(
                sourcePdf = plain,
                outFile = tempFolder.newFile(name),
                openPassword = "open-$bits-$preferAes",
                ownerPassword = "owner-$bits-$preferAes",
                keyLengthBits = bits,
                preferAes = preferAes
            )

            // Unauthenticated inspection detects encryption + open password requirement
            val initialInspection = PdfSecurityEngine.inspectPdf(encrypted)
            assertTrue("Expected encrypted for $name", initialInspection.isEncrypted)
            assertTrue("Expected open password required for $name", initialInspection.requiresOpenPassword)
            assertFalse(initialInspection.isCorrupt)
            assertEquals("Cipher mismatch for $name", expectedCipher, initialInspection.cipher)

            // Wrong password is rejected cleanly (never bypassed)
            val wrongChars = "wrong-pass".toCharArray()
            val outWrong = tempFolder.newFile("wrong_$name")
            val wrongRes = PdfSecurityEngine.unlockPdf(
                sourceFile = encrypted,
                password = wrongChars,
                outputFile = outWrong,
                wipePassword = true
            )
            assertEquals(PdfUnlockStatus.WRONG_PASSWORD, wrongRes.status)
            assertArrayEquals("Wrong password buffer must be wiped", CharArray(wrongChars.size) { '\u0000' }, wrongChars)

            // Valid password unlocks copy while leaving original encrypted untouched
            val validChars = "open-$bits-$preferAes".toCharArray()
            val outOk = tempFolder.newFile("unlocked_$name")
            val okRes = PdfSecurityEngine.unlockPdf(
                sourceFile = encrypted,
                password = validChars,
                outputFile = outOk,
                wipePassword = true
            )
            assertEquals("Unlock failed for $name: ${okRes.errorMessage}", PdfUnlockStatus.SUCCESS, okRes.status)
            assertEquals(2, okRes.pageCount)
            assertArrayEquals("Valid password buffer must be wiped", CharArray(validChars.size) { '\u0000' }, validChars)

            // Original stays encrypted
            assertTrue(PdfSecurityEngine.inspectPdf(encrypted).requiresOpenPassword)

            // Unlocked output is plaintext and preserves pages, metadata, bookmarks, annotations, and AcroForm
            val postInspection = PdfSecurityEngine.inspectPdf(outOk)
            assertFalse(postInspection.isEncrypted)
            assertFalse(postInspection.hasRestrictions)
            PDDocument.load(outOk).use { unlockedDoc ->
                assertEquals(2, unlockedDoc.numberOfPages)
                assertEquals("Quarterly Financial Report", unlockedDoc.documentInformation.title)
                assertEquals("Paperly QA", unlockedDoc.documentInformation.author)
                assertEquals("Security Roundtrip", unlockedDoc.documentInformation.subject)
                val outline = unlockedDoc.documentCatalog.documentOutline
                assertNotNull(outline)
                assertEquals("Summary", outline!!.firstChild?.title)
                assertEquals("Appendix", outline.firstChild?.nextSibling?.title)
                val acroDict = unlockedDoc.documentCatalog.cosObject.getDictionaryObject(COSName.ACRO_FORM) as? COSDictionary
                assertNotNull(acroDict)
                val fieldsArray = acroDict!!.getDictionaryObject(COSName.FIELDS) as? COSArray
                assertNotNull(fieldsArray)
                assertTrue(fieldsArray!!.size() >= 1)
                val firstField = fieldsArray.getObject(0) as? COSDictionary
                assertNotNull(firstField)
                assertEquals("signer_name", firstField!!.getString(COSName.T))
                assertEquals("Alex", firstField.getString(COSName.V))
                assertTrue(unlockedDoc.getPage(0).annotations.any { it.contents == "Reviewed" })
            }
        }
    }

    @Test
    fun restrictionsOnlyPdf_requiresExactOwnerPasswordToRemoveRestrictions() {
        val plain = createRichSamplePdf(tempFolder.newFile("plain_restrict.pdf"))
        val perms = AccessPermission().apply {
            setCanPrint(false)
            setCanExtractContent(false)
            setCanExtractForAccessibility(false)
            setCanModify(false)
            setCanAssembleDocument(false)
            setCanModifyAnnotations(false)
            setCanFillInForm(false)
        }
        val restrictedFile = createEncryptedPdf(
            sourcePdf = plain,
            outFile = tempFolder.newFile("restricted.pdf"),
            openPassword = "",
            ownerPassword = "ownerOnlyPassword!",
            keyLengthBits = 256,
            preferAes = true,
            permissions = perms
        )

        // Opens without password prompt, but detects restrictions & disables Print/Copy/Edit/Annotate
        val inspection = PdfSecurityEngine.inspectPdf(restrictedFile)
        assertTrue(inspection.isEncrypted)
        assertFalse(inspection.requiresOpenPassword)
        assertTrue(inspection.hasRestrictions)
        assertFalse(inspection.canPrint)
        assertFalse(inspection.canCopy)
        assertFalse(inspection.canEdit)
        assertFalse(inspection.canAnnotate)

        // Attempting to remove restrictions with wrong/empty password fails strictly (no bypass)
        val emptyAttempt = PdfSecurityEngine.unlockPdf(
            sourceFile = restrictedFile,
            password = CharArray(0),
            outputFile = tempFolder.newFile("no_bypass_empty.pdf"),
            requireOwnerPermission = true
        )
        assertEquals(PdfUnlockStatus.NOT_OWNER_PASSWORD, emptyAttempt.status)

        val wrongOwnerAttempt = PdfSecurityEngine.unlockPdf(
            sourceFile = restrictedFile,
            password = "guess".toCharArray(),
            outputFile = tempFolder.newFile("no_bypass_wrong.pdf"),
            requireOwnerPermission = true
        )
        assertEquals(PdfUnlockStatus.WRONG_PASSWORD, wrongOwnerAttempt.status)

        // Exact owner password removes restrictions
        val unlockedFile = tempFolder.newFile("unrestricted.pdf")
        val validOwnerAttempt = PdfSecurityEngine.unlockPdf(
            sourceFile = restrictedFile,
            password = "ownerOnlyPassword!".toCharArray(),
            outputFile = unlockedFile,
            requireOwnerPermission = true
        )
        assertEquals(PdfUnlockStatus.SUCCESS, validOwnerAttempt.status)
        assertTrue(validOwnerAttempt.isOwnerUnlocked)
        val after = PdfSecurityEngine.inspectPdf(unlockedFile)
        assertFalse(after.isEncrypted)
        assertTrue(after.canPrint && after.canCopy && after.canEdit && after.canAnnotate)
    }

    @Test
    fun corruptPdf_returnsClearErrorInsteadOfCrashing() {
        val corrupt = tempFolder.newFile("corrupt.pdf").apply {
            writeText("%PDF-1.7\nThis is definitely corrupted bytes $$$")
        }
        val inspect = PdfSecurityEngine.inspectPdf(corrupt)
        assertTrue(inspect.isCorrupt)
        assertFalse(inspect.errorMessage.isNullOrBlank())

        val unlock = PdfSecurityEngine.unlockPdf(
            sourceFile = corrupt,
            password = "test".toCharArray(),
            outputFile = tempFolder.newFile("corrupt_out.pdf")
        )
        assertEquals(PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED, unlock.status)
        assertFalse(unlock.errorMessage.isNullOrBlank())
    }

    @Test
    fun protectPdf_appliesAes256_separateOwnerPermissions_andPasswordStrength() {
        val plain = createRichSamplePdf(tempFolder.newFile("plain_protect.pdf"))
        val protectedFile = tempFolder.newFile("protected_out.pdf")

        assertEquals(0, PdfSecurityEngine.evaluatePasswordStrength(CharArray(0)).score)
        assertEquals(1, PdfSecurityEngine.evaluatePasswordStrength("abc".toCharArray()).score)
        assertTrue(PdfSecurityEngine.evaluatePasswordStrength("P@perly2026#Safe".toCharArray()).score >= 3)

        val openPwd = "OpenUser#123".toCharArray()
        val ownerPwd = "OwnerAdmin#999".toCharArray()
        val pages = PdfSecurityEngine.protectPdf(
            sourceFile = plain,
            outputFile = protectedFile,
            openPassword = openPwd,
            ownerPassword = ownerPwd,
            permissions = PdfPermissionConfig(
                allowPrinting = true,
                allowCopying = false,
                allowEditing = false,
                allowAnnotating = true
            ),
            wipePasswords = true
        )
        assertEquals(2, pages)
        assertArrayEquals(CharArray(openPwd.size) { '\u0000' }, openPwd)
        assertArrayEquals(CharArray(ownerPwd.size) { '\u0000' }, ownerPwd)

        val lockedInspect = PdfSecurityEngine.inspectPdf(protectedFile)
        assertTrue(lockedInspect.isEncrypted)
        assertTrue(lockedInspect.requiresOpenPassword)
        assertEquals(PdfEncryptionCipher.AES_256, lockedInspect.cipher)

        // Inspecting with user open password honors restricted Print/Copy/Edit/Annotate permissions
        val userInspect = PdfSecurityEngine.inspectPdf(protectedFile, "OpenUser#123".toCharArray(), wipePassword = true)
        assertFalse(userInspect.requiresOpenPassword)
        assertTrue(userInspect.hasRestrictions)
        assertTrue(userInspect.canPrint)
        assertFalse(userInspect.canCopy)
        assertFalse(userInspect.canEdit)
        assertTrue(userInspect.canAnnotate)

        // User open password cannot remove owner restrictions when separate owner password exists
        val userUnlockRestricted = PdfSecurityEngine.unlockPdf(
            sourceFile = protectedFile,
            password = "OpenUser#123".toCharArray(),
            outputFile = tempFolder.newFile("user_unlock_attempt.pdf"),
            requireOwnerPermission = true
        )
        assertEquals(PdfUnlockStatus.NOT_OWNER_PASSWORD, userUnlockRestricted.status)

        // Owner password unlocks cleanly
        val ownerUnlock = PdfSecurityEngine.unlockPdf(
            sourceFile = protectedFile,
            password = "OwnerAdmin#999".toCharArray(),
            outputFile = tempFolder.newFile("owner_unlocked.pdf"),
            requireOwnerPermission = true
        )
        assertEquals(PdfUnlockStatus.SUCCESS, ownerUnlock.status)
    }

    @Test
    fun keepBothNaming_migrationPrivacyDefault_recentSerialization_andExternalIntents() {
        assertEquals(
            "report (1).pdf",
            FileNamingEngine.keepBothVariantName("report.pdf", listOf("report.pdf"))
        )
        assertEquals(
            "report (2).pdf",
            FileNamingEngine.keepBothVariantName("report.pdf", listOf("report.pdf", "report (1).pdf"))
        )

        // Settings migration v3 -> v4 preserves user settings and enables hideProtectedPdfsInRecentsAndScreenshots
        val v3Json = """
            {
              "schemaVersion": 3,
              "themeMode": "DARK",
              "autoCheckUpdatesOnLaunch": true
            }
        """.trimIndent()
        val migrated = SettingsMigrationEngine.migrateRawSettings(v3Json)
        assertTrue(migrated.didMigrate)
        assertEquals(SettingsMigrationEngine.CURRENT_SCHEMA_VERSION, migrated.settings.schemaVersion)
        assertTrue(migrated.settings.hideProtectedPdfsInRecentsAndScreenshots)
        assertTrue(migrated.settings.autoCheckUpdatesOnLaunch)

        // RecentFileItem never persists any password field
        val recentJson = Json.encodeToString(
            RecentFileItem(name = "secret.pdf", sizeBytes = 4096L, docType = DocType.PDF, uriString = "content://x/1")
        )
        assertFalse(recentJson.contains("password", ignoreCase = true))

        // External entry points supported for VIEW, EDIT, SEND, SEND_MULTIPLE on content/file URIs
        assertTrue(Intent.ACTION_VIEW in IncomingIntentParser.SUPPORTED_EXTERNAL_ACTIONS)
        assertTrue(Intent.ACTION_EDIT in IncomingIntentParser.SUPPORTED_EXTERNAL_ACTIONS)
        assertTrue(Intent.ACTION_SEND in IncomingIntentParser.SUPPORTED_EXTERNAL_ACTIONS)
        assertTrue(Intent.ACTION_SEND_MULTIPLE in IncomingIntentParser.SUPPORTED_EXTERNAL_ACTIONS)
        assertTrue(IncomingIntentParser.isAllowedScheme("content"))
        assertTrue(IncomingIntentParser.isAllowedScheme("file"))
    }

    @Test
    fun protectAndUnlockEdgeCases_rejectDoubleEncryptSameFileAndPermissiveOwnerBypass() {
        val plain = createRichSamplePdf(tempFolder.newFile("edge_plain.pdf"))

        // 1. Same-file protectPdf and unlockPdf are rejected cleanly
        var sameFileProtectFailed = false
        try {
            PdfSecurityEngine.protectPdf(
                sourceFile = plain,
                outputFile = plain,
                openPassword = "pass".toCharArray()
            )
        } catch (_: IllegalArgumentException) {
            sameFileProtectFailed = true
        }
        assertTrue("Same-file protectPdf must fail", sameFileProtectFailed)

        val sameFileUnlock = PdfSecurityEngine.unlockPdf(
            sourceFile = plain,
            password = "pass".toCharArray(),
            outputFile = plain
        )
        assertEquals(PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED, sameFileUnlock.status)

        // 2. Re-protecting an already-protected PDF throws clear error and removes output
        val locked = tempFolder.newFile("edge_locked.pdf")
        PdfSecurityEngine.protectPdf(
            sourceFile = plain,
            outputFile = locked,
            openPassword = "firstPassword".toCharArray()
        )
        val doubleLockedOut = File(tempFolder.root, "edge_double_locked.pdf")
        var doubleEncryptMsg = ""
        try {
            PdfSecurityEngine.protectPdf(
                sourceFile = locked,
                outputFile = doubleLockedOut,
                openPassword = "secondPassword".toCharArray()
            )
        } catch (e: IllegalStateException) {
            doubleEncryptMsg = e.message.orEmpty()
        }
        assertTrue("Expected clear already-protected error, got: $doubleEncryptMsg", doubleEncryptMsg.contains("already", ignoreCase = true))
        assertFalse("Partial output should be deleted", doubleLockedOut.exists())

        // 3. Owner-only encrypted PDF with all 4 basic flags true still rejects wrong/empty owner password
        val ownerOnlyPermissive = createEncryptedPdf(
            sourcePdf = plain,
            outFile = tempFolder.newFile("edge_owner_permissive.pdf"),
            openPassword = "",
            ownerPassword = "exactOwnerPassword!",
            keyLengthBits = 256,
            preferAes = true,
            permissions = AccessPermission()
        )
        val insp = PdfSecurityEngine.inspectPdf(ownerOnlyPermissive)
        assertTrue(insp.isEncrypted)
        assertFalse(insp.requiresOpenPassword)

        val requireOwner = insp.isEncrypted && !insp.requiresOpenPassword
        assertTrue(requireOwner)

        val emptyTry = PdfSecurityEngine.unlockPdf(
            sourceFile = ownerOnlyPermissive,
            password = CharArray(0),
            outputFile = tempFolder.newFile("edge_out_empty.pdf"),
            requireOwnerPermission = requireOwner
        )
        assertEquals(PdfUnlockStatus.NOT_OWNER_PASSWORD, emptyTry.status)

        val validTry = PdfSecurityEngine.unlockPdf(
            sourceFile = ownerOnlyPermissive,
            password = "exactOwnerPassword!".toCharArray(),
            outputFile = tempFolder.newFile("edge_out_ok.pdf"),
            requireOwnerPermission = requireOwner
        )
        assertEquals(PdfUnlockStatus.SUCCESS, validTry.status)
    }

    @Test
    fun passwordCodec_normalizationByteLimits_andNoTruncation() {
        // JCE provider check must pass on JVM/Android
        assertEquals(null, com.example.service.PasswordCodec.checkCryptoProviderAvailability())

        // NFC normalization: decomposed "e\u0301" matches composed "é"
        val decomposed = "Pae\u0301ss#2026"
        val composed = "Pa\u00e9ss#2026"
        assertEquals(
            com.example.service.PasswordCodec.normalize(composed),
            com.example.service.PasswordCodec.normalize(decomposed)
        )

        // Never trim; only warn on leading/trailing space
        assertTrue(com.example.service.PasswordCodec.hasLeadingOrTrailingSpace(" secret"))
        assertTrue(com.example.service.PasswordCodec.hasLeadingOrTrailingSpace("secret "))
        assertFalse(com.example.service.PasswordCodec.hasLeadingOrTrailingSpace("my secret pass"))

        // Validation rules: min 4 (warn < 8), max 127 UTF-8 bytes
        val shortTooSmall = com.example.service.PasswordCodec.validateForProtect("ab1")
        assertTrue(shortTooSmall is com.example.service.PasswordCodec.ValidationResult.Invalid)

        val shortAllowed = com.example.service.PasswordCodec.validateForProtect("aB1!")
        assertTrue(shortAllowed is com.example.service.PasswordCodec.ValidationResult.Valid)
        assertTrue((shortAllowed as com.example.service.PasswordCodec.ValidationResult.Valid).shortLengthWarning)

        val exact127 = "a".repeat(127)
        val valid127 = com.example.service.PasswordCodec.validateForProtect(exact127)
        assertTrue(valid127 is com.example.service.PasswordCodec.ValidationResult.Valid)
        assertEquals(127, (valid127 as com.example.service.PasswordCodec.ValidationResult.Valid).encoded.byteLength)

        val over128 = "a".repeat(128)
        val invalid128 = com.example.service.PasswordCodec.validateForProtect(over128)
        assertTrue(invalid128 is com.example.service.PasswordCodec.ValidationResult.Invalid)
        assertEquals(
            "Password too long, maximum 127 bytes",
            (invalid128 as com.example.service.PasswordCodec.ValidationResult.Invalid).message
        )

        // ProtectFormSnapshot atomic confirm check
        val mismatchSnap = com.example.viewmodel.ProtectFormSnapshot(
            openField = androidx.compose.ui.text.input.TextFieldValue("1234@Qwertyu"),
            confirmOpenField = androidx.compose.ui.text.input.TextFieldValue("1234@Qwert")
        )
        assertTrue(mismatchSnap.openMismatch)
        assertFalse(mismatchSnap.canSubmit)

        val matchSnap = com.example.viewmodel.ProtectFormSnapshot(
            openField = androidx.compose.ui.text.input.TextFieldValue("1234@Qwertyu"),
            confirmOpenField = androidx.compose.ui.text.input.TextFieldValue("1234@Qwertyu")
        )
        assertFalse(matchSnap.openMismatch)
        assertTrue(matchSnap.canSubmit)

        val emptyConfirmSnap = com.example.viewmodel.ProtectFormSnapshot(
            openField = androidx.compose.ui.text.input.TextFieldValue("1234@Qwertyu"),
            confirmOpenField = androidx.compose.ui.text.input.TextFieldValue("")
        )
        assertFalse(emptyConfirmSnap.openMismatch)
        assertFalse(emptyConfirmSnap.canSubmit)

        // Short valid password (4 chars) warns but still enables submit
        val short4Snap = com.example.viewmodel.ProtectFormSnapshot(
            openField = androidx.compose.ui.text.input.TextFieldValue("aB1!"),
            confirmOpenField = androidx.compose.ui.text.input.TextFieldValue("aB1!")
        )
        assertTrue(short4Snap.canSubmit)
    }

    @Test
    fun protectAndUnlock_fullLengthUnicodeKannadaEmoji_noTruncation_andRandomOwnerPassword() {
        val plain = createRichSamplePdf(tempFolder.newFile("plain_full.pdf"))

        val passwords = listOf(
            "8char" to "1234@Qwe",
            "12char" to "1234@Qwertyu",
            "20char_spaces" to " My Pass Word 2026! ",
            "accented" to "P\u00e4ssw\u00f6rd#2026",
            "kannada" to "\u0c95\u0ca8\u0ccd\u0ca8\u0ca1@123",
            "emoji" to "Lock\uD83D\uDD10Key\u27052026",
            "64char" to "A1b2C3d4".repeat(8),
            "127byte" to "Z".repeat(127)
        )

        for ((label, pwd) in passwords) {
            val enc = tempFolder.newFile("enc_$label.pdf")
            val dec = tempFolder.newFile("dec_$label.pdf")
            val pages = PdfSecurityEngine.protectPdf(
                sourceFile = plain,
                outputFile = enc,
                openPassword = pwd.toCharArray(),
                ownerPassword = null, // must generate random 36-char owner password, NOT reuse open password
                permissions = PdfPermissionConfig(
                    allowPrinting = true,
                    allowCopying = false,
                    allowEditing = false,
                    allowAnnotating = true
                ),
                wipePasswords = true
            )
            assertEquals("Page count mismatch for $label", 2, pages)

            // Random owner password must NOT equal the open password
            val ownerCheck = PdfSecurityEngine.unlockPdf(
                sourceFile = enc,
                password = pwd.toCharArray(),
                outputFile = tempFolder.newFile("owner_check_$label.pdf"),
                requireOwnerPermission = true,
                wipePassword = true
            )
            assertEquals("Open password must not act as owner password for $label", PdfUnlockStatus.NOT_OWNER_PASSWORD, ownerCheck.status)

            // 8-char prefix must NOT unlock passwords longer than 8 chars (proves no truncation)
            if (pwd.length > 8) {
                val prefixRes = PdfSecurityEngine.unlockPdf(
                    sourceFile = enc,
                    password = pwd.substring(0, 8).toCharArray(),
                    outputFile = tempFolder.newFile("prefix_$label.pdf"),
                    requireOwnerPermission = false,
                    wipePassword = true
                )
                assertEquals("8-char prefix must fail for $label", PdfUnlockStatus.WRONG_PASSWORD, prefixRes.status)
            }

            // Full exact password unlocks cleanly and preserves metadata & page count
            val unlockRes = PdfSecurityEngine.unlockPdf(
                sourceFile = enc,
                password = pwd.toCharArray(),
                outputFile = dec,
                requireOwnerPermission = false,
                wipePassword = true
            )
            assertEquals("Unlock failed for $label: ${unlockRes.errorMessage}", PdfUnlockStatus.SUCCESS, unlockRes.status)
            assertEquals(2, unlockRes.pageCount)
            assertFalse(PdfSecurityEngine.inspectPdf(dec).isEncrypted)
        }

        // 128-byte password is rejected explicitly before encrypting
        val out128 = File(tempFolder.root, "enc_128_reject.pdf")
        var msg128 = ""
        try {
            PdfSecurityEngine.protectPdf(
                sourceFile = plain,
                outputFile = out128,
                openPassword = "X".repeat(128).toCharArray(),
                wipePasswords = true
            )
        } catch (e: IllegalArgumentException) {
            msg128 = e.message.orEmpty()
        }
        assertEquals("Password too long, maximum 127 bytes", msg128)
        assertFalse(out128.exists())
    }

    @Test
    fun protectSelfTest_passesAllCases() {
        val report = PdfSecurityEngine.runProtectSelfTest(tempFolder.newFolder("selftest_root"))
        assertEquals("Provider error: ${report.providerError}", null, report.providerError)
        assertTrue(
            "Self-test failures: ${report.cases.filterNot { it.passed }}",
            report.allPassed
        )
        assertEquals(9, report.totalCount)
    }
}

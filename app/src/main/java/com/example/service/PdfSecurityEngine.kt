package com.example.service

import android.util.Log
import com.example.BuildConfig
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.NoSuchAlgorithmException
import java.security.ProviderException
import javax.crypto.NoSuchPaddingException

enum class PdfEncryptionCipher(val displayLabel: String) {
    NONE("None"),
    RC4_40("RC4-40"),
    RC4_128("RC4-128"),
    AES_128("AES-128"),
    AES_256("AES-256"),
    UNKNOWN_ENCRYPTED("Encrypted")
}

data class PdfPermissionConfig(
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = true,
    val allowEditing: Boolean = true,
    val allowAnnotating: Boolean = true
)

data class PdfSecurityInspection(
    val isEncrypted: Boolean = false,
    val cipher: PdfEncryptionCipher = PdfEncryptionCipher.NONE,
    val requiresOpenPassword: Boolean = false,
    val hasRestrictions: Boolean = false,
    val isOwnerUnlocked: Boolean = true,
    val canPrint: Boolean = true,
    val canCopy: Boolean = true,
    val canEdit: Boolean = true,
    val canAnnotate: Boolean = true,
    val isCorrupt: Boolean = false,
    val isUnsupportedEncryption: Boolean = false,
    val errorMessage: String? = null
) {
    val encryptedSummaryLabel: String
        get() = when {
            isUnsupportedEncryption -> "Yes (Unsupported)"
            !isEncrypted -> "No"
            cipher == PdfEncryptionCipher.NONE || cipher == PdfEncryptionCipher.UNKNOWN_ENCRYPTED -> "Yes"
            else -> "Yes (${cipher.displayLabel})"
        }
}

enum class PdfUnlockStatus {
    SUCCESS,
    WRONG_PASSWORD,
    NOT_OWNER_PASSWORD,
    CORRUPT_OR_UNSUPPORTED
}

data class PdfUnlockResult(
    val status: PdfUnlockStatus,
    val outputFile: File? = null,
    val pageCount: Int = 0,
    val cipher: PdfEncryptionCipher = PdfEncryptionCipher.NONE,
    val isOwnerUnlocked: Boolean = false,
    val errorMessage: String? = null
)

data class PasswordStrengthEvaluation(
    val score: Int, // 0..4
    val label: String,
    val hint: String
)

data class ProtectSelfTestCaseResult(
    val label: String,
    val charLength: Int,
    val byteLength: Int,
    val passed: Boolean,
    val detail: String
)

data class ProtectSelfTestReport(
    val allPassed: Boolean,
    val cases: List<ProtectSelfTestCaseResult>,
    val providerError: String? = null
) {
    val passedCount: Int get() = cases.count { it.passed }
    val totalCount: Int get() = cases.size
}

class PdfProtectionVerificationException(
    message: String = "Could not protect this file",
    cause: Throwable? = null
) : IllegalStateException(message, cause)

/**
 * Pure-JVM / PDFBox-Android PDF security engine.
 * Supports inspecting, unlocking (RC4-40/128, AES-128, AES-256 R5/R6), and AES-256 (R6) protecting PDFs.
 *
 * Security & privacy invariants:
 * - Uses shared [PasswordCodec] everywhere (NFC normalization, never trims/lowercases/truncates).
 * - Accepts CharArray credentials, keeps password buffers alive through save AND verification,
 *   and wipes sensitive buffers in finally blocks AFTER verification completes.
 * - Debug-only diagnostics log only operation, revision, key length, char/byte lengths, and outcome.
 *   Never logs passwords or any part of them.
 * - Never performs password guessing, dictionary attacks, or owner-password bypasses.
 */
object PdfSecurityEngine {

    private const val LOG_TAG = "DakhalePdfSecurity"
    private const val MAX_TRAILER_SCAN_BYTES = 160 * 1024

    fun wipeChars(chars: CharArray?) {
        PasswordCodec.wipeChars(chars)
    }

    fun evaluatePasswordStrength(chars: CharArray): PasswordStrengthEvaluation {
        if (chars.isEmpty()) {
            return PasswordStrengthEvaluation(0, "Enter password", "Use at least 8 characters with letters and numbers")
        }
        var hasLower = false
        var hasUpper = false
        var hasDigit = false
        var hasSymbol = false
        for (c in chars) {
            when {
                c.isLowerCase() -> hasLower = true
                c.isUpperCase() -> hasUpper = true
                c.isDigit() -> hasDigit = true
                else -> hasSymbol = true
            }
        }
        val variety = listOf(hasLower, hasUpper, hasDigit, hasSymbol).count { it }
        val len = chars.size
        val score = when {
            len < 6 -> 1
            len < 8 -> if (variety >= 2) 2 else 1
            len < 12 -> if (variety >= 3) 3 else 2
            else -> if (variety >= 3) 4 else 3
        }
        return when (score) {
            1 -> PasswordStrengthEvaluation(1, "Weak", "Use 8+ characters for stronger protection")
            2 -> PasswordStrengthEvaluation(2, "Fair", "Add uppercase letters, numbers, or symbols")
            3 -> PasswordStrengthEvaluation(3, "Good", "Strong enough for everyday documents")
            else -> PasswordStrengthEvaluation(4, "Strong", "High-entropy password")
        }
    }

    fun inspectPdf(
        file: File,
        password: CharArray? = null,
        wipePassword: Boolean = false
    ): PdfSecurityInspection {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            if (wipePassword) wipeChars(password)
            return PdfSecurityInspection(
                isCorrupt = true,
                errorMessage = "The file is damaged"
            )
        }
        val inferredCipher = inferCipherFromRawPdf(file)
        val candidates = if (password != null) {
            PasswordCodec.buildOpenCandidates(password, inferredCipher)
        } else {
            listOf("" to "none")
        }
        val charLen = password?.size ?: 0
        val byteLen = if (password != null) PasswordCodec.utf8ByteLength(String(password)) else 0

        return try {
            var lastInvalid: Throwable? = null
            for ((candidatePwd, encodingLabel) in candidates) {
                try {
                    val doc = loadDocumentWithMemoryFallback(
                        file = file,
                        password = if (password == null) null else candidatePwd
                    )
                    doc.use { pd ->
                        val isEncrypted = pd.isEncrypted
                        val cipher = if (isEncrypted) detectCipher(pd) else PdfEncryptionCipher.NONE
                        val rev = if (isEncrypted) pd.encryption?.revision ?: 0 else 0
                        val keyBits = if (isEncrypted) pd.encryption?.length ?: 0 else 0
                        val ap = pd.currentAccessPermission
                        val canPrint = !isEncrypted || (ap?.canPrint() ?: true)
                        val canCopy = !isEncrypted || (ap?.canExtractContent() ?: true)
                        val canEdit = !isEncrypted || ((ap?.canModify() ?: true) && (ap?.canAssembleDocument() ?: true))
                        val canAnnotate = !isEncrypted || (ap?.canModifyAnnotations() ?: true)
                        val ownerUnlocked = !isEncrypted || (ap?.isOwnerPermission ?: false)
                        val restricted = isEncrypted && !ownerUnlocked && (!canPrint || !canCopy || !canEdit || !canAnnotate)

                        safeDebugLog(
                            operation = "inspect($encodingLabel)",
                            revision = rev,
                            keyLengthBits = keyBits,
                            charLength = charLen,
                            byteLength = byteLen,
                            outcome = "ok encrypted=$isEncrypted cipher=${cipher.displayLabel}"
                        )

                        return PdfSecurityInspection(
                            isEncrypted = isEncrypted,
                            cipher = cipher,
                            requiresOpenPassword = false,
                            hasRestrictions = restricted,
                            isOwnerUnlocked = ownerUnlocked,
                            canPrint = canPrint,
                            canCopy = canCopy,
                            canEdit = canEdit,
                            canAnnotate = canAnnotate,
                            isCorrupt = false,
                            isUnsupportedEncryption = false
                        )
                    }
                } catch (e: InvalidPasswordException) {
                    lastInvalid = e
                } catch (t: Throwable) {
                    if (isPasswordRequiredError(t)) {
                        lastInvalid = t
                    } else {
                        throw t
                    }
                }
            }

            if (lastInvalid != null) {
                safeDebugLog(
                    operation = "inspect",
                    revision = -1,
                    keyLengthBits = -1,
                    charLength = charLen,
                    byteLength = byteLen,
                    outcome = "password_required cipher=${inferredCipher.displayLabel}"
                )
                return PdfSecurityInspection(
                    isEncrypted = true,
                    cipher = inferredCipher,
                    requiresOpenPassword = true,
                    hasRestrictions = true,
                    isOwnerUnlocked = false,
                    canPrint = false,
                    canCopy = false,
                    canEdit = false,
                    canAnnotate = false
                )
            }

            PdfSecurityInspection(isCorrupt = true, errorMessage = "The file is damaged")
        } catch (t: Throwable) {
            val mapped = classifyFailure(t)
            val unsupported = mapped.isUnsupported
            safeDebugLog(
                operation = "inspect",
                revision = -1,
                keyLengthBits = -1,
                charLength = charLen,
                byteLength = byteLen,
                outcome = "error reason=${mapped.outcomeTag}"
            )
            PdfSecurityInspection(
                isEncrypted = unsupported || inferredCipher != PdfEncryptionCipher.NONE,
                cipher = if (unsupported) PdfEncryptionCipher.UNKNOWN_ENCRYPTED else inferredCipher,
                requiresOpenPassword = false,
                isOwnerUnlocked = false,
                isCorrupt = !unsupported,
                isUnsupportedEncryption = unsupported,
                errorMessage = mapped.userMessage
            )
        } finally {
            if (wipePassword) wipeChars(password)
        }
    }

    /**
     * Removes PDF encryption ONLY when the caller supplies the valid password matching user/owner rules.
     * Supports AES-256 (R5/R6), AES-128, and RC4-40/128, retrying alternate encodings for legacy PDFs.
     * Verifies after saving that the output opens with no password and that page count and metadata match.
     */
    fun unlockPdf(
        sourceFile: File,
        password: CharArray,
        outputFile: File,
        requireOwnerPermission: Boolean = false,
        wipePassword: Boolean = true
    ): PdfUnlockResult {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            if (wipePassword) wipeChars(password)
            return PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = "The file is damaged"
            )
        }
        val sameFile = runCatching { sourceFile.canonicalFile == outputFile.canonicalFile }.getOrDefault(false)
        if (sameFile) {
            if (wipePassword) wipeChars(password)
            return PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = "Output file must be different from the source PDF."
            )
        }

        val inferredCipher = inferCipherFromRawPdf(sourceFile)
        val candidates = PasswordCodec.buildOpenCandidates(password, inferredCipher)
        val charLen = password.size
        val byteLen = if (password.isNotEmpty()) PasswordCodec.utf8ByteLength(String(password)) else 0

        return try {
            var lastWrongPassword: Throwable? = null
            for ((candidatePwd, encodingLabel) in candidates) {
                try {
                    loadDocumentWithMemoryFallback(sourceFile, candidatePwd).use { doc ->
                        val cipher = if (doc.isEncrypted) detectCipher(doc) else PdfEncryptionCipher.NONE
                        val rev = if (doc.isEncrypted) doc.encryption?.revision ?: 0 else 0
                        val keyBits = if (doc.isEncrypted) doc.encryption?.length ?: 0 else 0
                        val ap = doc.currentAccessPermission
                        val isOwner = !doc.isEncrypted || (ap?.isOwnerPermission ?: false)

                        if (requireOwnerPermission && (password.isEmpty() || !isOwner)) {
                            runCatching { outputFile.delete() }
                            safeDebugLog(
                                operation = "unlock($encodingLabel)",
                                revision = rev,
                                keyLengthBits = keyBits,
                                charLength = charLen,
                                byteLength = byteLen,
                                outcome = "not_owner_password"
                            )
                            return PdfUnlockResult(
                                status = PdfUnlockStatus.NOT_OWNER_PASSWORD,
                                cipher = cipher,
                                isOwnerUnlocked = false,
                                errorMessage = "Enter the permissions (owner) password to remove restrictions."
                            )
                        }

                        val origPageCount = doc.numberOfPages
                        val origInfo = doc.documentInformation
                        val origTitle = origInfo?.title
                        val origAuthor = origInfo?.author
                        val origSubject = origInfo?.subject
                        val origCreator = origInfo?.creator

                        // Preserve structure (pages, outline/bookmarks, AcroForm, annotations, documentInformation)
                        doc.isAllSecurityToBeRemoved = true
                        outputFile.parentFile?.mkdirs()
                        doc.save(outputFile)

                        if (!outputFile.exists() || outputFile.length() <= 0L) {
                            runCatching { outputFile.delete() }
                            return PdfUnlockResult(
                                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                                errorMessage = "Could not write the unlocked PDF file."
                            )
                        }

                        // Verify unlocked copy opens with NO password and matches page count & metadata
                        verifyUnlockedOutput(
                            outputFile = outputFile,
                            expectedPages = origPageCount,
                            expectedTitle = origTitle,
                            expectedAuthor = origAuthor,
                            expectedSubject = origSubject,
                            expectedCreator = origCreator
                        )

                        safeDebugLog(
                            operation = "unlock($encodingLabel)",
                            revision = rev,
                            keyLengthBits = keyBits,
                            charLength = charLen,
                            byteLength = byteLen,
                            outcome = "ok pages=$origPageCount verified=true"
                        )

                        return PdfUnlockResult(
                            status = PdfUnlockStatus.SUCCESS,
                            outputFile = outputFile,
                            pageCount = origPageCount,
                            cipher = cipher,
                            isOwnerUnlocked = isOwner
                        )
                    }
                } catch (e: InvalidPasswordException) {
                    lastWrongPassword = e
                } catch (t: Throwable) {
                    if (isPasswordRequiredError(t)) {
                        lastWrongPassword = t
                    } else {
                        throw t
                    }
                }
            }

            runCatching { outputFile.delete() }
            if (lastWrongPassword != null) {
                safeDebugLog(
                    operation = "unlock",
                    revision = -1,
                    keyLengthBits = -1,
                    charLength = charLen,
                    byteLength = byteLen,
                    outcome = "wrong_password cipher=${inferredCipher.displayLabel}"
                )
                return PdfUnlockResult(
                    status = PdfUnlockStatus.WRONG_PASSWORD,
                    errorMessage = "Incorrect password"
                )
            }
            PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = "The file is damaged"
            )
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            val mapped = classifyFailure(t)
            safeDebugLog(
                operation = "unlock",
                revision = -1,
                keyLengthBits = -1,
                charLength = charLen,
                byteLength = byteLen,
                outcome = "error reason=${mapped.outcomeTag}"
            )
            PdfUnlockResult(
                status = PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED,
                errorMessage = mapped.userMessage
            )
        } finally {
            if (wipePassword) wipeChars(password)
        }
    }

    /**
     * Protects a PDF with AES-256 (R6) encryption, NFC+UTF-8 password encoding (1..127 bytes),
     * optional separate owner password (or a random 36-char owner password generated per file),
     * and granular permissions.
     *
     * Verifies the saved file before returning (re-opens with the open password, confirms wrong
     * password and empty password fail). Password buffers remain alive until verification finishes
     * and are wiped in the finally block.
     */
    fun protectPdf(
        sourceFile: File,
        outputFile: File,
        openPassword: CharArray,
        ownerPassword: CharArray? = null,
        permissions: PdfPermissionConfig = PdfPermissionConfig(),
        wipePasswords: Boolean = true
    ): Int {
        if (!sourceFile.exists() || !sourceFile.isFile || sourceFile.length() <= 0L) {
            if (wipePasswords) {
                wipeChars(openPassword)
                wipeChars(ownerPassword)
            }
            throw IllegalArgumentException("The file is damaged")
        }
        val sameFile = runCatching { sourceFile.canonicalFile == outputFile.canonicalFile }.getOrDefault(false)
        if (sameFile) {
            if (wipePasswords) {
                wipeChars(openPassword)
                wipeChars(ownerPassword)
            }
            throw IllegalArgumentException("Output file must be different from the source PDF.")
        }

        val providerIssue = PasswordCodec.checkCryptoProviderAvailability()
        if (providerIssue != null) {
            if (wipePasswords) {
                wipeChars(openPassword)
                wipeChars(ownerPassword)
            }
            safeDebugLog("protect", 6, 256, openPassword.size, -1, "security_provider_unavailable")
            throw IllegalStateException("Security provider not available")
        }

        var openEncoded: PasswordCodec.EncodedPasswordResult? = null
        var ownerEncoded: PasswordCodec.EncodedPasswordResult? = null
        var generatedOwnerChars: CharArray? = null

        return try {
            val openValidation = PasswordCodec.validateForProtect(openPassword, requireNonEmpty = true)
            if (openValidation is PasswordCodec.ValidationResult.Invalid) {
                throw IllegalArgumentException(openValidation.message)
            }
            openEncoded = (openValidation as PasswordCodec.ValidationResult.Valid).encoded

            val hasCustomOwner = ownerPassword != null && ownerPassword.isNotEmpty()
            ownerEncoded = if (hasCustomOwner) {
                val ownerValidation = PasswordCodec.validateForProtect(ownerPassword!!, requireNonEmpty = true)
                if (ownerValidation is PasswordCodec.ValidationResult.Invalid) {
                    throw IllegalArgumentException(ownerValidation.message)
                }
                (ownerValidation as PasswordCodec.ValidationResult.Valid).encoded
            } else {
                // Generate a distinct random 36-char owner password per file (never empty, never reuse open password)
                val randomOwner = PasswordCodec.generateRandomOwnerPassword()
                generatedOwnerChars = randomOwner
                PasswordCodec.encodeForAes256(randomOwner)
            }

            val openStr = openEncoded.normalizedString
            val ownerStr = ownerEncoded.normalizedString

            val doc = try {
                loadDocumentWithMemoryFallback(sourceFile, null)
            } catch (_: InvalidPasswordException) {
                throw IllegalStateException("This PDF is already password-protected. Unlock it first before setting a new password.")
            }

            val savedPageCount = doc.use { pd ->
                if (pd.isEncrypted) {
                    throw IllegalStateException("This PDF is already encrypted or restricted. Remove its protection first before setting a new password.")
                }
                val ap = AccessPermission().apply {
                    setCanPrint(permissions.allowPrinting)
                    setCanPrintDegraded(permissions.allowPrinting)
                    setCanExtractContent(permissions.allowCopying)
                    setCanExtractForAccessibility(permissions.allowCopying)
                    setCanModify(permissions.allowEditing)
                    setCanAssembleDocument(permissions.allowEditing)
                    setCanFillInForm(permissions.allowEditing || permissions.allowAnnotating)
                    setCanModifyAnnotations(permissions.allowAnnotating)
                }
                val policy = StandardProtectionPolicy(ownerStr, openStr, ap).apply {
                    encryptionKeyLength = 256
                    isPreferAES = true
                    this.permissions = ap
                }
                pd.protect(policy)
                outputFile.parentFile?.mkdirs()
                pd.save(outputFile)
                if (!outputFile.exists() || outputFile.length() <= 0L) {
                    throw PdfProtectionVerificationException("Could not protect this file")
                }
                pd.numberOfPages
            }

            // Verify BEFORE reporting success while password buffers are still alive
            verifyProtectedOutput(
                outputFile = outputFile,
                openPasswordNormalized = openStr,
                expectedPages = savedPageCount
            )

            safeDebugLog(
                operation = "protect",
                revision = 6,
                keyLengthBits = 256,
                charLength = openEncoded.charLength,
                byteLength = openEncoded.byteLength,
                outcome = "ok pages=$savedPageCount customOwner=$hasCustomOwner verified=true"
            )

            savedPageCount
        } catch (t: Throwable) {
            runCatching { outputFile.delete() }
            safeDebugLog(
                operation = "protect",
                revision = 6,
                keyLengthBits = 256,
                charLength = openEncoded?.charLength ?: openPassword.size,
                byteLength = openEncoded?.byteLength ?: -1,
                outcome = "error reason=${classifyFailure(t).outcomeTag}"
            )
            when {
                t is PdfProtectionVerificationException -> throw t
                t is IllegalArgumentException -> throw t
                t is IllegalStateException && t.message?.contains("already", ignoreCase = true) == true -> throw t
                t is InvalidPasswordException || isPasswordRequiredError(t) ->
                    throw IllegalStateException("This PDF is already password-protected. Unlock it first before setting a new password.")
                isSecurityProviderError(t) ->
                    throw IllegalStateException("Security provider not available", t)
                t is OutOfMemoryError ->
                    throw IllegalStateException("Not enough memory", t)
                else ->
                    throw PdfProtectionVerificationException("Could not protect this file", t)
            }
        } finally {
            openEncoded?.let { PasswordCodec.wipeBytes(it.utf8Bytes) }
            ownerEncoded?.let { PasswordCodec.wipeBytes(it.utf8Bytes) }
            wipeChars(generatedOwnerChars)
            if (wipePasswords) {
                wipeChars(openPassword)
                wipeChars(ownerPassword)
            }
        }
    }

    /**
     * In-app developer self-test: creates a sample PDF and round-trips AES-256 protect + unlock
     * across lengths 4, 8, 12, 32, 64, symbols, accented letters, Kannada, and emoji.
     * Never logs passwords.
     */
    fun runProtectSelfTest(tempDir: File): ProtectSelfTestReport {
        val providerIssue = PasswordCodec.checkCryptoProviderAvailability()
        if (providerIssue != null) {
            return ProtectSelfTestReport(
                allPassed = false,
                cases = emptyList(),
                providerError = "Security provider not available ($providerIssue)"
            )
        }
        tempDir.mkdirs()
        val testRoot = File(tempDir, "protect_selftest_${System.currentTimeMillis()}").apply { mkdirs() }
        val samplePdf = File(testRoot, "sample.pdf")
        return try {
            PDDocument().use { doc ->
                doc.documentInformation.title = "Self-Test PDF"
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.addRect(72f, 700f, 120f, 30f)
                    cs.fill()
                }
                doc.save(samplePdf)
            }

            val testCases = listOf(
                "Length 4" to "aB1!",
                "Length 8" to "1234@Qwe",
                "Length 12" to "1234@Qwertyu",
                "Length 32" to "A1b2C3d4E5f6G7h8I9j0!@#\$%^&*()-_",
                "Length 64" to "P@ss2026_".repeat(7) + "1",
                "Symbols" to "!@#\$%^&*()-_=+[]{}|;:',.<>?/~`",
                "Accented" to "Pässwörd#2026",
                "Kannada" to "ಕನ್ನಡ@123",
                "Emoji" to "Lock🔐Key✅2026"
            )

            val results = testCases.map { (label, pwd) ->
                val charLen = pwd.length
                val byteLen = PasswordCodec.utf8ByteLength(pwd)
                val encFile = File(testRoot, "enc_${label.replace(' ', '_')}.pdf")
                val decFile = File(testRoot, "dec_${label.replace(' ', '_')}.pdf")
                runCatching {
                    protectPdf(
                        sourceFile = samplePdf,
                        outputFile = encFile,
                        openPassword = pwd.toCharArray(),
                        ownerPassword = null,
                        permissions = PdfPermissionConfig(),
                        wipePasswords = true
                    )
                    // Confirm 8-char prefix does NOT unlock passwords longer than 8 chars
                    if (charLen > 8) {
                        val prefixAttempt = unlockPdf(
                            sourceFile = encFile,
                            password = pwd.substring(0, 8).toCharArray(),
                            outputFile = File(testRoot, "prefix_${label.replace(' ', '_')}.pdf"),
                            wipePassword = true
                        )
                        if (prefixAttempt.status == PdfUnlockStatus.SUCCESS) {
                            return@runCatching ProtectSelfTestCaseResult(label, charLen, byteLen, false, "8-char prefix unlocked file")
                        }
                    }
                    val unlockRes = unlockPdf(
                        sourceFile = encFile,
                        password = pwd.toCharArray(),
                        outputFile = decFile,
                        wipePassword = true
                    )
                    if (unlockRes.status != PdfUnlockStatus.SUCCESS) {
                        ProtectSelfTestCaseResult(label, charLen, byteLen, false, unlockRes.errorMessage ?: "Unlock failed")
                    } else {
                        ProtectSelfTestCaseResult(label, charLen, byteLen, true, "AES-256 round-trip OK")
                    }
                }.getOrElse { err ->
                    ProtectSelfTestCaseResult(label, charLen, byteLen, false, err.message ?: "Failed")
                }
            }

            ProtectSelfTestReport(
                allPassed = results.all { it.passed },
                cases = results
            )
        } finally {
            runCatching { testRoot.deleteRecursively() }
        }
    }

    private fun verifyProtectedOutput(
        outputFile: File,
        openPasswordNormalized: String,
        expectedPages: Int
    ) {
        // 1. Re-open with the exact password — must succeed and be encrypted
        try {
            loadDocumentWithMemoryFallback(outputFile, openPasswordNormalized).use { verified ->
                if (!verified.isEncrypted) {
                    throw PdfProtectionVerificationException("Could not protect this file")
                }
                if (verified.numberOfPages != expectedPages) {
                    throw PdfProtectionVerificationException("Could not protect this file")
                }
            }
        } catch (e: PdfProtectionVerificationException) {
            throw e
        } catch (t: Throwable) {
            throw PdfProtectionVerificationException("Could not protect this file", t)
        }

        // 2. Confirm opening with NO password fails
        if (openPasswordNormalized.isNotEmpty()) {
            val noPwdOpened = try {
                loadDocumentWithMemoryFallback(outputFile, "").use { true }
            } catch (_: InvalidPasswordException) {
                false
            } catch (t: Throwable) {
                if (isPasswordRequiredError(t)) false else throw PdfProtectionVerificationException("Could not protect this file", t)
            }
            if (noPwdOpened) {
                throw PdfProtectionVerificationException("Could not protect this file")
            }
        }

        // 3. Confirm opening with a wrong password fails
        val wrongProbe = "WrongProbe!${System.nanoTime()}_${openPasswordNormalized.length}"
        val wrongOpened = try {
            loadDocumentWithMemoryFallback(outputFile, wrongProbe).use { true }
        } catch (_: InvalidPasswordException) {
            false
        } catch (t: Throwable) {
            if (isPasswordRequiredError(t)) false else throw PdfProtectionVerificationException("Could not protect this file", t)
        }
        if (wrongOpened) {
            throw PdfProtectionVerificationException("Could not protect this file")
        }
    }

    private fun verifyUnlockedOutput(
        outputFile: File,
        expectedPages: Int,
        expectedTitle: String?,
        expectedAuthor: String?,
        expectedSubject: String?,
        expectedCreator: String?
    ) {
        loadDocumentWithMemoryFallback(outputFile, null).use { verified ->
            if (verified.isEncrypted) {
                throw IOException("Unlocked output is still encrypted.")
            }
            if (verified.numberOfPages != expectedPages) {
                throw IOException("Unlocked output page count mismatch.")
            }
            val info = verified.documentInformation
            if (info?.title != expectedTitle ||
                info?.author != expectedAuthor ||
                info?.subject != expectedSubject ||
                info?.creator != expectedCreator
            ) {
                throw IOException("Unlocked output metadata mismatch.")
            }
        }
    }

    private fun loadDocumentWithMemoryFallback(file: File, password: String?): PDDocument {
        return try {
            if (password != null) {
                PDDocument.load(file, password, MemoryUsageSetting.setupMixed(8L * 1024L * 1024L))
            } else {
                PDDocument.load(file, MemoryUsageSetting.setupMixed(8L * 1024L * 1024L))
            }
        } catch (_: OutOfMemoryError) {
            if (password != null) {
                PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
            }
        }
    }

    private data class MappedFailure(
        val userMessage: String,
        val isUnsupported: Boolean,
        val outcomeTag: String
    )

    private fun classifyFailure(t: Throwable): MappedFailure {
        return when {
            t is OutOfMemoryError -> MappedFailure(
                userMessage = "Not enough memory",
                isUnsupported = false,
                outcomeTag = "oom"
            )
            isSecurityProviderError(t) -> MappedFailure(
                userMessage = "Security provider not available",
                isUnsupported = true,
                outcomeTag = "security_provider_unavailable"
            )
            isUnsupportedCryptoError(t) -> MappedFailure(
                userMessage = "This PDF uses an unsupported encryption",
                isUnsupported = true,
                outcomeTag = "unsupported_encryption"
            )
            t is PdfProtectionVerificationException -> MappedFailure(
                userMessage = "Could not protect this file",
                isUnsupported = false,
                outcomeTag = "verification_failed"
            )
            else -> MappedFailure(
                userMessage = "The file is damaged",
                isUnsupported = false,
                outcomeTag = "damaged_or_io"
            )
        }
    }

    private fun detectCipher(doc: PDDocument): PdfEncryptionCipher {
        val enc = doc.encryption ?: return PdfEncryptionCipher.NONE
        val cos = enc.cosObject
        val filterName = cos.getNameAsString(COSName.FILTER)
        if (!filterName.isNullOrBlank() && filterName != "Standard") {
            return PdfEncryptionCipher.UNKNOWN_ENCRYPTED
        }
        val version = enc.version
        val keyBits = enc.length
        val cfm = extractCryptFilterMethod(cos)

        return when {
            version >= 5 || cfm == "AESV3" || keyBits >= 256 -> PdfEncryptionCipher.AES_256
            cfm == "AESV2" || (version == 4 && enc.isPreferAES()) -> PdfEncryptionCipher.AES_128
            keyBits >= 128 || version >= 2 -> PdfEncryptionCipher.RC4_128
            keyBits > 0 -> PdfEncryptionCipher.RC4_40
            else -> PdfEncryptionCipher.UNKNOWN_ENCRYPTED
        }
    }

    private fun com.tom_roush.pdfbox.pdmodel.encryption.PDEncryption.isPreferAES(): Boolean {
        val cfm = extractCryptFilterMethod(this.cosObject)
        return cfm == "AESV2" || cfm == "AESV3"
    }

    private fun extractCryptFilterMethod(encryptDict: COSDictionary?): String? {
        if (encryptDict == null) return null
        val cfBase: COSBase? = encryptDict.getDictionaryObject(COSName.getPDFName("CF"))
        val cfDict = cfBase as? COSDictionary ?: return null
        val cfmName = COSName.getPDFName("CFM")
        val stdCf = cfDict.getDictionaryObject(COSName.getPDFName("StdCF")) as? COSDictionary
        stdCf?.getNameAsString(cfmName)?.let { return it }
        for (key in cfDict.keySet()) {
            val child = cfDict.getDictionaryObject(key) as? COSDictionary
            val method = child?.getNameAsString(cfmName)
            if (!method.isNullOrBlank()) return method
        }
        return null
    }

    /**
     * Lightweight byte-level inspection used only when PDDocument.load rejects an open-password PDF
     * before returning a PDDocument instance, so File Info can still show e.g. "Yes (AES-256)".
     */
    fun inferCipherFromRawPdf(file: File): PdfEncryptionCipher {
        return runCatching {
            val len = file.length()
            if (len <= 0L) return PdfEncryptionCipher.NONE
            val text = file.inputStream().use { inp ->
                val headBytes = ByteArray(minOf(len, MAX_TRAILER_SCAN_BYTES.toLong()).toInt())
                val headRead = inp.read(headBytes)
                val headStr = if (headRead > 0) String(headBytes, 0, headRead, Charsets.ISO_8859_1) else ""
                if (len <= MAX_TRAILER_SCAN_BYTES) {
                    headStr
                } else {
                    val tailBytes = ByteArray(MAX_TRAILER_SCAN_BYTES)
                    file.inputStream().use { tailInp ->
                        val skip = (len - MAX_TRAILER_SCAN_BYTES).coerceAtLeast(0L)
                        tailInp.skip(skip)
                        val tailRead = tailInp.read(tailBytes)
                        headStr + "\n" + if (tailRead > 0) String(tailBytes, 0, tailRead, Charsets.ISO_8859_1) else ""
                    }
                }
            }
            if (!text.contains("/Encrypt")) return PdfEncryptionCipher.NONE
            when {
                text.contains("/CFM/AESV3") || text.contains("/CFM /AESV3") ||
                    Regex("""/V\s+5\b""").containsMatchIn(text) ||
                    Regex("""/Length\s+256\b""").containsMatchIn(text) -> PdfEncryptionCipher.AES_256
                text.contains("/CFM/AESV2") || text.contains("/CFM /AESV2") -> PdfEncryptionCipher.AES_128
                Regex("""/Length\s+128\b""").containsMatchIn(text) ||
                    Regex("""/V\s+4\b""").containsMatchIn(text) ||
                    Regex("""/V\s+2\b""").containsMatchIn(text) -> PdfEncryptionCipher.RC4_128
                Regex("""/V\s+1\b""").containsMatchIn(text) -> PdfEncryptionCipher.RC4_40
                else -> PdfEncryptionCipher.UNKNOWN_ENCRYPTED
            }
        }.getOrDefault(PdfEncryptionCipher.UNKNOWN_ENCRYPTED)
    }

    private fun isPasswordRequiredError(t: Throwable): Boolean {
        val msg = t.message.orEmpty()
        return msg.contains("password is incorrect", ignoreCase = true) ||
            (msg.contains("decrypt", ignoreCase = true) && msg.contains("password", ignoreCase = true))
    }

    private fun isSecurityProviderError(t: Throwable): Boolean {
        if (t is NoSuchAlgorithmException || t is NoSuchPaddingException || t is ProviderException) {
            return true
        }
        val cause = t.cause
        if (cause is NoSuchAlgorithmException || cause is NoSuchPaddingException || cause is ProviderException || cause is GeneralSecurityException) {
            return true
        }
        val msg = t.message.orEmpty()
        return msg.contains("provider", ignoreCase = true) ||
            msg.contains("NoSuchAlgorithm", ignoreCase = true) ||
            msg.contains("AES/CBC", ignoreCase = true) ||
            msg.contains("SHA-384", ignoreCase = true) ||
            msg.contains("SHA-512", ignoreCase = true)
    }

    private fun isUnsupportedCryptoError(t: Throwable): Boolean {
        val msg = t.message.orEmpty()
        return msg.contains("Filter", ignoreCase = true) ||
            msg.contains("security handler", ignoreCase = true) ||
            msg.contains("public key", ignoreCase = true) ||
            msg.contains("algorithm", ignoreCase = true) ||
            msg.contains("Unknown Encryption Revision", ignoreCase = true) ||
            (t is IOException && msg.contains("Unsupported", ignoreCase = true))
    }

    /**
     * Debug-only diagnostic log. NEVER logs any password text, chars, or hashes.
     */
    private fun safeDebugLog(
        operation: String,
        revision: Int,
        keyLengthBits: Int,
        charLength: Int,
        byteLength: Int,
        outcome: String
    ) {
        if (!BuildConfig.DEBUG) return
        runCatching {
            Log.d(
                LOG_TAG,
                "op=$operation rev=$revision keyBits=$keyLengthBits chars=$charLength bytes=$byteLength outcome=$outcome"
            )
        }
    }
}

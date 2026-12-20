package com.example.service

import java.nio.charset.Charset
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import java.security.MessageDigest

/**
 * Shared password normalization, validation, encoding, wiping, and random-owner generation
 * used consistently across Protect, Unlock, Open, and Batch Unlock flows.
 *
 * Security & privacy invariants:
 * - Never logs, prints, or returns password contents in error messages.
 * - Never trims, lowercases, or silently truncates user passwords.
 * - Normalizes with Normalizer.NFC so composed/decomposed Unicode inputs match reliably.
 * - Enforces AES-256 (PDF 2.0 / R6) UTF-8 byte limits (1..127 bytes).
 */
object PasswordCodec {
    const val MIN_PROTECT_LENGTH = 4
    const val RECOMMENDED_MIN_LENGTH = 8
    const val MAX_AES256_BYTES = 127
    const val LEGACY_MAX_BYTES = 32
    const val RANDOM_OWNER_PASSWORD_LENGTH = 36

    private val OWNER_PASSWORD_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#\$%^&*()-_=+[]{}?"
    private val secureRandom = SecureRandom()

    data class EncodedPasswordResult(
        val normalizedString: String,
        val utf8Bytes: ByteArray,
        val charLength: Int,
        val byteLength: Int
    )

    sealed class ValidationResult {
        data class Valid(
            val encoded: EncodedPasswordResult,
            val leadingOrTrailingSpaceWarning: Boolean,
            val shortLengthWarning: Boolean
        ) : ValidationResult()

        data class Invalid(
            val message: String,
            val charLength: Int,
            val byteLength: Int
        ) : ValidationResult()
    }

    /**
     * Returns true if the exact committed text begins or ends with whitespace.
     * We never trim passwords; we warn the user instead.
     */
    fun hasLeadingOrTrailingSpace(text: String): Boolean {
        if (text.isEmpty()) return false
        return text.first().isWhitespace() || text.last().isWhitespace()
    }

    fun hasLeadingOrTrailingSpace(chars: CharArray): Boolean {
        if (chars.isEmpty()) return false
        return chars.first().isWhitespace() || chars.last().isWhitespace()
    }

    /**
     * Normalizes the exact committed password text with NFC without trimming, lowercasing, or truncating.
     */
    fun normalize(raw: String): String {
        if (raw.isEmpty()) return ""
        return Normalizer.normalize(raw, Normalizer.Form.NFC)
    }

    fun normalize(chars: CharArray): String {
        if (chars.isEmpty()) return ""
        return normalize(String(chars))
    }

    fun utf8ByteLength(raw: String): Int {
        if (raw.isEmpty()) return 0
        val bytes = normalize(raw).toByteArray(Charsets.UTF_8)
        return try {
            bytes.size
        } finally {
            wipeBytes(bytes)
        }
    }

    /**
     * Encodes the exact committed password using NFC + UTF-8. Never truncates.
     * Callers must wipe [EncodedPasswordResult.utf8Bytes] in a finally block after use.
     */
    fun encodeForAes256(raw: CharArray): EncodedPasswordResult {
        val normalized = normalize(raw)
        val utf8 = normalized.toByteArray(Charsets.UTF_8)
        return EncodedPasswordResult(
            normalizedString = normalized,
            utf8Bytes = utf8,
            charLength = normalized.length,
            byteLength = utf8.size
        )
    }

    /**
     * Validates a password for PDF protection (AES-256 / R6).
     * - Empty -> invalid
     * - < 4 chars -> invalid
     * - > 127 UTF-8 bytes -> invalid ("Password too long, maximum 127 bytes")
     * - 4..7 chars -> valid with shortLengthWarning = true
     * - Leading/trailing space -> valid with leadingOrTrailingSpaceWarning = true
     */
    fun validateForProtect(raw: String, requireNonEmpty: Boolean = true): ValidationResult {
        if (raw.isEmpty()) {
            return if (requireNonEmpty) {
                ValidationResult.Invalid("Enter a password.", 0, 0)
            } else {
                ValidationResult.Valid(
                    encoded = EncodedPasswordResult("", ByteArray(0), 0, 0),
                    leadingOrTrailingSpaceWarning = false,
                    shortLengthWarning = false
                )
            }
        }
        val normalized = normalize(raw)
        val utf8 = normalized.toByteArray(Charsets.UTF_8)
        val byteLen = utf8.size
        val charLen = normalized.length
        if (byteLen > MAX_AES256_BYTES) {
            wipeBytes(utf8)
            return ValidationResult.Invalid(
                message = "Password too long, maximum 127 bytes",
                charLength = charLen,
                byteLength = byteLen
            )
        }
        if (charLen < MIN_PROTECT_LENGTH) {
            wipeBytes(utf8)
            return ValidationResult.Invalid(
                message = "Use at least $MIN_PROTECT_LENGTH characters.",
                charLength = charLen,
                byteLength = byteLen
            )
        }
        return ValidationResult.Valid(
            encoded = EncodedPasswordResult(
                normalizedString = normalized,
                utf8Bytes = utf8,
                charLength = charLen,
                byteLength = byteLen
            ),
            leadingOrTrailingSpaceWarning = hasLeadingOrTrailingSpace(raw),
            shortLengthWarning = charLen < RECOMMENDED_MIN_LENGTH
        )
    }

    fun validateForProtect(chars: CharArray, requireNonEmpty: Boolean = true): ValidationResult {
        return validateForProtect(String(chars), requireNonEmpty)
    }

    /**
     * Exact content comparison of two committed password strings without trimming or mutating.
     */
    fun passwordsMatch(first: String, second: String): Boolean {
        return first.contentEquals(second)
    }

    fun passwordsMatch(first: CharArray, second: CharArray): Boolean {
        return first.contentEquals(second)
    }

    /**
     * Builds ordered candidate strings for opening/unlocking a PDF.
     * - First candidate is always the NFC-normalized exact text (standard AES-256 / UTF-8 or Latin-1).
     * - If raw input differed from NFC, also includes raw.
     * - For legacy PDFs (RC4-40/128, AES-128) created by other apps, adds an alternate encoding
     *   reinterpreting UTF-8 bytes as ISO-8859-1 so PDFBox's ISO-8859-1 handler receives exact UTF-8 bytes,
     *   and also tries PDFDocEncoding/Latin-1 truncated to 32 bytes if the input exceeds 32 bytes.
     * Never logs or exposes candidate values.
     */
    fun buildOpenCandidates(
        raw: CharArray,
        inferredCipher: PdfEncryptionCipher?
    ): List<Pair<String, String>> {
        if (raw.isEmpty()) return listOf("" to "empty")
        val rawStr = String(raw)
        val nfc = normalize(rawStr)
        val candidates = ArrayList<Pair<String, String>>(4)
        val seen = HashSet<String>(4)

        fun addCandidate(value: String, label: String) {
            if (seen.add(value)) {
                candidates.add(value to label)
            }
        }

        val isLegacy = inferredCipher == PdfEncryptionCipher.RC4_40 ||
            inferredCipher == PdfEncryptionCipher.RC4_128 ||
            inferredCipher == PdfEncryptionCipher.AES_128 ||
            inferredCipher == PdfEncryptionCipher.UNKNOWN_ENCRYPTED ||
            inferredCipher == null

        // Primary: NFC-normalized exact string (PDFBox uses UTF-8 for R5/R6, ISO-8859-1 for R2-R4)
        addCandidate(nfc, "nfc")
        if (rawStr != nfc) {
            addCandidate(rawStr, "raw")
        }

        if (isLegacy) {
            // Alternate encoding #1: pass UTF-8 bytes widened as ISO-8859-1 chars so PDFBox's R2-R4
            // getBytes(ISO_8859_1) produces the exact UTF-8 byte sequence used by some third-party writers.
            val utf8Bytes = nfc.toByteArray(Charsets.UTF_8)
            try {
                val utf8AsLatin1 = String(utf8Bytes, Charsets.ISO_8859_1)
                addCandidate(utf8AsLatin1, "utf8-as-latin1")
                if (utf8Bytes.size > LEGACY_MAX_BYTES) {
                    val clipped = utf8Bytes.copyOf(LEGACY_MAX_BYTES)
                    try {
                        addCandidate(String(clipped, Charsets.ISO_8859_1), "utf8-32b-as-latin1")
                    } finally {
                        wipeBytes(clipped)
                    }
                }
            } finally {
                wipeBytes(utf8Bytes)
            }

            // Alternate encoding #2: Latin-1 / PDFDocEncoding fallback for non-ASCII characters
            val latin1Charset = Charset.forName("ISO-8859-1")
            val latin1Bytes = nfc.toByteArray(latin1Charset)
            try {
                addCandidate(String(latin1Bytes, latin1Charset), "latin1")
                if (latin1Bytes.size > LEGACY_MAX_BYTES) {
                    val clipped = latin1Bytes.copyOf(LEGACY_MAX_BYTES)
                    try {
                        addCandidate(String(clipped, latin1Charset), "latin1-32b")
                    } finally {
                        wipeBytes(clipped)
                    }
                }
            } finally {
                wipeBytes(latin1Bytes)
            }
        }

        return candidates
    }

    /**
     * Generates a cryptographically random owner password (36 chars) distinct from the open password.
     * Used when "Separate permissions (owner) password" is OFF so the owner password is never empty
     * and never reuses the open password.
     */
    fun generateRandomOwnerPassword(length: Int = RANDOM_OWNER_PASSWORD_LENGTH): CharArray {
        val safeLen = length.coerceAtLeast(32)
        val out = CharArray(safeLen)
        for (i in 0 until safeLen) {
            out[i] = OWNER_PASSWORD_ALPHABET[secureRandom.nextInt(OWNER_PASSWORD_ALPHABET.length)]
        }
        return out
    }

    fun wipeChars(chars: CharArray?) {
        chars?.fill('\u0000')
    }

    fun wipeBytes(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    /**
     * Checks that the JCE / security providers required for PDF AES-256 (R6), AES-128, and SHA-256/384/512
     * are available on this device (Android 7–15 / JVM).
     */
    fun checkCryptoProviderAvailability(): String? {
        return try {
            Cipher.getInstance("AES/CBC/NoPadding")
            Cipher.getInstance("AES/CBC/PKCS5Padding")
            MessageDigest.getInstance("SHA-256")
            MessageDigest.getInstance("SHA-384")
            MessageDigest.getInstance("SHA-512")
            null
        } catch (t: Throwable) {
            t.message ?: t.javaClass.simpleName
        }
    }
}

package com.example.viewmodel

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import com.example.service.PasswordCodec
import com.example.service.PdfPermissionConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory snapshot state for Protect PDF forms.
 * All password fields live together in one atomic state object so confirm matching
 * always compares the exact current committed strings with contentEquals (never stale state).
 *
 * Intentionally holds NO SavedStateHandle / Bundle persistence so passwords survive
 * configuration changes (rotation) via ViewModel retention, yet are automatically cleared
 * on process death.
 */
data class ProtectFormSnapshot(
    val openField: TextFieldValue = TextFieldValue(""),
    val confirmOpenField: TextFieldValue = TextFieldValue(""),
    val useSeparateOwner: Boolean = false,
    val ownerField: TextFieldValue = TextFieldValue(""),
    val confirmOwnerField: TextFieldValue = TextFieldValue(""),
    val allowPrinting: Boolean = true,
    val allowCopying: Boolean = true,
    val allowEditing: Boolean = true,
    val allowAnnotating: Boolean = true
) {
    val openText: String get() = openField.text
    val confirmOpenText: String get() = confirmOpenField.text
    val ownerText: String get() = ownerField.text
    val confirmOwnerText: String get() = confirmOwnerField.text

    val openValidation: PasswordCodec.ValidationResult
        get() = PasswordCodec.validateForProtect(openText, requireNonEmpty = true)

    val ownerValidation: PasswordCodec.ValidationResult?
        get() = if (useSeparateOwner) {
            PasswordCodec.validateForProtect(ownerText, requireNonEmpty = true)
        } else {
            null
        }

    val openMismatch: Boolean
        get() = openText.isNotEmpty() &&
            confirmOpenText.isNotEmpty() &&
            !PasswordCodec.passwordsMatch(openText, confirmOpenText)

    val ownerMismatch: Boolean
        get() = useSeparateOwner &&
            ownerText.isNotEmpty() &&
            confirmOwnerText.isNotEmpty() &&
            !PasswordCodec.passwordsMatch(ownerText, confirmOwnerText)

    val openHasEdgeSpace: Boolean
        get() = PasswordCodec.hasLeadingOrTrailingSpace(openText)

    val confirmOpenHasEdgeSpace: Boolean
        get() = PasswordCodec.hasLeadingOrTrailingSpace(confirmOpenText)

    val ownerHasEdgeSpace: Boolean
        get() = useSeparateOwner && PasswordCodec.hasLeadingOrTrailingSpace(ownerText)

    val confirmOwnerHasEdgeSpace: Boolean
        get() = useSeparateOwner && PasswordCodec.hasLeadingOrTrailingSpace(confirmOwnerText)

    val canSubmit: Boolean
        get() {
            if (openText.isEmpty() || confirmOpenText.isEmpty()) return false
            if (!PasswordCodec.passwordsMatch(openText, confirmOpenText)) return false
            if (openValidation !is PasswordCodec.ValidationResult.Valid) return false
            if (useSeparateOwner) {
                if (ownerText.isEmpty() || confirmOwnerText.isEmpty()) return false
                if (!PasswordCodec.passwordsMatch(ownerText, confirmOwnerText)) return false
                if (ownerValidation !is PasswordCodec.ValidationResult.Valid) return false
            }
            return true
        }

    fun permissionsSummary(): String {
        val allowed = buildList {
            if (allowPrinting) add("Print")
            if (allowCopying) add("Copy")
            if (allowEditing) add("Edit")
            if (allowAnnotating) add("Annotate")
        }
        return when {
            allowed.size == 4 -> "All permissions allowed (Print, Copy, Edit, Annotate)"
            allowed.isEmpty() -> "Restricted (Print, Copy, Edit, Annotate disabled)"
            else -> "Allowed: ${allowed.joinToString(", ")}"
        }
    }

    fun toPermissionConfig(): PdfPermissionConfig = PdfPermissionConfig(
        allowPrinting = allowPrinting,
        allowCopying = allowCopying,
        allowEditing = allowEditing,
        allowAnnotating = allowAnnotating
    )
}

class PdfProtectFormViewModel : ViewModel() {
    private val _form = MutableStateFlow(ProtectFormSnapshot())
    val form: StateFlow<ProtectFormSnapshot> = _form.asStateFlow()

    fun updateOpen(value: TextFieldValue) {
        _form.update { it.copy(openField = value) }
    }

    fun updateConfirmOpen(value: TextFieldValue) {
        _form.update { it.copy(confirmOpenField = value) }
    }

    fun setUseSeparateOwner(enabled: Boolean) {
        _form.update {
            if (enabled) {
                it.copy(useSeparateOwner = true)
            } else {
                it.copy(
                    useSeparateOwner = false,
                    ownerField = TextFieldValue(""),
                    confirmOwnerField = TextFieldValue("")
                )
            }
        }
    }

    fun updateOwner(value: TextFieldValue) {
        _form.update { it.copy(ownerField = value) }
    }

    fun updateConfirmOwner(value: TextFieldValue) {
        _form.update { it.copy(confirmOwnerField = value) }
    }

    fun setAllowPrinting(allowed: Boolean) {
        _form.update { it.copy(allowPrinting = allowed) }
    }

    fun setAllowCopying(allowed: Boolean) {
        _form.update { it.copy(allowCopying = allowed) }
    }

    fun setAllowEditing(allowed: Boolean) {
        _form.update { it.copy(allowEditing = allowed) }
    }

    fun setAllowAnnotating(allowed: Boolean) {
        _form.update { it.copy(allowAnnotating = allowed) }
    }

    fun clearPasswords() {
        _form.update {
            it.copy(
                openField = TextFieldValue(""),
                confirmOpenField = TextFieldValue(""),
                ownerField = TextFieldValue(""),
                confirmOwnerField = TextFieldValue("")
            )
        }
    }

    override fun onCleared() {
        clearPasswords()
        super.onCleared()
    }
}

package com.example.notifications

/**
 * Lightweight in-memory tracker holding the currently open document with unsaved edits.
 * Used when the app moves to the background to schedule a gentle reminder notification.
 */
object IncompleteTaskTracker {
    @Volatile
    var activeDocumentName: String? = null
        private set

    fun update(isDirty: Boolean, documentName: String?) {
        activeDocumentName = if (isDirty && !documentName.isNullOrBlank()) {
            documentName.trim()
        } else {
            null
        }
    }

    fun clear() {
        activeDocumentName = null
    }
}

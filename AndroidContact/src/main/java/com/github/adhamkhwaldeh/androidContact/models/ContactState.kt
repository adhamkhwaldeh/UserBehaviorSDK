package com.github.adhamkhwaldeh.androidContact.models

sealed interface ContactState {
    data class Success(val contacts: List<AndroidContact>) : ContactState
    data object PermissionDenied : ContactState
    data class Error(val exception: Exception) : ContactState
}

/** Updated entries contain the new values. Deleted entries contain the previous values. */
data class ContactChangeSet(
    val added: List<AndroidContact>,
    val updated: List<AndroidContact>,
    val deleted: List<AndroidContact>,
)

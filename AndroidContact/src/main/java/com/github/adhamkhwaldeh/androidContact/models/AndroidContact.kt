package com.github.adhamkhwaldeh.androidContact.models

import android.net.Uri

/** A contact from Android's Contacts Provider, with its phone numbers and email addresses. */
data class AndroidContact @JvmOverloads constructor(
    val id: Long,
    val lookupKey: String?,
    val displayName: String?,
    val phoneNumbers: List<String>,
    val emailAddresses: List<String>,
    val photoThumbnailUri: Uri? = null,
)

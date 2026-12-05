package com.github.adhamkhwaldeh.androidFiles.models

import android.net.Uri

/** A file or directory returned by the file manager. Providers may omit metadata. */
data class AndroidFile(
    val uri: Uri,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,
    val lastModifiedMillis: Long?,
)

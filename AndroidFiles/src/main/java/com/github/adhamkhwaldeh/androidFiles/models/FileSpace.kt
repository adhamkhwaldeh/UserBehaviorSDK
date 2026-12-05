package com.github.adhamkhwaldeh.androidFiles.models

/** Storage volume capacity and the size of the selected local file or directory. */
data class FileSpace(
    val totalBytes: Long,
    val usableBytes: Long,
    val entryBytes: Long,
)

package com.github.adhamkhwaldeh.androidFiles.models

data class FileChangeSet(
    val added: List<AndroidFile>,
    val updated: List<AndroidFile>,
    val deleted: List<AndroidFile>,
)

sealed interface DirectoryState {
    /** The initial successful listing after subscription or permission restoration has no delta. */
    data class Success(val files: List<AndroidFile>, val changes: FileChangeSet?) : DirectoryState
    data object PermissionDenied : DirectoryState
    data class Error(val exception: Exception) : DirectoryState
}

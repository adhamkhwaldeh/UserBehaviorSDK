package com.github.adhamkhwaldeh.androidPermissions.models

import android.net.Uri

/** Outcome of a request to open a file through Android's document picker. */
sealed interface FileAccessResult {
    /** The picker returned the [uri] for the selected file. */
    data class Selected(val uri: Uri) : FileAccessResult

    /** The picker was closed without a selection. */
    object Cancelled : FileAccessResult

    /** The picker returned an unexpected result code or failed to supply a content URI. */
    object InvalidResult : FileAccessResult
}

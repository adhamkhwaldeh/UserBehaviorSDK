package com.github.adhamkhwaldeh.androidPermissions.managers

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult
import java.io.IOException
import java.io.InputStream

internal class FileAccessManager(
    private val context: Context,
) : AndroidAccessManager(), IFileAccessManager {
    private val contentResolver = context.contentResolver

    override fun createOpenFileIntent(mimeType: String): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            )
        }

    override fun parseOpenFileResult(resultCode: Int, data: Intent?): FileAccessResult =
        when (resultCode) {
            Activity.RESULT_CANCELED -> FileAccessResult.Cancelled
            Activity.RESULT_OK -> {
                val uri = data?.data
                if (uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT) {
                    FileAccessResult.Selected(uri)
                } else {
                    FileAccessResult.InvalidResult
                }
            }
            else -> FileAccessResult.InvalidResult
        }

    override fun hasReadPermission(uri: Uri): Boolean =
        uri.scheme == ContentResolver.SCHEME_CONTENT &&
            context.checkUriPermission(
                uri,
                Process.myPid(),
                Process.myUid(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED

    override fun persistReadAccess(uri: Uri) {
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    override fun releaseReadAccess(uri: Uri) {
        contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    override fun openInputStream(uri: Uri): InputStream =
        contentResolver.openInputStream(uri)
            ?: throw IOException("File provider could not open a stream")
}

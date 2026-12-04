package com.github.adhamkhwaldeh.androidPermissions.managers

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManager
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions
import java.io.IOException
import java.io.InputStream

/** Provides read access to files selected through Android's Storage Access Framework. */
interface IFileAccessManager : BaseManager<CallbackListener, ErrorListener, BaseSDKOptions> {
    companion object {
        /** Creates a manager backed by the application's content resolver. */
        fun create(context: Context): IFileAccessManager =
            FileAccessManager(context.applicationContext)
    }

    /** Creates a system picker intent for one file matching [mimeType]. */
    fun createOpenFileIntent(mimeType: String = "*/*"): Intent

    /** Interprets the result returned by the system picker. */
    fun parseOpenFileResult(resultCode: Int, data: Intent?): FileAccessResult

    /** Checks whether the app holds a read grant for this document picker [uri]. */
    fun hasReadPermission(uri: Uri): Boolean

    /**
     * Keeps read access to a selected [uri] across device restarts. Save the URI separately.
     * @throws SecurityException if Android did not grant persistable read access.
     */
    @Throws(SecurityException::class)
    fun persistReadAccess(uri: Uri)

    /**
     * Releases a persisted read grant when the app no longer needs it.
     * @throws SecurityException if the app does not hold the persisted grant.
     */
    @Throws(SecurityException::class)
    fun releaseReadAccess(uri: Uri)

    /**
     * Opens [uri] for reading. Call from a background thread and close the returned stream.
     * @throws IOException if the file or its provider cannot be opened.
     * @throws SecurityException if the app does not have read access.
     */
    @Throws(IOException::class, SecurityException::class)
    fun openInputStream(uri: Uri): InputStream
}

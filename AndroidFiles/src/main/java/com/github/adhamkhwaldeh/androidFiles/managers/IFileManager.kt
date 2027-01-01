package com.github.adhamkhwaldeh.androidFiles.managers

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import com.github.adhamkhwaldeh.androidFiles.models.AndroidFile
import com.github.adhamkhwaldeh.androidFiles.models.FileSpace
import com.github.adhamkhwaldeh.androidPermissions.managers.IFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult
import com.github.adhamkhwaldeh.androidFiles.models.DirectoryState
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.function.LongConsumer

/** Manages app-accessible local files and documents granted through Android's picker. */
interface IFileManager : IFileAccessManager {
    /** Live MediaStore invalidations across volumes. Android may omit the URI. */
    fun observeFileChanges(): Flow<Uri?>

    /** Watch immediate children of a local directory, including non-media files. */
    fun observeDirectory(directory: File): Flow<DirectoryState>

    /** Watch immediate children of a granted document tree or nested directory. */
    fun observeDirectory(directory: Uri): Flow<DirectoryState>

    companion object {
        fun create(context: Context): IFileManager {
            val appContext = context.applicationContext
            return FileManager(appContext, IFileAccessManager.create(appContext))
        }
    }

    /** Creates a system picker intent for one directory with read access. */
    fun createOpenDirectoryIntent(): Intent

    /** Creates a folder picker intent that also requests a write grant when [writable] is true. */
    fun createOpenDirectoryIntent(writable: Boolean): Intent

    /** Interprets the folder picker result. The selected URI can be passed to [listDirectory]. */
    fun parseOpenDirectoryResult(resultCode: Int, data: Intent?): FileAccessResult

    /**
     * Lists local files and directories below [directory], excluding symbolic links.
     * Set [recursive] to include descendants. Call from a background thread.
     * @throws IOException if a directory cannot be listed.
     * @throws SecurityException if Android denies access.
     */
    @Throws(IOException::class, SecurityException::class)
    fun listDirectory(directory: File, recursive: Boolean = false): List<AndroidFile>

    /**
     * Lists the immediate children of a selected folder or a directory URI from a previous listing.
     * Call from a background thread.
     * @throws IllegalArgumentException if [directory] is not a tree or tree document URI.
     * @throws IOException if the provider cannot supply a complete listing.
     * @throws SecurityException if Android denies access.
     */
    @Throws(IOException::class, SecurityException::class)
    fun listDirectory(directory: Uri): List<AndroidFile>

    /**
     * Opens a local file URI from a listing or a content URI from the document provider.
     * Call from a background thread and close the returned stream.
     */
    @Throws(IOException::class, SecurityException::class)
    override fun openInputStream(uri: Uri): InputStream

    /** Opens an app-accessible local file. Call from a background thread and close the stream. */
    @Throws(IOException::class, SecurityException::class)
    fun openInputStream(file: File): InputStream

    /** Returns the app's internal files directory and available app-specific external directories. */
    fun getStorageDirectories(): List<File>

    /** Checks whether the app can read this local file or directory. */
    fun isReadable(file: File): Boolean

    /** Checks whether this directory is readable. Listing can still fail if access changes. */
    fun canListFiles(directory: File): Boolean

    /** Checks writability without creating a test file. For a new entry, checks its parent. */
    fun isWritable(file: File): Boolean

    /** Returns the app's effective local permissions in the order r, w, x. */
    fun parseFilePermission(file: File): String

    /** Returns the sum of regular file sizes, skipping symbolic links. Call off the main thread. */
    @Throws(IOException::class, SecurityException::class)
    fun folderSize(directory: File): Long = folderSize(directory, null)

    /** Reports cumulative bytes after each file, on the calling thread. */
    @Throws(IOException::class, SecurityException::class)
    fun folderSize(directory: File, onProgress: LongConsumer?): Long

    /** Returns the storage volume capacity, usable space, and entry size. Call off the main thread. */
    @Throws(IOException::class, SecurityException::class)
    fun getSpaces(file: File): FileSpace

    /** Creates a local directory and any missing parents. An existing directory is success. */
    fun mkdir(directory: File): Boolean

    /** Creates an empty local file. An existing regular file is success and retains its contents. */
    @Throws(IOException::class, SecurityException::class)
    fun mkfile(file: File): Boolean

    /** Deletes one local entry. A directory must be empty. */
    fun delete(file: File): Boolean

    /**
     * Deletes a local file or directory tree, treating symbolic links as individual entries.
     * Returns false if deletion fails or the entry is missing. A failure can leave partial changes.
     * Call off the main thread.
     */
    fun recursiveDelete(file: File): Boolean

    /** Renames an entry within its parent directory. Returns false if the destination already exists. */
    fun rename(file: File, displayName: String): Boolean

    /** Opens a local file for writing, truncating existing contents. The caller closes the stream. */
    @Throws(IOException::class, SecurityException::class)
    fun openOutputStream(file: File): OutputStream

    /** Opens a local file or granted content URI for writing with truncation requested. */
    @Throws(IOException::class, SecurityException::class)
    fun openOutputStream(uri: Uri): OutputStream

    /** Checks Android's write URI grant. The provider may restrict individual operations. */
    fun hasWritePermission(uri: Uri): Boolean

    /** Keeps the picker URI's write grant across restarts. Save the URI separately. */
    @Throws(SecurityException::class)
    fun persistWriteAccess(uri: Uri)

    /** Releases a previously persisted write grant. */
    @Throws(SecurityException::class)
    fun releaseWriteAccess(uri: Uri)

    /**
     * Looks up a descendant by display names, using a picked folder or one of its directory URIs.
     * Returns null if a segment is missing. Call off the main thread.
     */
    @Throws(IOException::class, SecurityException::class)
    fun findDocument(directory: Uri, vararg pathSegments: String): AndroidFile?

    /** Creates a child of a writable picked directory. Use the directory MIME type for folders. */
    @Throws(IOException::class, SecurityException::class)
    fun createDocument(directory: Uri, mimeType: String, displayName: String): Uri

    /** Renames a document and returns its current URI, which may have changed. */
    @Throws(IOException::class, SecurityException::class)
    fun renameDocument(uri: Uri, displayName: String): Uri

    /** Deletes a writable document. The provider determines how it handles directory contents. */
    @Throws(IOException::class, SecurityException::class)
    fun deleteDocument(uri: Uri): Boolean

    /** Prepares an ACTION_VIEW intent for a content URI, including a temporary read grant. */
    fun createViewIntent(uri: Uri): Intent = createViewIntent(uri, null)

    /** Prepares a viewer intent using [mimeType] when supplied. */
    fun createViewIntent(uri: Uri, mimeType: String?): Intent

    /** Asks Android to index the file. */
    fun scanFile(file: File) = scanFile(file, null)

    /** Asks Android to index the file and optionally reports the result through [listener]. */
    fun scanFile(file: File, listener: MediaScannerConnection.OnScanCompletedListener?)
}

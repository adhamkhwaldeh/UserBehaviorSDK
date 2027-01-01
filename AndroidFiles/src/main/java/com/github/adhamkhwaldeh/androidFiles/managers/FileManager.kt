package com.github.adhamkhwaldeh.androidFiles.managers

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Process
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.github.adhamkhwaldeh.androidFiles.models.AndroidFile
import com.github.adhamkhwaldeh.androidPermissions.managers.IFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult
import org.apache.commons.io.IOUtils
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.function.LongConsumer

internal class FileManager(
    private val context: Context,
    private val fileAccess: IFileAccessManager,
) : IFileManager, IFileAccessManager by fileAccess {
    private val resolver = context.contentResolver

    private val mediaChanges by lazy { mediaChanges(resolver) }

    override fun observeFileChanges() = mediaChanges

    override fun observeDirectory(directory: File) =
        directoryStates(localSignals(directory)) { listDirectory(directory) }

    override fun observeDirectory(directory: Uri) =
        directoryStates(providerSignals(resolver, childrenUri(directory))) { listDirectory(directory) }

    override fun createOpenDirectoryIntent(): Intent = createOpenDirectoryIntent(writable = false)

    override fun createOpenDirectoryIntent(writable: Boolean): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
        ).apply {
            if (writable) addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

    override fun parseOpenDirectoryResult(resultCode: Int, data: Intent?): FileAccessResult {
        val result = parseOpenFileResult(resultCode, data)
        return if (result is FileAccessResult.Selected && !result.uri.isFolderTreeRoot()) {
            FileAccessResult.InvalidResult
        } else {
            result
        }
    }

    override fun listDirectory(directory: File, recursive: Boolean): List<AndroidFile> =
        LocalFiles.list(directory, recursive).map { file ->
            val isDirectory = file.isDirectory
            AndroidFile(
                uri = Uri.fromFile(file),
                name = file.name,
                isDirectory = isDirectory,
                sizeBytes = if (isDirectory) null else file.length(),
                lastModifiedMillis = file.lastModified().takeIf { it != 0L },
            )
        }.sortedWith(fileOrder)

    private fun childrenUri(directory: Uri) =
        DocumentsContract.buildChildDocumentsUriUsingTree(directory, directory.treeDocumentId())

    override fun listDirectory(directory: Uri): List<AndroidFile> {
        val childrenUri = childrenUri(directory)
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )

        val children = resolver.query(childrenUri, columns, null, null, null)?.use { cursor ->
            if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING) ||
                cursor.extras.containsKey(DocumentsContract.EXTRA_ERROR)
            ) {
                throw IOException("The document provider could not supply a complete directory listing")
            }
            val idColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
            val nameColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
            val typeColumn = cursor.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
            val sizeColumn = cursor.getColumnIndex(Document.COLUMN_SIZE)
            val timeColumn = cursor.getColumnIndex(Document.COLUMN_LAST_MODIFIED)
            buildList<AndroidFile> {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idColumn)?.takeIf { it.isNotEmpty() }
                        ?: throw IOException("The document provider returned an entry without an ID")
                    val isDirectory = cursor.getString(typeColumn) == Document.MIME_TYPE_DIR
                    add(
                        AndroidFile(
                            uri = DocumentsContract.buildDocumentUriUsingTree(directory, id),
                            name = cursor.getString(nameColumn) ?: id,
                            isDirectory = isDirectory,
                            sizeBytes = if (isDirectory || sizeColumn < 0 || cursor.isNull(sizeColumn)) {
                                null
                            } else {
                                cursor.getLong(sizeColumn)
                            },
                            lastModifiedMillis = if (timeColumn < 0 || cursor.isNull(timeColumn)) {
                                null
                            } else {
                                cursor.getLong(timeColumn)
                            },
                        ),
                    )
                }
            }
        } ?: throw IOException("The document provider did not return a directory listing")
        return children.sortedWith(fileOrder)
    }

    override fun openInputStream(uri: Uri): InputStream = when (uri.scheme) {
        ContentResolver.SCHEME_CONTENT -> IOUtils.buffer(fileAccess.openInputStream(uri))
        ContentResolver.SCHEME_FILE -> openInputStream(uri.localFile())
        else -> throw IllegalArgumentException("Expected a file or content URI")
    }

    override fun openInputStream(file: File): InputStream {
        if (!file.isFile) throw IOException("The requested path is not a regular file")
        return IOUtils.buffer(FileInputStream(file))
    }

    override fun getStorageDirectories(): List<File> =
        (listOf(context.filesDir) + context.getExternalFilesDirs(null).filterNotNull())
            .filter(LocalFiles::canListFiles)
            .distinct()

    override fun isReadable(file: File): Boolean = LocalFiles.isReadable(file)

    override fun canListFiles(directory: File): Boolean = LocalFiles.canListFiles(directory)

    override fun isWritable(file: File): Boolean = LocalFiles.isWritable(file)

    override fun parseFilePermission(file: File): String = LocalFiles.parseFilePermission(file)

    override fun folderSize(directory: File, onProgress: LongConsumer?): Long = LocalFiles.folderSize(directory, onProgress)

    override fun getSpaces(file: File) = LocalFiles.getSpaces(file)

    override fun mkdir(directory: File): Boolean = LocalFiles.mkdir(directory)

    override fun mkfile(file: File): Boolean = LocalFiles.mkfile(file)

    override fun delete(file: File): Boolean = LocalFiles.delete(file)

    override fun recursiveDelete(file: File): Boolean = LocalFiles.recursiveDelete(file)

    override fun rename(file: File, displayName: String): Boolean = LocalFiles.rename(file, displayName)

    override fun openOutputStream(file: File): OutputStream = IOUtils.buffer(LocalFiles.openOutputStream(file))

    override fun openOutputStream(uri: Uri): OutputStream = when (uri.scheme) {
        ContentResolver.SCHEME_FILE -> openOutputStream(uri.localFile())
        ContentResolver.SCHEME_CONTENT -> {
            val output = resolver.openOutputStream(uri, "wt")
                ?: throw IOException("File provider could not open a stream")
            IOUtils.buffer(output)
        }
        else -> throw IllegalArgumentException("Expected a file or content URI")
    }

    override fun hasWritePermission(uri: Uri): Boolean =
        uri.scheme == ContentResolver.SCHEME_CONTENT &&
            context.checkUriPermission(
                uri,
                Process.myPid(),
                Process.myUid(),
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED

    override fun persistWriteAccess(uri: Uri) {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    override fun releaseWriteAccess(uri: Uri) {
        resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }

    override fun findDocument(directory: Uri, vararg pathSegments: String): AndroidFile? {
        require(pathSegments.isNotEmpty() && pathSegments.all { it.isNotEmpty() }) {
            "Expected one or more non-empty display names"
        }
        var parent = directory
        for ((index, name) in pathSegments.withIndex()) {
            val child = listDirectory(parent).firstOrNull { it.name == name } ?: return null
            if (index == pathSegments.lastIndex) return child
            if (!child.isDirectory) return null
            parent = child.uri
        }
        return null
    }

    override fun createDocument(directory: Uri, mimeType: String, displayName: String): Uri {
        val parent = DocumentsContract.buildDocumentUriUsingTree(directory, directory.treeDocumentId())
        return DocumentsContract.createDocument(resolver, parent, mimeType, displayName)
            ?: throw IOException("The document provider could not create the entry")
    }

    override fun renameDocument(uri: Uri, displayName: String): Uri =
        DocumentsContract.renameDocument(resolver, uri.asDocumentUri(), displayName)
            ?: throw IOException("The document provider could not rename the entry")

    override fun deleteDocument(uri: Uri): Boolean =
        DocumentsContract.deleteDocument(resolver, uri.asDocumentUri())

    override fun createViewIntent(uri: Uri, mimeType: String?): Intent {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "Expected a content URI" }
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType ?: resolver.getType(uri) ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    override fun scanFile(file: File, listener: MediaScannerConnection.OnScanCompletedListener?) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, listener)
    }

    private fun Uri.localFile(): File {
        val filePath = path
        require(authority.isNullOrEmpty() && !filePath.isNullOrEmpty()) { "Expected a local file URI" }
        return File(filePath)
    }

    private fun Uri.asDocumentUri(): Uri {
        if (isFolderTreeRoot()) {
            return DocumentsContract.buildDocumentUriUsingTree(this, DocumentsContract.getTreeDocumentId(this))
        }
        require(DocumentsContract.isDocumentUri(context, this)) { "Expected a document URI" }
        return this
    }

    private fun Uri.treeDocumentId(): String {
        val segments = pathSegments
        return when {
            isFolderTreeRoot() -> DocumentsContract.getTreeDocumentId(this)
            isFolderTree() && segments.size == 4 && segments[2] == "document" ->
                DocumentsContract.getDocumentId(this)
            else -> throw IllegalArgumentException("Expected a folder picker or tree document URI")
        }
    }

    private fun Uri.isFolderTree(): Boolean =
        scheme == ContentResolver.SCHEME_CONTENT && !authority.isNullOrEmpty() &&
            DocumentsContract.isTreeUri(this)

    private fun Uri.isFolderTreeRoot(): Boolean = isFolderTree() && pathSegments.size == 2
}

private val fileOrder =
    compareByDescending<AndroidFile> { it.isDirectory }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        .thenBy { it.uri.toString() }

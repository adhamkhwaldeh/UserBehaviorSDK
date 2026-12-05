package com.github.adhamkhwaldeh.androidFiles.managers

import android.annotation.TargetApi
import android.os.Build
import com.github.adhamkhwaldeh.androidFiles.models.FileSpace
import org.apache.commons.io.file.PathUtils
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.function.LongConsumer

internal object LocalFiles {
    fun list(directory: File, recursive: Boolean): List<File> = buildList {
        walk(directory, recursive) { file, _ -> add(file) }
    }

    fun folderSize(directory: File, onProgress: LongConsumer?): Long {
        var bytes = 0L
        walk(directory, recursive = true) { _, size ->
            if (size != null) {
                bytes += size
                onProgress?.accept(bytes)
            }
        }
        return bytes
    }

    fun getSpaces(file: File): FileSpace {
        val bytes = when {
            file.isDirectory -> folderSize(file, null)
            file.isFile -> file.length()
            else -> throw IOException("The requested file or directory is unavailable")
        }
        return FileSpace(file.totalSpace, file.usableSpace, bytes)
    }

    fun isReadable(file: File): Boolean = checkAccess { file.canRead() }

    fun canListFiles(directory: File): Boolean = checkAccess { directory.isDirectory && directory.canRead() }

    fun isWritable(file: File): Boolean = checkAccess {
        if (file.exists()) {
            file.canWrite() && (!file.isDirectory || file.canExecute())
        } else {
            val parent = file.absoluteFile.parentFile
            parent != null && parent.isDirectory && parent.canWrite() && parent.canExecute()
        }
    }

    fun parseFilePermission(file: File): String = buildString {
        if (file.canRead()) append('r')
        if (file.canWrite()) append('w')
        if (file.canExecute()) append('x')
    }

    fun mkdir(directory: File): Boolean = directory.mkdirs() || directory.isDirectory

    fun mkfile(file: File): Boolean =
        if (file.exists()) file.isFile else file.createNewFile() || file.isFile

    fun delete(file: File): Boolean = file.delete()

    fun recursiveDelete(file: File): Boolean {
        val absolute = file.absoluteFile
        val parent = absolute.parentFile ?: return false
        if (absolute.name == "." || absolute.name == "..") return false
        return try {
            val root = File(parent.canonicalFile, absolute.name)
            when {
                root.delete() -> true
                !root.isDirectory || root != root.canonicalFile -> false
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    NioFiles.deleteTree(root)
                    true
                }
                else -> deleteTreeLegacy(root)
            }
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun rename(file: File, displayName: String): Boolean {
        require(displayName.isNotEmpty() && displayName != "." && displayName != ".." &&
            '/' !in displayName && '\\' !in displayName && '\u0000' !in displayName
        ) { "Expected a single file name" }
        val parent = file.absoluteFile.parentFile ?: return false
        val destination = File(parent, displayName)
        if (destination.exists()) return file.absoluteFile == destination
        return file.renameTo(destination)
    }

    fun openOutputStream(file: File) = FileOutputStream(file)

    private fun walk(directory: File, recursive: Boolean, onEntry: (File, Long?) -> Unit) {
        val root = directory.canonicalFile
        if (!root.isDirectory) throw IOException("The requested path is not a directory")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NioFiles.walk(root, recursive, onEntry)
            return
        }

        // Android 24 and 25 do not expose the java.nio.file APIs used by Commons IO.
        val pending = ArrayDeque<File>()
        pending.add(root)
        while (pending.isNotEmpty()) {
            val children = pending.removeLast().listFiles()
                ?: throw IOException("Could not list a local directory")
            for (child in children) {
                if (child != child.canonicalFile) continue
                if (child.isDirectory) {
                    onEntry(child, null)
                    if (recursive) pending.add(child)
                } else if (child.isFile) {
                    onEntry(child, child.length())
                }
            }
        }
    }

    private fun deleteTreeLegacy(root: File): Boolean {
        val pending = ArrayDeque<Pair<File, Boolean>>()
        pending.add(root to false)
        while (pending.isNotEmpty()) {
            val (entry, visited) = pending.removeLast()
            if (entry.delete()) continue
            if (visited || !entry.isDirectory || entry != entry.canonicalFile) return false
            val children = entry.listFiles() ?: return false
            pending.add(entry to true)
            for (child in children) pending.add(child to false)
        }
        return true
    }

    private inline fun checkAccess(check: () -> Boolean): Boolean = try {
        check()
    } catch (_: SecurityException) {
        false
    }
}

@TargetApi(Build.VERSION_CODES.O)
private object NioFiles {
    fun walk(directory: File, recursive: Boolean, onEntry: (File, Long?) -> Unit) {
        val root = directory.toPath()
        val visitor = object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(path: Path, attributes: BasicFileAttributes): FileVisitResult {
                if (path != root) onEntry(path.toFile(), null)
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attributes: BasicFileAttributes): FileVisitResult {
                // At the depth limit, the visitor receives directories here as well.
                if (attributes.isRegularFile) onEntry(path.toFile(), attributes.size())
                if (attributes.isDirectory) onEntry(path.toFile(), null)
                return FileVisitResult.CONTINUE
            }
        }
        PathUtils.visitFileTree(visitor, root, emptySet(), if (recursive) Int.MAX_VALUE else 1)
    }

    fun deleteTree(root: File) {
        PathUtils.delete(root.toPath())
    }
}

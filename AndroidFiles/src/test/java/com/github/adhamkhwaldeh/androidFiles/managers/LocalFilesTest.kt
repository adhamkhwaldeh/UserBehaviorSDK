package com.github.adhamkhwaldeh.androidFiles.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class LocalFilesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun folderSizeReportsCumulativeBytesAndMatchesSpaceDetails() {
        val directory = temporary.newFolder()
        File(directory, "extensionless").writeText("one")
        val nested = File(directory, "nested").apply { mkdir() }
        File(nested, "file.txt").writeText("three")
        val progress = mutableListOf<Long>()

        assertEquals(8L, LocalFiles.folderSize(directory) { progress.add(it) })
        assertEquals(2, progress.size)
        assertTrue(progress.first() in 1L until progress.last())
        assertEquals(8L, progress.last())
        assertEquals(8L, LocalFiles.getSpaces(directory).entryBytes)
        assertEquals(5L, LocalFiles.getSpaces(File(nested, "file.txt")).entryBytes)
    }

    @Test
    fun createOperationsAreIdempotentAndWritableCheckDoesNotCreateAnEntry() {
        val directory = File(temporary.root, "one/two")
        val file = File(directory, "test.txt")

        assertTrue(LocalFiles.mkdir(directory))
        assertTrue(LocalFiles.mkdir(directory))
        assertTrue(LocalFiles.isWritable(file))
        assertFalse(file.exists())
        assertTrue(LocalFiles.mkfile(file))
        file.writeText("contents")
        assertTrue(LocalFiles.mkfile(file))
        assertFalse(LocalFiles.mkfile(directory))
        assertEquals("contents", file.readText())
    }

    @Test
    fun renameDoesNotReplaceAnExistingFile() {
        val source = temporary.newFile("source.txt").apply { writeText("source") }
        val target = temporary.newFile("target.txt").apply { writeText("target") }

        assertFalse(LocalFiles.rename(source, target.name))
        assertEquals("source", source.readText())
        assertEquals("target", target.readText())
        assertTrue(LocalFiles.rename(source, "renamed.txt"))
        assertEquals("source", File(temporary.root, "renamed.txt").readText())
    }

    @Test
    fun recursiveDeleteRemovesChildrenButNonRecursiveDeleteRequiresAnEmptyDirectory() {
        val directory = temporary.newFolder()
        val nested = File(directory, "nested").apply { mkdir() }
        File(nested, "file.txt").writeText("contents")

        assertFalse(LocalFiles.delete(directory))
        assertTrue(LocalFiles.recursiveDelete(directory))
        assertFalse(directory.exists())
        assertFalse(LocalFiles.recursiveDelete(directory))
    }

    @Test
    fun recursiveDeleteDoesNotFollowLinksToOtherDirectories() {
        val directory = temporary.newFolder()
        val target = temporary.newFolder()
        val original = File(target, "keep.txt").apply { writeText("contents") }
        try {
            Files.createSymbolicLink(File(directory, "link").toPath(), target.toPath())
        } catch (error: IOException) {
            assumeNoException(error)
        } catch (error: UnsupportedOperationException) {
            assumeNoException(error)
        }

        assertTrue(LocalFiles.recursiveDelete(directory))
        assertEquals("contents", original.readText())
    }
}

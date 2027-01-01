package com.github.adhamkhwaldeh.androidFiles.managers

import android.net.Uri
import com.github.adhamkhwaldeh.androidFiles.models.AndroidFile
import com.github.adhamkhwaldeh.androidFiles.models.DirectoryState
import com.github.adhamkhwaldeh.androidFiles.models.FileChangeSet
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito.mock
import java.io.IOException

class FileObservationTest {
    private fun file(name: String) = AndroidFile(mock(Uri::class.java), name, false, 1, 1)

    @Test fun groupsUpdatesByUri() {
        val a = file("a")
        val b = file("b")
        val c = file("c")
        val edited = a.copy(sizeBytes = 2)
        assertEquals(FileChangeSet(listOf(c), listOf(edited), listOf(b)),
            fileChanges(listOf(a, b), listOf(edited, c)))
    }

    @Test fun failuresKeepBaselineAndDeniedAccessClearsIt() = runTest {
        val a = file("a")
        var count = 0
        val signals = flow {
            emit(Unit)
            kotlinx.coroutines.delay(500)
            emit(Unit)
        }
        val states = directoryStates(signals, StandardTestDispatcher(testScheduler)) {
            when (++count) {
                1 -> listOf(a)
                2 -> throw IOException()
                3 -> emptyList()
                4 -> throw SecurityException()
                else -> listOf(a)
            }
        }.take(5).toList()
        assertNull((states[0] as DirectoryState.Success).changes)
        assertTrue(states[1] is DirectoryState.Error)
        assertEquals(listOf(a), (states[2] as DirectoryState.Success).changes?.deleted)
        assertEquals(DirectoryState.PermissionDenied, states[3])
        assertNull((states[4] as DirectoryState.Success).changes)
    }
}

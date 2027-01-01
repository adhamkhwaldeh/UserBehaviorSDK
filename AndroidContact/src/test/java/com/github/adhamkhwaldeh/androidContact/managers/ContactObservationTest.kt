package com.github.adhamkhwaldeh.androidContact.managers

import com.github.adhamkhwaldeh.androidContact.models.AndroidContact
import com.github.adhamkhwaldeh.androidContact.models.ContactChangeSet
import com.github.adhamkhwaldeh.androidContact.models.ContactState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ContactObservationTest {
    private val a = AndroidContact(1, "a", "Anne", emptyList(), emptyList())
    private val b = a.copy(id = 2, lookupKey = "b", displayName = "Ben")

    @Test fun diffUsesSuccessfulSnapshotsOnly() = runTest {
        val edited = a.copy(displayName = "Anna", phoneNumbers = listOf("123"))
        val changes = flowOf(
            ContactState.Success(listOf(a)),
            ContactState.Error(IOException()),
            ContactState.Success(listOf(edited, b)),
            ContactState.Success(listOf(b, edited)),
            ContactState.Success(emptyList()),
            ContactState.PermissionDenied,
            ContactState.Success(listOf(a)),
        ).changes().toList()
        assertEquals(listOf(
            ContactChangeSet(listOf(b), listOf(edited), emptyList()),
            ContactChangeSet(emptyList(), emptyList(), listOf(b, edited)),
        ), changes)
    }

    @Test fun collectorsShareRegistrationAndRecoverAfterDenial() = runTest {
        var granted = true
        var registrations = 0
        var reads = 0
        val signals = flow {
            registrations++
            try {
                emit(true)
                awaitCancellation()
            } finally {
                registrations--
            }
        }
        val states = contactStates({ granted }, signals) {
            reads++
            listOf(a)
        }.sharedSnapshots(backgroundScope)
        val results = mutableListOf<ContactState>()
        val first = backgroundScope.launch { states.toList(results) }
        val second = backgroundScope.launch { states.changes().collect() }
        runCurrent()
        assertEquals(1, registrations)
        assertEquals(1, reads)
        granted = false
        advanceTimeBy(2001)
        assertEquals(ContactState.PermissionDenied, results.last())
        assertEquals(0, registrations)
        granted = true
        advanceTimeBy(2001)
        assertEquals(ContactState.Success(listOf(a)), results.last())
        first.cancel()
        runCurrent()
        assertEquals(1, registrations)
        second.cancel()
        runCurrent()
        assertEquals(0, registrations)
        assertEquals(emptyList<ContactState>(), states.replayCache)
    }
}

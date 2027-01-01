package com.github.adhamkhwaldeh.androidApplications.managers

import android.content.Intent
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationChange
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationsState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ApplicationObservationTest {
    @Test fun replacementIsReportedOnce() {
        val actions = listOf(Intent.ACTION_PACKAGE_REMOVED, Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REPLACED)
        assertEquals(listOf(ApplicationChange("app", Intent.ACTION_PACKAGE_REPLACED)),
            actions.mapNotNull { packageChange("app", it, true) })
        for (action in actions + Intent.ACTION_PACKAGE_CHANGED) {
            assertEquals(ApplicationChange("app", action), packageChange("app", action, false))
        }
        assertNull(packageChange(null, Intent.ACTION_PACKAGE_CHANGED, false))
        assertNull(packageChange("app", "unexpected", false))
    }

    @Test fun sharesReceiverWithoutReplayingOldEvents() = runTest {
        val events = MutableSharedFlow<ApplicationChange?>()
        var reads = 0
        val observation = ApplicationObservation(events, { reads++; emptyList() }, backgroundScope)
        val states = mutableListOf<ApplicationsState>()
        val changes = mutableListOf<ApplicationChange>()
        val screen = backgroundScope.launch { observation.states.toList(states) }
        val listener = backgroundScope.launch { observation.changes.toList(changes) }
        advanceTimeBy(200)
        assertEquals(1, events.subscriptionCount.value)
        assertEquals(1, reads)
        val event = ApplicationChange("app", Intent.ACTION_PACKAGE_ADDED)
        events.emit(event)
        events.emit(event.copy(action = Intent.ACTION_PACKAGE_CHANGED))
        advanceTimeBy(200)
        assertEquals(2, reads)
        assertEquals(2, changes.size)
        listener.cancel()
        val late = backgroundScope.launch { observation.changes.toList(changes) }
        runCurrent()
        assertEquals(2, changes.size)
        screen.cancel()
        late.cancel()
        runCurrent()
        assertEquals(0, events.subscriptionCount.value)
    }
}

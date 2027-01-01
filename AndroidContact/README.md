# AndroidContact

Use `observeContacts()` for a live contact list and `observeContactChanges()` for
additions, edits and deletions. Collect both on the same manager to share one
Android content observer and one provider read per refresh.

## Setup

Add `implementation(project(":AndroidContact"))` to the app's Gradle dependencies.
Declare the permission in the host app's manifest and request it at runtime.

```xml
<uses-permission android:name="android.permission.READ_CONTACTS" />
```

Reuse the SDK manager or create a standalone manager with a custom debounce interval.

```kotlin
import com.github.adhamkhwaldeh.androidContact.getContactManager
import com.github.adhamkhwaldeh.androidContact.managers.IContactManager

val manager = sdk.getContactManager() // Default quiet period is 500 ms.
// Standalone alternative
// val manager = IContactManager.create(context, debounceMillis = 300L)
```

## Observe a screen in a Fragment

In `onViewCreated`, collect each flow in its own coroutine. Replace the UI
functions below with your screen's handlers. Omit the second launch if the
screen only needs the latest list.

```kotlin
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.github.adhamkhwaldeh.androidContact.models.ContactState
import kotlinx.coroutines.launch

viewLifecycleOwner.lifecycleScope.launch {
    viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
        launch {
            manager.observeContacts().collect { state ->
                when (state) {
                    is ContactState.Success -> renderContacts(state.contacts)
                    ContactState.PermissionDenied -> hideContacts()
                    is ContactState.Error -> showReadError(state.exception)
                }
            }
        }
        launch {
            manager.observeContactChanges().collect { changes ->
                showChangeCounts(
                    changes.added.size,
                    changes.updated.size,
                    changes.deleted.size,
                )
            }
        }
    }
}
```

The first collector starts observation. The last cancellation releases the
observer and clears the replayed state. No manual start or stop call is needed.
Provider reads run on the IO dispatcher. While collected, the manager checks
permission every two seconds and retries failed reads after five seconds.

## Keep a local database in sync

Use `observeContacts()` as the source for reconciliation. On each successful
snapshot, upsert provider fields and remove missing provider IDs in one transaction.
Preserve app-owned fields such as favourites. A successful empty list means no
contacts are visible to the app. A failed read must never trigger deletion.
On permission denial, hide cached contacts from all lists and search results.

Each changes collector uses its first successful snapshot as a baseline. It
emits no initial additions. Denial resets that baseline and a read error preserves
it. Changes made while collection was stopped are reflected in the next snapshot.
The changes flow alone cannot reconstruct missed events.

Changes are grouped by contact ID. Updated entries contain the latest values,
and deleted entries contain the previous values. A reassigned ID appears as a
deletion and an addition. Rapid edits can collapse into one net change.
Only changes visible in the returned contact fields can be detected.

For a one-time read, call `manager.loadContacts()` on a background thread.
Handle `SecurityException` for denied access and `IOException` for missing cursors.

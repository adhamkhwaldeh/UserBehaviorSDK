# Observe installed applications

Add `implementation(project(":AndroidApplications"))` to the consuming module.
Use `observeApplications()` for a searchable list or `observeApplicationChanges()`
to update one package at a time. Both flows use the same receiver on a manager.

Use the manager from `sdk.getApplicationsManager()` or create one with
`IApplicationsManager.create(context)`. Reuse it across collectors. The first
collector registers the package receiver and the last cancellation unregisters it.
No receiver declaration or manual manager start is required.

## Replace ApplicationsReceiver

Collect the live events in a scope owned by your screen or overlay service.
The handler below replaces the old listener. Cancel the job when the owner stops.

```kotlin
import com.github.adhamkhwaldeh.androidApplications.getApplicationsManager
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

val apps = sdk.getApplicationsManager()
val job = scope.launch {
    apps.observeApplicationChanges()
        .catch { showObservationError(it) }
        .collect { change -> onPackageChanged(change.packageName, change.action) }
}
```

Each event carries the original Android action for added, removed, changed or
replaced packages. During an upgrade, the SDK ignores intermediate additions
and removals marked with `EXTRA_REPLACING`. New subscribers get future events only.
If registration fails, the event collector receives the exception and ends.

| Android action | Suggested cache update |
| --- | --- |
| `ACTION_PACKAGE_ADDED` | Load and insert the visible package. |
| `ACTION_PACKAGE_CHANGED` | Refresh metadata and check whether the app is still enabled. |
| `ACTION_PACKAGE_REPLACED` | Refresh the existing row and preserve favourites. |
| `ACTION_PACKAGE_REMOVED` | Remove the package from the visible list. |

## Keep a list current

Use the snapshot flow for initial loading and reconciliation after returning to
the screen. Android package visibility rules still apply. The SDK reads on an IO
dispatcher and groups bursts of notifications over 150 ms.

```kotlin
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationsState

scope.launch {
    apps.observeApplications().collect { state ->
        when (state) {
            is ApplicationsState.Success -> renderApps(state.applications)
            is ApplicationsState.Error -> showObservationError(state.exception)
        }
    }
}
```

The snapshot flow retries failures after five seconds. Keep cached rows on a
failed read. For screens, collect inside `repeatOnLifecycle(STARTED)` so returning
to the screen can refresh changes missed while nobody was observing.

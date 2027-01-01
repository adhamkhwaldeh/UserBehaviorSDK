# Observe files and directories

Add `implementation(project(":AndroidFiles"))` to the consuming module.

| Input | Call | Scope |
| --- | --- | --- |
| No folder selected | `observeFileChanges()` | MediaStore notifications across volumes |
| Local `File` | `observeDirectory(folder)` | Direct children, including non-media entries |
| Picker `Uri` | `observeDirectory(treeUri)` | Direct children exposed by the document provider |

Reuse `sdk.getFileManager()` or `IFileManager.create(context)`. Collect in a
lifecycle-aware scope or cancel the collection job when an overlay service stops.
The SDK manages observer registration and cleanup.

## Replace FilesReceiver

```kotlin
import com.github.adhamkhwaldeh.androidFiles.getFileManager
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

val files = sdk.getFileManager()
val job = scope.launch {
    files.observeFileChanges()
        .catch { showObservationError(it) }
        .collect { uri -> onFilesChanged(uri) }
}
```

This shared flow watches the MediaStore authority across volumes and collections.
It emits live invalidations only. A null URI means Android omitted the location.
Refresh the relevant catalog even when the URI is null. Android may batch events,
and MediaStore does not cover every filesystem change. Perform an initial refresh
when opening a screen. Registration errors including permission denial end the
event collector. Collect again after restoring access.

## Watch one directory

Pass a local `File` or a granted document tree or nested document `Uri`.
The SDK reads immediate children on an IO dispatcher after a 250 ms quiet period.

```kotlin
import com.github.adhamkhwaldeh.androidFiles.models.DirectoryState

scope.launch {
    files.observeDirectory(directory).collect { state ->
        when (state) {
            is DirectoryState.Success -> {
                renderFiles(state.files)
                state.changes?.let { delta ->
                    onDirectoryChanged(delta.added, delta.updated, delta.deleted)
                }
            }
            DirectoryState.PermissionDenied -> hideFiles()
            is DirectoryState.Error -> showObservationError(state.exception)
        }
    }
}
```

Each directory collector owns one watcher and its own baseline. The first
successful listing has a null delta. Subsequent listings compare URI and file
metadata. A rename that changes the URI produces a deletion and an addition.
Identical metadata cannot reveal a content-only edit. Failed reads preserve
the baseline. Security exceptions clear it. Both retry after five seconds.

For a persistent index, reconcile `state.files` on the first successful read.
Apply later changes in one transaction scoped to that folder. Never interpret
a failed listing as an empty folder. Keep search and visibility filters separate
from deletion detection so filtering an entry does not remove its cached row.

Local directories use Android FileObserver. Document trees rely on the provider
notifying its children URI. Some providers omit notifications. Recollect to
force a fresh listing. No observation API grants storage access.

For the contacts part of ProviderReceiver, use the existing
[AndroidContact flows](../AndroidContact/README.md).

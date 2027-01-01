package com.github.adhamkhwaldeh.androidContact.managers

import android.content.ContentResolver
import android.database.ContentObserver
import android.provider.ContactsContract
import com.github.adhamkhwaldeh.androidContact.models.AndroidContact
import com.github.adhamkhwaldeh.androidContact.models.ContactChangeSet
import com.github.adhamkhwaldeh.androidContact.models.ContactState
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*

@OptIn(FlowPreview::class)
internal fun observeProvider(
    resolver: ContentResolver,
    debounceMillis: Long,
    permitted: () -> Boolean,
    read: () -> List<AndroidContact>,
): Flow<ContactState> {
    val signals = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(false)
            }
        }
        resolver.registerContentObserver(ContactsContract.AUTHORITY_URI, true, observer)
        trySend(true)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate().debounce { initial -> if (initial) 0L else debounceMillis }

    return contactStates(permitted, signals, read)
        .sharedSnapshots(CoroutineScope(Dispatchers.IO))
}

internal fun Flow<ContactState>.sharedSnapshots(scope: CoroutineScope) =
    shareIn(scope, SharingStarted.WhileSubscribed(0, 0), replay = 1)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun contactStates(
    permitted: () -> Boolean,
    signals: Flow<Boolean>,
    read: () -> List<AndroidContact>,
): Flow<ContactState> = flow {
    // Permission changes do not necessarily trigger a provider notification.
    while (true) {
        emit(permitted())
        delay(2_000)
    }
}.distinctUntilChanged().flatMapLatest { granted ->
    if (!granted) return@flatMapLatest flowOf<ContactState>(ContactState.PermissionDenied)
    signals.map<Boolean, ContactState> {
        val contacts = read()
        if (permitted()) ContactState.Success(contacts) else ContactState.PermissionDenied
    }.retryWhen { cause, _ ->
        if (cause !is Exception || cause is CancellationException) return@retryWhen false
        emit(if (cause is SecurityException) ContactState.PermissionDenied else ContactState.Error(cause))
        delay(5_000)
        true
    }
}.distinctUntilChanged()

internal fun Flow<ContactState>.changes(): Flow<ContactChangeSet> = flow {
    var previous: Map<Long, AndroidContact>? = null
    collect { state ->
        when (state) {
            ContactState.PermissionDenied -> previous = null
            is ContactState.Error -> Unit
            is ContactState.Success -> {
                val before = previous
                val current = state.contacts.associateBy { it.id }
                previous = current
                if (before == null) return@collect
                // A reassigned provider ID must remove the old row in ID-keyed caches.
                val added = state.contacts.filter { it.id !in before }
                val updated = state.contacts.filter { it.id in before && before[it.id] != it }
                val deleted = before.values.filter { it.id !in current }
                if (added.isNotEmpty() || updated.isNotEmpty() || deleted.isNotEmpty()) {
                    emit(ContactChangeSet(added, updated, deleted))
                }
            }
        }
    }
}

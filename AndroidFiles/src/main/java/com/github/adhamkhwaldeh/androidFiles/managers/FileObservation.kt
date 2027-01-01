package com.github.adhamkhwaldeh.androidFiles.managers

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.FileObserver
import android.provider.MediaStore
import com.github.adhamkhwaldeh.androidFiles.models.AndroidFile
import com.github.adhamkhwaldeh.androidFiles.models.DirectoryState
import com.github.adhamkhwaldeh.androidFiles.models.FileChangeSet
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import java.io.File
import java.io.IOException

internal fun providerSignals(resolver: ContentResolver, root: Uri, initial: Boolean = true) =
    callbackFlow<Uri?> {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { trySend(null) }
            override fun onChange(selfChange: Boolean, uri: Uri?) { trySend(uri) }
        }
        resolver.registerContentObserver(root, true, observer)
        if (initial) trySend(null)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }

internal fun mediaChanges(resolver: ContentResolver): Flow<Uri?> =
    providerSignals(resolver, Uri.parse("content://${MediaStore.AUTHORITY}"), initial = false)
        .map { Result.success(it) }
        .retryWhen { cause, _ ->
            if (cause !is Exception || cause is CancellationException) return@retryWhen false
            emit(Result.failure(cause))
            delay(5_000)
            true
        }.shareIn(CoroutineScope(Dispatchers.IO), SharingStarted.WhileSubscribed(), replay = 0)
        .map { it.getOrThrow() }

@Suppress("DEPRECATION")
internal fun localSignals(directory: File) = callbackFlow {
    val mask = FileObserver.CREATE or FileObserver.DELETE or FileObserver.CLOSE_WRITE or
        FileObserver.MOVED_FROM or FileObserver.MOVED_TO or FileObserver.ATTRIB or
        FileObserver.MOVE_SELF or FileObserver.DELETE_SELF
    val watcher = object : FileObserver(directory.absolutePath, mask) {
        override fun onEvent(event: Int, path: String?) {
            if (event and (MOVE_SELF or DELETE_SELF) != 0) {
                close(IOException("Directory moved or deleted"))
            } else {
                trySend(Unit)
            }
        }
    }
    watcher.startWatching()
    trySend(Unit)
    awaitClose { watcher.stopWatching() }
}

internal fun fileChanges(before: List<AndroidFile>, after: List<AndroidFile>): FileChangeSet {
    val old = before.associateBy { it.uri }
    val current = after.associateBy { it.uri }
    return FileChangeSet(
        added = after.filter { it.uri !in old },
        updated = after.filter { it.uri in old && old[it.uri] != it },
        deleted = before.filter { it.uri !in current },
    )
}

@OptIn(FlowPreview::class)
internal fun directoryStates(
    signals: Flow<*>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    read: () -> List<AndroidFile>,
): Flow<DirectoryState> =
    flow<DirectoryState> {
        var previous: List<AndroidFile>? = null
        var recovering = false
        signals.conflate().debounce(250).map { read() }
            .map<List<AndroidFile>, DirectoryState?> { files ->
                val before = previous
                if (!recovering && files == before) return@map null
                previous = files
                recovering = false
                DirectoryState.Success(files, before?.let { fileChanges(it, files) })
            }.retryWhen { cause, _ ->
                if (cause !is Exception || cause is CancellationException) return@retryWhen false
                recovering = true
                if (cause is SecurityException) {
                    previous = null
                    emit(DirectoryState.PermissionDenied)
                } else {
                    emit(DirectoryState.Error(cause))
                }
                delay(5_000)
                true
            }.filterNotNull().collect { emit(it) }
    }.flowOn(dispatcher)

package com.github.adhamkhwaldeh.androidApplications.managers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import androidx.core.content.ContextCompat
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationChange
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationsState
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*

internal fun packageChange(name: String?, action: String?, replacing: Boolean): ApplicationChange? {
    if (name.isNullOrBlank()) return null
    when (action) {
        Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REMOVED -> if (replacing) return null
        Intent.ACTION_PACKAGE_CHANGED, Intent.ACTION_PACKAGE_REPLACED -> Unit
        else -> return null
    }
    return ApplicationChange(name, action)
}

// A null signal after registration closes the gap between subscribing and the initial query.
internal fun packageSignals(context: Context): Flow<ApplicationChange?> = callbackFlow<ApplicationChange?> {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            packageChange(
                intent.data?.schemeSpecificPart, intent.action,
                intent.getBooleanExtra(Intent.EXTRA_REPLACING, false),
            )?.let { trySend(it) }
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_PACKAGE_ADDED)
        addAction(Intent.ACTION_PACKAGE_REMOVED)
        addAction(Intent.ACTION_PACKAGE_CHANGED)
        addAction(Intent.ACTION_PACKAGE_REPLACED)
        addDataScheme("package")
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(null)
    awaitClose { context.unregisterReceiver(receiver) }
}.buffer(Channel.UNLIMITED)

@OptIn(FlowPreview::class)
internal class ApplicationObservation(
    source: Flow<ApplicationChange?>,
    read: () -> List<ApplicationInfo>,
    scope: CoroutineScope = CoroutineScope(Dispatchers.IO),
) {
    private val signals = source.map { Result.success(it) }
        .retryWhen { cause, _ ->
            if (cause !is Exception || cause is CancellationException) return@retryWhen false
            emit(Result.failure(cause))
            delay(5_000)
            true
        }.shareIn(scope, SharingStarted.WhileSubscribed(), replay = 0)

    val changes = signals.mapNotNull { it.getOrThrow() }

    val states = signals.onSubscription { emit(Result.success(null)) }
        .debounce(150)
        .map<Result<ApplicationChange?>, ApplicationsState> {
            it.getOrThrow()
            ApplicationsState.Success(read())
        }.retryWhen { cause, _ ->
            if (cause !is Exception || cause is CancellationException) return@retryWhen false
            emit(ApplicationsState.Error(cause))
            delay(5_000)
            true
        }.shareIn(scope, SharingStarted.WhileSubscribed(0, 0), replay = 1)
}

package com.github.adhamkhwaldeh.androidPermissions.managers

import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.logging.Logger
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManagerImpl
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions

internal abstract class AndroidAccessManager :
    BaseManagerImpl<CallbackListener, ErrorListener, BaseSDKOptions>(
        object : BaseSDKOptions() {},
        AccessLogger,
    ) {
    // Permission and file operations are synchronous and remain available in every lifecycle state.
    @Volatile
    private var started = false

    override fun isStarted(): Boolean = started

    override fun start() {
        started = true
    }

    override fun stop() {
        started = false
    }

    override fun pause() = stop()

    override fun resume() = start()
}

private object AccessLogger : Logger {
    override fun d(tag: String, message: String, config: BaseSDKOptions) = Unit

    override fun e(tag: String, message: String, config: BaseSDKOptions, throwable: Throwable?) = Unit

    override fun w(tag: String, message: String, config: BaseSDKOptions) = Unit

    override fun i(tag: String, message: String, config: BaseSDKOptions) = Unit
}

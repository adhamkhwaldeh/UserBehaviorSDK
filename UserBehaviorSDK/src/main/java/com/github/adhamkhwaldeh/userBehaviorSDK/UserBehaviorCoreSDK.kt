package com.github.adhamkhwaldeh.userBehaviorSDK

import android.app.Activity
import android.app.Application
import android.content.Context
import android.view.View
import com.github.adhamkhwaldeh.commonsdk.exceptions.BaseSDKException
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.configs.ManagerConfigInterface
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.commonsdk.sdks.BaseSDKImpl
import com.github.adhamkhwaldeh.userBehaviorSDK.config.SensorConfig
import com.github.adhamkhwaldeh.userBehaviorSDK.config.TouchConfig
import com.github.adhamkhwaldeh.userBehaviorSDK.listeners.UserBehaviorSDKStatusListener
import com.github.adhamkhwaldeh.userBehaviorSDK.listeners.callbacks.SensorListener
import com.github.adhamkhwaldeh.userBehaviorSDK.listeners.callbacks.TouchListener
import com.github.adhamkhwaldeh.userBehaviorSDK.listeners.errors.SensorErrorListener
import com.github.adhamkhwaldeh.userBehaviorSDK.listeners.errors.TouchErrorListener
import com.github.adhamkhwaldeh.userBehaviorSDK.managers.sensors.ISensorsManager
import com.github.adhamkhwaldeh.userBehaviorSDK.managers.sensors.SensorsManager
import com.github.adhamkhwaldeh.userBehaviorSDK.managers.touchs.ITouchManager
import com.github.adhamkhwaldeh.userBehaviorSDK.managers.touchs.TouchManager
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerAccelerometerSensorKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerActivityKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerApplicationKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerSensorKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerTouchKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.ManagerViewKey
import com.github.adhamkhwaldeh.userBehaviorSDK.models.MotionEventModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorAccuracyChangedModel
import com.github.adhamkhwaldeh.userBehaviorSDK.models.SensorEventModel
import com.github.adhamkhwaldeh.userBehaviorSDK.options.UserBehaviorSDKOptions
import com.github.adhamkhwaldeh.userBehaviorSDK.repositories.HelpersRepository
import java.util.concurrent.CopyOnWriteArrayList

/**
 * User Behavior Core SDK
 *
 * This is the main entry point for the UserBehavior SDK. It provides a facade to access
 * various data collection managers. Use the singleton `getInstance(context)` to get started.
 *
 * Example:
 * val sdk = UserBehaviorCoreSDK.getInstance(applicationContext)
 * val touchManager = sdk.fetchOrCreateActivityTouchManager(myActivity)
 * touchManager.start()

 * Example:
 * val sdk = UserBehaviorCoreSDK.getInstance(applicationContext)
 * sdk.startAll()
 * sdk.addGlobalErrorListener(myErrorListener)
 */

class UserBehaviorCoreSDK private constructor(
    context: Context,
    config: UserBehaviorSDKOptions
) : BaseSDKImpl<UserBehaviorSDKStatusListener, ErrorListener, UserBehaviorSDKOptions>(
    context,
    config
) {

    /**
     * Builder for creating and configuring a `UserBehaviorCoreSDK` instance.
     * @param context The application context.
     */
    class Builder(context: Context) : BaseSDKImpl.Builder<Builder, UserBehaviorSDKStatusListener,
            ErrorListener, UserBehaviorSDKOptions, UserBehaviorCoreSDK>(context) {


        /**
         * Builds and returns a configured instance of the UserBehaviorCoreSDK.
         *
         * @return A new instance of UserBehaviorCoreSDK.
         */
        override fun build(): UserBehaviorCoreSDK {
            val sdkConfig = sdkConfig ?: UserBehaviorSDKOptions.Builder().build()
            val sdk = UserBehaviorCoreSDK(context, sdkConfig)
            // Configure the global logger based on the builder settings.
            if (customLoggers.isNotEmpty()) {
                sdk.updateLoggers(customLoggers)
            }
            return sdk
        }
    }

    private val globalViewsListeners = CopyOnWriteArrayList<TouchListener>()

    private val globalSensorsListeners = CopyOnWriteArrayList<SensorListener>()

    init {
        // Register the default accelerometer for startAll().
        fetchOrCreateSensorManager(ManagerAccelerometerSensorKey)
    }

    //#region SDK-level Actions
    /**
     * Starts all currently active managers.
     */
    fun startAll() {
        behaviorManagers.values.forEach {
            if (!it.isStarted())
                it.start()
        }
    }

    /**
     * Stops all currently active managers.
     */
    fun stopAll() {
        behaviorManagers.values.forEach {
            if (it.isStarted())
                it.stop()
        }
    }

    /**
     * Pauses all currently active managers.
     */
    fun pauseAll() {
        behaviorManagers.values.forEach {
            if (it.isStarted())
                it.pause()
        }
    }

    /**
     * Resumes all currently active managers.
     */
    fun resumeAll() {
        behaviorManagers.values.forEach {
            if (!it.isStarted())
                it.resume()
        }
    }

    //#region GlobalViews actions
    /**
     * Adds a listener that will receive views touch from all managers in the SDK.
     * @param listener The listener to add.
     */
    fun addGlobalViewsListener(listener: TouchListener) {
        globalViewsListeners.addIfAbsent(listener)
    }

    /**
     * Removes a global views listener.
     * @param listener The listener to remove.
     */
    fun removeGlobalViewListener(listener: TouchListener) {
        globalViewsListeners.remove(listener)
    }

    //#endregion

    //#region GlobalSensor actions
    /**
     * Adds a listener that will receive sensors update from all managers in the SDK.
     * @param listener The listener to add.
     */
    fun addGlobalSensorListener(listener: SensorListener) {
        globalSensorsListeners.addIfAbsent(listener)
    }

    /**
     * Removes a global sensors listener.
     * @param listener The listener to remove.
     */
    fun removeGlobalSensorListener(listener: SensorListener) {
        globalSensorsListeners.remove(listener)
    }
    //#endregion

    /**
     * Overrides the current SDK configuration and propagates the common settings
     * to all active managers. This allows for runtime changes to settings like
     * logging and debug modes.
     *
     * @param newConfig The new [UserBehaviorSDKOptions] to apply.
     */
    override fun updateSDKConfig(newConfig: UserBehaviorSDKOptions) {
        super.updateSDKConfig(newConfig)

        logger.i("updateSDKConfig", "SDK config updated. Propagating to all managers.", sdkConfig)

        // Iterate through a copy of the keys to avoid concurrent modification issues
        behaviorManagers.keys.toList().forEach { key ->
            val manager = behaviorManagers[key]
            if (manager != null && manager.canOverride()) {
                manager.updateDefaultConfig(newConfig)
            }
        }

    }

    //#endregion

    //#region Touch Managers
    private fun fetchOrCreateTouchManager(
        managerTouchKey: ManagerTouchKey,
        config: TouchConfig? = null
    ): ITouchManager {

        return getOrCreateManager(managerTouchKey) {
            TouchManager.Builder(
                logger = logger,
                config = config ?: TouchConfig.Builder().fromConfig(sdkConfig).build()
            ).forManagerKey(managerTouchKey)
                .build()
        }.also { manager ->
            if (config != null) {
                manager.updateConfig(config)
            }
            manager.addErrorListener(object : TouchErrorListener {
                override fun onError(error: BaseSDKException) {
                    notifyGlobalErrorListeners(error)
//                globalErrorListeners.forEach { it.onError(error) }
                }
            })
            behaviorManagers[managerTouchKey] = manager
        }

//        val existingManager = behaviorManagers[managerTouchKey]
//        if (existingManager != null) {
//            @Suppress("UNCHECKED_CAST")
//            // This cast is safe because the public-facing methods ensure we only fetch a manager
//            // created by this method, which has a known type.
//            val readManager = existingManager as ITouchManager
//            if (config != null) {
//                readManager.updateConfig(config)
//            }
//            return readManager
//        }
//
//        val manager = TouchManager.Builder(
//            logger = logger,
//            config = config ?: TouchConfig.Builder().fromConfig(sdkConfig).build()
//        ).forManagerKey(managerTouchKey)
//            .build()
        // Add a forwarding listener to pass errors to the global listeners
//        manager.addErrorListener(object : TouchErrorListener {
//            override fun onError(error: BaseSDKException) {
//                notifyGlobalErrorListeners(error)
////                globalErrorListeners.forEach { it.onError(error) }
//            }
//        })
//
//        behaviorManagers[managerTouchKey] = manager
//        return manager
    }


    @JvmOverloads
    fun fetchOrCreateApplicationTouchManager(
        application: Application,
        config: TouchConfig? = null
    ): ITouchManager {
        return fetchOrCreateTouchManager(
            ManagerApplicationKey(application),
            config
        )
    }

    @JvmOverloads
    fun fetchOrCreateActivityTouchManager(
        activity: Activity,
        config: TouchConfig? = null
    ): ITouchManager {
        return fetchOrCreateTouchManager(
            ManagerActivityKey(activity),
            config
        )
    }


    @JvmOverloads
    fun fetchOrCreateViewTouchManager(
        view: View,
        config: TouchConfig? = null
    ): ITouchManager {
        val manager = fetchOrCreateTouchManager(
            ManagerViewKey(view),
            config
        )

        // Add a forwarding listener to pass actions to the global listeners
        manager.addListener(object : TouchListener {
            override fun dispatchTouchEvent(event: MotionEventModel): Boolean {
                globalViewsListeners.forEach { it.dispatchTouchEvent(event) }
                return super.dispatchTouchEvent(event)
            }
        })

        return manager
    }

    //#endregion

    //#region Sensors Manager
    fun fetchOrCreateSensorManager(
        managerSensorKey: ManagerSensorKey,
        config: SensorConfig? = null
    ): ISensorsManager {

        return getOrCreateManager(managerSensorKey) {
            SensorsManager.create(
                context = context,
                helpersRepository = HelpersRepository(),
                sensorType = managerSensorKey.sensorType,
                logger = logger,
                config = config ?: SensorConfig.Builder().fromConfig(sdkConfig).build()
            )
        }.also { manager ->
            if (config != null) {
                manager.updateConfig(config)
            }
            // Add a forwarding listener to pass errors to the global listeners
            manager.addErrorListener(object : SensorErrorListener {
                override fun onError(error: BaseSDKException) {
//                globalErrorListeners.forEach { it.onError(error) }
                    notifyGlobalErrorListeners(error)
                }
            })

            // Add a forwarding listener to pass actions to the global listeners
            manager.addListener(object : SensorListener {

                override fun onSensorChanged(model: SensorEventModel) {
                    globalSensorsListeners.forEach { it.onSensorChanged(model) }
                    return super.onSensorChanged(model)
                }

                override fun onAccuracyChanged(model: SensorAccuracyChangedModel) {
                    globalSensorsListeners.forEach { it.onAccuracyChanged(model) }
                    return super.onAccuracyChanged(model)
                }
            })

            behaviorManagers[managerSensorKey] = manager
        }

//        val existingManager = behaviorManagers[managerSensorKey]
//        if (existingManager != null) {
//            @Suppress("UNCHECKED_CAST")
//            // This cast is safe because the public-facing methods ensure we only fetch a manager
//            // created by this method, which has a known type.
//            val readManager = existingManager as ISensorsManager
//            if (config != null) {
//                readManager.updateConfig(config)
//            }
//            return readManager
//        }
//
//        val manager =
//            SensorsManager.create(
//                context = context,
//                helpersRepository = HelpersRepository(),
//                sensorType = managerSensorKey.sensorType,
//                logger = logger,
//                config = config ?: SensorConfig.Builder().fromConfig(sdkConfig).build()
//            )
//
//        // Add a forwarding listener to pass errors to the global listeners
//        manager.addErrorListener(object : SensorErrorListener {
//            override fun onError(error: BaseSDKException) {
////                globalErrorListeners.forEach { it.onError(error) }
//                notifyGlobalErrorListeners(error)
//            }
//        })
//
//        // Add a forwarding listener to pass actions to the global listeners
//        manager.addListener(object : SensorListener {
//
//            override fun onSensorChanged(model: SensorEventModel) {
//                globalSensorsListeners.forEach { it.onSensorChanged(model) }
//                return super.onSensorChanged(model)
//            }
//
//            override fun onAccuracyChanged(model: SensorAccuracyChangedModel) {
//                globalSensorsListeners.forEach { it.onAccuracyChanged(model) }
//                return super.onAccuracyChanged(model)
//            }
//        })
//
//        behaviorManagers[managerSensorKey] = manager
//        return manager
    }
    //#endregion

}

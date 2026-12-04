package com.github.adhamkhwaldeh.androidPermissions

import com.github.adhamkhwaldeh.androidPermissions.managers.IFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.managers.IPermissionManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK
import java.util.WeakHashMap

private object PermissionManagerKey : ManagerKey

private object FileAccessManagerKey : ManagerKey

private val managersBySdk = WeakHashMap<UserBehaviorCoreSDK, HashMap<ManagerKey, Any>>()

/** Returns the manager for checking Android permissions granted to this app. */
fun UserBehaviorCoreSDK.getPermissionManager(): IPermissionManager =
    getOrCreateManager(PermissionManagerKey, IPermissionManager::class.java) {
        IPermissionManager.create(context)
    }

/** Returns the manager for opening files selected through Android's document picker. */
fun UserBehaviorCoreSDK.getFileAccessManager(): IFileAccessManager =
    getOrCreateManager(FileAccessManagerKey, IFileAccessManager::class.java) {
        IFileAccessManager.create(context)
    }

private fun <T : Any> UserBehaviorCoreSDK.getOrCreateManager(
    key: ManagerKey,
    managerType: Class<T>,
    create: () -> T,
): T = synchronized(managersBySdk) {
    val managers = managersBySdk.getOrPut(this) { HashMap() }
    managerType.cast(managers.getOrPut(key, create))
}

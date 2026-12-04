package com.github.adhamkhwaldeh.androidPermissions

import com.github.adhamkhwaldeh.androidPermissions.managers.IFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.managers.IPermissionManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK

private object PermissionManagerKey : ManagerKey

private object FileAccessManagerKey : ManagerKey

/** Returns the manager for checking Android permissions granted to this app. */
fun UserBehaviorCoreSDK.getPermissionManager(): IPermissionManager =
    getOrCreateManager(PermissionManagerKey) {
        IPermissionManager.create(context)
    }

/** Returns the manager for opening files selected through Android's document picker. */
fun UserBehaviorCoreSDK.getFileAccessManager(): IFileAccessManager =
    getOrCreateManager(FileAccessManagerKey) {
        IFileAccessManager.create(context)
    }

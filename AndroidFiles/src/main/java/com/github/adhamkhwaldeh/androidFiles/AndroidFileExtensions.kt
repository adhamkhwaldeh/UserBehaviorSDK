package com.github.adhamkhwaldeh.androidFiles

import com.github.adhamkhwaldeh.androidFiles.managers.IFileManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK

private object FileManagerKey : ManagerKey

/** Returns the file manager registered with this SDK instance. */
fun UserBehaviorCoreSDK.getFileManager(): IFileManager =
    getOrCreateManager(FileManagerKey) {
        IFileManager.create(context)
    }

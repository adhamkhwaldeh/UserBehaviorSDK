package com.github.adhamkhwaldeh.androidApplications

import com.github.adhamkhwaldeh.androidApplications.managers.IApplicationsManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK

private object ApplicationsManagerKey : ManagerKey

/** Returns the installed-applications manager registered with this SDK instance. */
fun UserBehaviorCoreSDK.getApplicationsManager(): IApplicationsManager =
    getOrCreateManager(ApplicationsManagerKey) {
        IApplicationsManager.create(context)
    }

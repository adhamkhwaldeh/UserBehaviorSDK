package com.github.adhamkhwaldeh.androidContact

import com.github.adhamkhwaldeh.androidContact.managers.IContactManager
import com.github.adhamkhwaldeh.commonsdk.models.ManagerKey
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK

private object ContactManagerKey : ManagerKey

/** Returns the contact manager for this SDK instance. */
fun UserBehaviorCoreSDK.getContactManager(): IContactManager =
    getOrCreateManager(ContactManagerKey) {
        IContactManager.create(context)
    }

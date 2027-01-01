package com.github.adhamkhwaldeh.androidContact.managers

import android.content.Context
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import com.github.adhamkhwaldeh.androidContact.models.AndroidContact
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManager
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions
import java.io.IOException
import com.github.adhamkhwaldeh.androidContact.models.ContactState
import com.github.adhamkhwaldeh.androidContact.models.ContactChangeSet
import kotlinx.coroutines.flow.Flow

/** Reads contacts available to the host app and opens Android apps for contact actions. */
interface IContactManager : BaseManager<CallbackListener, ErrorListener, BaseSDKOptions> {
    /** Current snapshot and subsequent updates. Observation lasts while either flow is collected. */
    fun observeContacts(): Flow<ContactState>

    /** Changes since the first successful read per collector. Denial resets the baseline. */
    fun observeContactChanges(): Flow<ContactChangeSet>

    /** Returns whether the host app currently holds Android's READ_CONTACTS permission. */
    fun hasReadPermission(): Boolean

    /**
     * Reads all contacts visible to the app, sorted by display name. Call on a background thread.
     * @throws SecurityException if the host app lacks read access.
     * @throws IOException if the provider returns no cursor.
     */
    @Throws(SecurityException::class, IOException::class)
    fun loadContacts(): List<AndroidContact>

    /**
     * Opens a contact using its Contacts Provider [lookupKey].
     * Returns false if the key is blank or Android cannot launch a contact viewer.
     */
    fun openContact(lookupKey: String?, sourceBounds: Rect? = null): Boolean

    /**
     * Places a direct call to [phoneNumber]. The host app must declare and request CALL_PHONE.
     * Returns false if the number is blank, permission is missing, or Android cannot launch a dialer.
     */
    fun launchCall(phoneNumber: String?): Boolean

    /**
     * Opens the SMS composer addressed to [phoneNumber].
     * Returns false if the number is blank or Android cannot launch a messaging app.
     */
    fun launchMessaging(phoneNumber: String?): Boolean

    /**
     * Loads a drawable from [photoUri], or returns [fallback] if the URI is absent, inaccessible,
     * or the image cannot be decoded. Call on a background thread.
     */
    fun loadContactPhoto(photoUri: Uri?, fallback: Drawable? = null): Drawable?

    companion object {
        /** Creates a manager with a custom quiet period for provider notifications. */
        @JvmStatic
        fun create(context: Context, debounceMillis: Long): IContactManager =
            ContactManager(context.applicationContext, debounceMillis)

        /** Creates a manager backed by the application's content resolver. */
        @JvmStatic
        fun create(context: Context): IContactManager =
            ContactManager(context.applicationContext)
    }
}

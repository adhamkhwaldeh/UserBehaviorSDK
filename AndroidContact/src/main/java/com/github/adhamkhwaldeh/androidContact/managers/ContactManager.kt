package com.github.adhamkhwaldeh.androidContact.managers

import android.Manifest.permission.CALL_PHONE
import android.Manifest.permission.READ_CONTACTS
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.BaseColumns
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import com.github.adhamkhwaldeh.androidContact.models.AndroidContact
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.logging.Logger
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManagerImpl
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions
import java.io.IOException

internal class ContactManager(private val context: Context, debounceMillis: Long = 500L) :
    BaseManagerImpl<CallbackListener, ErrorListener, BaseSDKOptions>(
        object : BaseSDKOptions() {},
        ContactLogger,
    ), IContactManager {

    init {
        require(debounceMillis >= 0)
    }

    private val snapshots by lazy {
        observeProvider(context.contentResolver, debounceMillis, ::hasReadPermission, ::loadContacts)
    }

    override fun observeContacts() = snapshots

    override fun observeContactChanges() = snapshots.changes()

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

    override fun hasReadPermission(): Boolean =
        context.checkSelfPermission(READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override fun loadContacts(): List<AndroidContact> {
        if (!hasReadPermission()) throw SecurityException("READ_CONTACTS permission is required.")

        val resolver = context.contentResolver
        val contacts = resolver.query(
            Contacts.CONTENT_URI,
            arrayOf(
                BaseColumns._ID,
                Contacts.LOOKUP_KEY,
                Contacts.DISPLAY_NAME_PRIMARY,
                Contacts.PHOTO_THUMBNAIL_URI,
            ),
            null,
            null,
            "${Contacts.SORT_KEY_PRIMARY} ASC, ${BaseColumns._ID} ASC",
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(BaseColumns._ID)
            val lookupColumn = cursor.getColumnIndexOrThrow(Contacts.LOOKUP_KEY)
            val nameColumn = cursor.getColumnIndexOrThrow(Contacts.DISPLAY_NAME_PRIMARY)
            val photoColumn = cursor.getColumnIndexOrThrow(Contacts.PHOTO_THUMBNAIL_URI)
            buildList<AndroidContact> {
                while (cursor.moveToNext()) {
                    add(
                        AndroidContact(
                            id = cursor.getLong(idColumn),
                            lookupKey = cursor.getString(lookupColumn),
                            displayName = cursor.getString(nameColumn),
                            phoneNumbers = emptyList(),
                            emailAddresses = emptyList(),
                            photoThumbnailUri = cursor.getString(photoColumn)?.let(Uri::parse),
                        ),
                    )
                }
            }
        } ?: throw IOException("The contacts provider returned no contacts cursor.")
        if (contacts.isEmpty()) return contacts

        val phoneNumbers = mutableMapOf<Long, MutableSet<String>>()
        val emailAddresses = mutableMapOf<Long, MutableSet<String>>()
        // Phone.NUMBER and Email.ADDRESS both use Data.DATA1.
        val details = resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1),
            "${Data.MIMETYPE} IN (?, ?)",
            arrayOf(Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE),
            BaseColumns._ID,
        ) ?: throw IOException("The contacts provider returned no contact details cursor.")
        details.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(Data.CONTACT_ID)
            val mimeColumn = cursor.getColumnIndexOrThrow(Data.MIMETYPE)
            val valueColumn = cursor.getColumnIndexOrThrow(Data.DATA1)
            while (cursor.moveToNext()) {
                val value = cursor.getString(valueColumn)?.takeIf { it.isNotBlank() } ?: continue
                val valuesByContact = when (cursor.getString(mimeColumn)) {
                    Phone.CONTENT_ITEM_TYPE -> phoneNumbers
                    Email.CONTENT_ITEM_TYPE -> emailAddresses
                    else -> continue
                }
                valuesByContact.getOrPut(cursor.getLong(idColumn)) { linkedSetOf() }.add(value)
            }
        }
        return contacts.map { contact ->
            contact.copy(
                phoneNumbers = phoneNumbers[contact.id]?.toList().orEmpty(),
                emailAddresses = emailAddresses[contact.id]?.toList().orEmpty(),
            )
        }
    }

    override fun openContact(lookupKey: String?, sourceBounds: Rect?): Boolean {
        if (lookupKey.isNullOrBlank()) return false
        val uri = Uri.withAppendedPath(Contacts.CONTENT_LOOKUP_URI, lookupKey)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            this.sourceBounds = sourceBounds
        }
        return launchActivity(intent)
    }

    override fun launchCall(phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank() ||
            context.checkSelfPermission(CALL_PHONE) != PackageManager.PERMISSION_GRANTED
        ) return false
        return launchActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", phoneNumber, null)))
    }

    override fun launchMessaging(phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank()) return false
        return launchActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", phoneNumber, null)))
    }

    override fun loadContactPhoto(photoUri: Uri?, fallback: Drawable?): Drawable? {
        if (photoUri == null) return fallback
        return try {
            context.contentResolver.openInputStream(photoUri)?.use { stream ->
                Drawable.createFromStream(stream, null)
            } ?: fallback
        } catch (_: IOException) {
            fallback
        } catch (_: SecurityException) {
            fallback
        }
    }

    private fun launchActivity(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private object ContactLogger : Logger {
    override fun d(tag: String, message: String, config: BaseSDKOptions) = Unit
    override fun e(tag: String, message: String, config: BaseSDKOptions, throwable: Throwable?) = Unit
    override fun w(tag: String, message: String, config: BaseSDKOptions) = Unit
    override fun i(tag: String, message: String, config: BaseSDKOptions) = Unit
}

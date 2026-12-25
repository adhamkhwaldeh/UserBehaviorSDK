package com.github.adhamkhwaldeh.androidPermissions.models

import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules
import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules.Kind

/** An Android permission or access restriction. Combine stable [flag] values with bitwise OR. */
sealed class AndroidPermission(val flag: Long, internal val kind: Kind) {
    /** Shared photos and videos, with read and write permissions on legacy external storage. */
    data object AccessFile : AndroidPermission(1L shl 0, Kind.AccessFile)

    /** Read access to shared photos. */
    data object AccessPhotos : AndroidPermission(1L shl 1, Kind.AccessPhotos)

    /** Read access to shared videos. */
    data object AccessVideos : AndroidPermission(1L shl 2, Kind.AccessVideos)

    /** Read access to the user's selected photos and videos on Android 14 and higher. */
    data object AccessSelectedMedia : AndroidPermission(1L shl 3, Kind.AccessSelectedMedia)

    /** Read access to shared audio files. */
    data object AccessAudio : AndroidPermission(1L shl 4, Kind.AccessAudio)

    /** Direct writes to the device's contacts provider where `WRITE_CONTACTS` grants access. */
    data object WriteContacts : AndroidPermission(1L shl 5, Kind.WriteContacts)

    /** Places calls directly through `ACTION_CALL`. */
    data object CallPhone : AndroidPermission(1L shl 6, Kind.CallPhone)

    /** Direct access to the device's camera. */
    data object Camera : AndroidPermission(1L shl 7, Kind.Camera)

    /** Special access to draw on top of other apps, granted through Android Settings. */
    data object DrawOverlays : AndroidPermission(1L shl 8, Kind.DrawOverlays)

    /** Read access to the device's contacts provider. */
    data object ReadContacts : AndroidPermission(1L shl 9, Kind.ReadContacts)

    /** Approximate foreground location access, also granted when the user allows precise location. */
    data object AccessLocation : AndroidPermission(1L shl 10, Kind.AccessLocation)

    /** Precise foreground location access. Android can grant only [AccessLocation] after a request. */
    data object AccessPreciseLocation : AndroidPermission(1L shl 11, Kind.AccessPreciseLocation)

    /** Read access to phone state through an Android runtime permission. */
    data object ReadPhoneState : AndroidPermission(1L shl 12, Kind.ReadPhoneState)

    /** Phone-state access granted by Android to eligible system apps. */
    data object ReadPrivilegedPhoneState : AndroidPermission(1L shl 13, Kind.ReadPrivilegedPhoneState)

    /** Android's background service start restriction. Android provides no standard grant screen. */
    data object BackgroundServiceStart : AndroidPermission(1L shl 14, Kind.BackgroundServiceStart)

    /** Runtime permission to post notifications on Android 13 and higher. */
    data object PostNotifications : AndroidPermission(1L shl 15, Kind.PostNotifications)

    /** All files access on Android 11+, shared storage read access on older devices. */
    data object DIRECTORY : AndroidPermission(1L shl 16, Kind.DIRECTORY)

    internal fun resolveNames(
        sdkInt: Int,
        targetSdk: Int,
        usesLegacyStorage: Boolean,
    ): List<String> = PermissionRules.resolve(kind, sdkInt, targetSdk, usesLegacyStorage)

    companion object {
        private val permissions: List<AndroidPermission>
            get() = listOf(
                AccessFile, AccessPhotos, AccessVideos, AccessSelectedMedia, AccessAudio,
                WriteContacts, CallPhone, Camera, DrawOverlays, ReadContacts,
                AccessLocation, AccessPreciseLocation, ReadPhoneState, ReadPrivilegedPhoneState,
                BackgroundServiceStart, PostNotifications, DIRECTORY,
            )

        /** Returns the permissions in [mask]. An empty mask selects no permissions. */
        @Throws(IllegalArgumentException::class)
        fun fromMask(mask: Long): List<AndroidPermission> {
            val selected = permissions.filter { mask and it.flag != 0L }
            require(selected.fold(0L) { combined, permission -> combined or permission.flag } == mask) {
                "Unknown Android permission flags in mask: $mask"
            }
            return selected
        }
    }
}

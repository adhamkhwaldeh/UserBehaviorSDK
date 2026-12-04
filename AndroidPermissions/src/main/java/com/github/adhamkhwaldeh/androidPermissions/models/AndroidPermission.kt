package com.github.adhamkhwaldeh.androidPermissions.models

import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules
import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules.Kind

/** A permission supported by the SDK. Combine stable [flag] values with bitwise OR. */
sealed class AndroidPermission(val flag: Long, internal val kind: Kind) {
    /** Shared photos and videos, with read and write permissions on legacy external storage. */
    data object AccessFile : AndroidPermission(1L shl 0, Kind.AccessFile)

    /** Read access to shared photos. */
    data object AccessPhotos : AndroidPermission(1L shl 1, Kind.AccessPhotos)

    /** Read access to shared videos. */
    data object AccessVideos : AndroidPermission(1L shl 2, Kind.AccessVideos)

    /** Read access to the user's selected photos and videos on Android 14 and higher. */
    data object AccessSelectedMedia : AndroidPermission(1L shl 3, Kind.AccessSelectedMedia)

    internal fun resolveNames(
        sdkInt: Int,
        targetSdk: Int,
        usesLegacyStorage: Boolean,
    ): List<String> = PermissionRules.resolve(kind, sdkInt, targetSdk, usesLegacyStorage)

    companion object {
        private val permissions: List<AndroidPermission>
            get() = listOf(AccessFile, AccessPhotos, AccessVideos, AccessSelectedMedia)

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

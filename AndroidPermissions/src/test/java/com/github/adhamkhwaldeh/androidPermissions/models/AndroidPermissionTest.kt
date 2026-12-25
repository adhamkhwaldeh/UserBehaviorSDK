package com.github.adhamkhwaldeh.androidPermissions.models

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.CALL_PHONE
import android.Manifest.permission.CAMERA
import android.Manifest.permission.MANAGE_EXTERNAL_STORAGE
import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.READ_CONTACTS
import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_AUDIO
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.READ_PHONE_STATE
import android.Manifest.permission.SYSTEM_ALERT_WINDOW
import android.Manifest.permission.WRITE_CONTACTS
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import com.github.adhamkhwaldeh.androidPermissions.exceptions.MissingManifestPermissionsException
import com.github.adhamkhwaldeh.androidPermissions.managers.AndroidAccessManager
import com.github.adhamkhwaldeh.androidPermissions.managers.IPermissionManager
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.AccessAudio
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.AccessFile
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.AccessPhotos
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.AccessSelectedMedia
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission.AccessVideos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidPermissionTest {
    @Test
    fun directoryUsesSettingsStartingOnAndroid11() {
        val directory = AndroidPermission.DIRECTORY
        assertEquals(listOf(directory), AndroidPermission.fromMask(1L shl 16))
        val legacy = permissionManager(29, declared = setOf(READ_EXTERNAL_STORAGE))
        assertTrue(legacy.requestPermission(directory) {
            assertEquals(listOf(READ_EXTERNAL_STORAGE), it.toList())
        })
        val modern = permissionManager(30, granted = setOf(MANAGE_EXTERNAL_STORAGE))
        assertTrue(modern.hasPermission(directory))
        assertFalse(permissionManager(34, granted = setOf(READ_EXTERNAL_STORAGE)).hasPermission(directory))
        assertThrows(IllegalArgumentException::class.java) {
            modern.requestPermission(directory) { error("Unexpected runtime request") }
        }
    }

    @Test
    fun overlaysCanBeCheckedWithOtherPermissionsAndRequireSettingsToGrant() {
        val overlay = AndroidPermission.DrawOverlays
        val camera = AndroidPermission.Camera
        val permissions = AndroidPermission.fromMask(camera.flag or overlay.flag)
        val manager = permissionManager(34, declared = setOf(SYSTEM_ALERT_WINDOW, CAMERA), granted = setOf(SYSTEM_ALERT_WINDOW))

        assertEquals(listOf(camera, overlay), permissions)
        assertEquals(listOf(SYSTEM_ALERT_WINDOW), manager.getPermissionNames(overlay))
        assertEquals(listOf(camera to false, overlay to true), manager.hasPermissions(permissions))
        assertTrue(manager.canDrawOverlays())
        assertThrows(IllegalArgumentException::class.java) {
            manager.requestPermissions(permissions) { error("Unexpected runtime permission launch") }
        }
    }

    @Test
    fun contactsPhoneAndCameraResolveAndRequestTheirOwnPermissions() {
        val mask = (1L shl 5) or (1L shl 6) or (1L shl 7) or (1L shl 9)
        val permissions = AndroidPermission.fromMask(mask)
        val names = listOf(WRITE_CONTACTS, CALL_PHONE, CAMERA, READ_CONTACTS)
        assertEquals(
            listOf(
                AndroidPermission.WriteContacts,
                AndroidPermission.CallPhone,
                AndroidPermission.Camera,
                AndroidPermission.ReadContacts,
            ),
            permissions,
        )

        for (sdkInt in listOf(24, 36)) {
            val manager = permissionManager(sdkInt, declared = names.toSet(), granted = setOf(CAMERA, READ_CONTACTS))
            assertEquals(permissions.zip(names.map { listOf(it) }), manager.getPermissionNames(permissions))
            assertEquals(permissions.zip(listOf(false, false, true, true)), manager.hasPermissions(permissions))
            assertTrue(manager.requestPermissions(permissions) { assertEquals(names, it.toList()) })
        }
    }

    @Test
    fun phoneStatePermissionsUseDifferentGrantsAndOnlyReadPhoneStateCanBeRequested() {
        val phone = AndroidPermission.ReadPhoneState
        val privileged = AndroidPermission.ReadPrivilegedPhoneState
        val permissions = AndroidPermission.fromMask((1L shl 12) or (1L shl 13))
        val privilegedName = "android.permission.READ_PRIVILEGED_PHONE_STATE"
        val names = setOf(READ_PHONE_STATE, privilegedName)
        val manager = permissionManager(36, declared = names, granted = setOf(privilegedName))

        assertEquals(listOf(phone, privileged), permissions)
        assertEquals(listOf(phone to listOf(READ_PHONE_STATE), privileged to listOf(privilegedName)),
            manager.getPermissionNames(permissions))
        assertEquals(listOf(phone to false, privileged to true), manager.hasPermissions(permissions))
        assertTrue(manager.requestPermission(phone) { assertEquals(listOf(READ_PHONE_STATE), it.toList()) })
        assertThrows(IllegalArgumentException::class.java) {
            manager.requestPermissions(permissions) { error("Unexpected permission request") }
        }
    }

    @Test
    fun locationRequestsAndChecksRespectTheUsersAccuracyChoice() {
        val approximate = AndroidPermission.AccessLocation
        val precise = AndroidPermission.AccessPreciseLocation
        val permissions = AndroidPermission.fromMask((1L shl 10) or (1L shl 11))
        val approximateNames = listOf(ACCESS_COARSE_LOCATION)
        val preciseNames = listOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        val approximateManager = permissionManager(31, declared = setOf(ACCESS_COARSE_LOCATION), granted = setOf(ACCESS_COARSE_LOCATION))
        val preciseManager = permissionManager(31, granted = preciseNames.toSet())
        val legacyManager = permissionManager(30, granted = setOf(ACCESS_FINE_LOCATION))
        val deniedManager = permissionManager(31, declared = preciseNames.toSet())

        assertEquals(listOf(approximate, precise), permissions)
        assertEquals(
            listOf(approximate to approximateNames, precise to preciseNames),
            preciseManager.getPermissionNames(permissions),
        )
        assertEquals(listOf(approximate to true, precise to false), approximateManager.hasPermissions(permissions))
        assertEquals(listOf(approximate to true, precise to true), preciseManager.hasPermissions(permissions))
        assertEquals(listOf(approximate to true, precise to true), legacyManager.hasPermissions(permissions))
        assertEquals(listOf(approximate to false, precise to false), deniedManager.hasPermissions(permissions))
        assertTrue(approximateManager.requestPermission(approximate) { assertEquals(approximateNames, it.toList()) })
        assertTrue(deniedManager.requestPermission(precise) { assertEquals(preciseNames, it.toList()) })
        assertTrue(deniedManager.requestPermissions(permissions) { assertEquals(preciseNames, it.toList()) })
        val error = assertThrows(MissingManifestPermissionsException::class.java) {
            approximateManager.requestPermission(precise) { error("Unexpected permission request") }
        }
        assertEquals(listOf(ACCESS_FINE_LOCATION), error.missingPermissions)
    }

    @Test
    fun accessFileUsesLegacyReadAndWriteOnlyWhenApplicable() {
        val legacyReadWrite = listOf(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE)
        assertEquals(legacyReadWrite, AccessFile.resolveNames(24, 36, false))
        assertEquals(legacyReadWrite, AccessFile.resolveNames(28, 36, false))
        assertEquals(legacyReadWrite, AccessFile.resolveNames(29, 29, true))
        assertEquals(listOf(READ_EXTERNAL_STORAGE), AccessFile.resolveNames(29, 36, false))
        assertEquals(listOf(READ_EXTERNAL_STORAGE), AccessFile.resolveNames(32, 36, false))
        assertEquals(listOf(READ_EXTERNAL_STORAGE), AccessFile.resolveNames(33, 32, false))
        assertEquals(listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO), AccessFile.resolveNames(33, 33, false))
    }

    @Test
    fun audioUsesGranularPermissionOnlyOnSupportedDevicesAndTargets() {
        assertEquals(listOf(READ_EXTERNAL_STORAGE), AccessAudio.resolveNames(32, 36, false))
        assertEquals(listOf(READ_EXTERNAL_STORAGE), AccessAudio.resolveNames(34, 32, false))
        assertEquals(listOf(READ_MEDIA_AUDIO), AccessAudio.resolveNames(33, 33, false))
        assertEquals(listOf(READ_MEDIA_AUDIO), AccessAudio.resolveNames(36, 36, false))
        assertEquals(listOf(AccessAudio), AndroidPermission.fromMask(AccessAudio.flag))
    }

    @Test
    fun selectedMediaHasItsOwnPermissionAndFlag() {
        assertEquals(emptyList<String>(), AccessSelectedMedia.resolveNames(33, 34, false))
        assertEquals(emptyList<String>(), AccessSelectedMedia.resolveNames(34, 32, false))
        assertEquals(
            listOf(READ_MEDIA_VISUAL_USER_SELECTED),
            AccessSelectedMedia.resolveNames(34, 33, false),
        )
        val permissions = listOf(AccessFile, AccessPhotos, AccessVideos, AccessSelectedMedia)
        permissions.forEach { permission ->
            assertEquals(listOf(permission), AndroidPermission.fromMask(permission.flag))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AndroidPermission.fromMask(AccessFile.flag or (1L shl 20))
        }
    }

    @Test
    fun permissionListsReturnNamesAndGrantStatusForEachInput() {
        val manager = permissionManager(32, granted = setOf(READ_EXTERNAL_STORAGE))
        val visualMedia = listOf(AccessPhotos, AccessSelectedMedia, AccessVideos, AccessPhotos)
        assertEquals(
            listOf(
                AccessPhotos to listOf(READ_EXTERNAL_STORAGE),
                AccessSelectedMedia to emptyList<String>(),
                AccessVideos to listOf(READ_EXTERNAL_STORAGE),
                AccessPhotos to listOf(READ_EXTERNAL_STORAGE),
            ),
            manager.getPermissionNames(visualMedia),
        )
        assertEquals(
            listOf(
                AccessPhotos to true,
                AccessSelectedMedia to false,
                AccessVideos to true,
                AccessPhotos to true,
            ),
            manager.hasPermissions(visualMedia),
        )
        assertFalse(manager.hasPermission(AccessSelectedMedia))
        assertTrue(manager.getPermissionNames(emptyList()).isEmpty())
        assertTrue(manager.hasPermissions(emptyList()).isEmpty())
        assertTrue(manager.hasAllPermissions(listOf(AccessPhotos, AccessVideos)))
        assertFalse(manager.hasAllPermissions(visualMedia))
        assertTrue(manager.hasAllPermissions(emptyList()))
    }

    @Test
    fun checksAllPermissionNames() {
        val manager = permissionManager(34, granted = setOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO))

        assertTrue(manager.hasAllPermissions(listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)))
        assertFalse(manager.hasAllPermissions(listOf(READ_MEDIA_IMAGES, READ_MEDIA_AUDIO)))
        assertTrue(manager.hasAllPermissions(emptyList<String>()))
    }

    @Test
    fun requestsLaunchOneBatchOfDistinctSupportedNames() {
        val manager = permissionManager(
            34,
            declared = setOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED, READ_MEDIA_AUDIO),
        )
        val launches = mutableListOf<List<String>>()

        assertTrue(manager.requestPermissions(listOf(AccessFile, AccessPhotos, AccessSelectedMedia)) {
            launches.add(it.toList())
        })
        assertTrue(manager.requestPermission(AccessVideos) { launches.add(it.toList()) })
        assertTrue(manager.requestPermission(AccessAudio) { launches.add(it.toList()) })
        assertFalse(manager.requestPermissions(emptyList()) { launches.add(it.toList()) })
        assertEquals(
            listOf(
                listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
                listOf(READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
                listOf(READ_MEDIA_AUDIO),
            ),
            launches,
        )
    }

    @Test
    fun unsupportedPermissionsDoNotLaunchARequest() {
        val manager = permissionManager(32)
        assertFalse(manager.requestPermission(AccessSelectedMedia) { error("Unexpected permission request") })
    }

    @Test
    fun notificationPermissionIsCheckedAndRequestedStartingOnAndroid13() {
        val permission = AndroidPermission.PostNotifications
        val legacyManager = permissionManager(32, declared = setOf(CAMERA))
        val deniedManager = permissionManager(33, declared = setOf(POST_NOTIFICATIONS))
        val grantedManager = permissionManager(36, granted = setOf(POST_NOTIFICATIONS))

        assertEquals(listOf(permission), AndroidPermission.fromMask(1L shl 15))
        assertTrue(legacyManager.getPermissionNames(permission).isEmpty())
        assertFalse(legacyManager.hasPermission(permission))
        assertFalse(legacyManager.requestPermission(permission) { error("Unexpected permission request") })
        assertTrue(legacyManager.requestPermissions(listOf(permission, AndroidPermission.Camera)) {
            assertEquals(listOf(CAMERA), it.toList())
        })

        assertEquals(listOf(POST_NOTIFICATIONS), permission.resolveNames(33, 32, false))
        assertEquals(listOf(POST_NOTIFICATIONS), deniedManager.getPermissionNames(permission))
        assertFalse(deniedManager.hasPermission(permission))
        assertTrue(deniedManager.requestPermission(permission) { assertEquals(listOf(POST_NOTIFICATIONS), it.toList()) })
        assertTrue(grantedManager.hasPermission(permission))

        val error = assertThrows(MissingManifestPermissionsException::class.java) {
            permissionManager(33).requestPermission(permission) { error("Unexpected permission request") }
        }
        assertEquals(listOf(POST_NOTIFICATIONS), error.missingPermissions)
    }

    @Test
    fun backgroundServiceStartRestrictionDoesNotLaunchAPermissionRequest() {
        val restriction = AndroidPermission.BackgroundServiceStart
        val manager = permissionManager(36, declared = setOf(CAMERA))

        assertEquals(
            listOf(AndroidPermission.Camera, restriction),
            AndroidPermission.fromMask(AndroidPermission.Camera.flag or (1L shl 14)),
        )
        assertTrue(manager.getPermissionNames(restriction).isEmpty())
        assertFalse(manager.hasPermission(restriction))
        assertFalse(manager.requestPermission(restriction) { error("Unexpected permission request") })
        assertTrue(manager.requestPermissions(listOf(restriction, AndroidPermission.Camera)) {
            assertEquals(listOf(CAMERA), it.toList())
        })
    }

    @Test
    fun missingManifestPermissionsPreventTheWholeRequest() {
        val manager = permissionManager(34, declared = setOf(READ_MEDIA_IMAGES))
        val exception = assertThrows(MissingManifestPermissionsException::class.java) {
            manager.requestPermission(AccessFile) { error("Unexpected permission request") }
        }
        assertEquals(listOf(READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED), exception.missingPermissions)
    }

    @Test
    fun requestsValidateOnlyTheNamesNeededByTheCurrentAndroidVersion() {
        val expectedNames = mapOf(
            24 to listOf(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE),
            32 to listOf(READ_EXTERNAL_STORAGE),
            33 to listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO),
            34 to listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
        )
        expectedNames.forEach { (sdkInt, names) ->
            val manager = permissionManager(sdkInt, declared = names.toSet())
            assertTrue(manager.requestPermission(AccessFile) { assertEquals(names, it.toList()) })
        }
    }

    @Test
    fun selectedMediaRequiresAnExplicitMediaTypeOnSupportedVersions() {
        val manager = permissionManager(34, declared = setOf(READ_MEDIA_VISUAL_USER_SELECTED))
        assertThrows(IllegalArgumentException::class.java) {
            manager.requestPermission(AccessSelectedMedia) { error("Unexpected permission request") }
        }
    }

    private fun permissionManager(
        sdkInt: Int,
        declared: Set<String> = emptySet(),
        granted: Set<String> = emptySet(),
    ): IPermissionManager = object : AndroidAccessManager(), IPermissionManager {
        override fun hasPermission(permission: String) = permission in granted

        override fun getDeclaredPermissionNames() = declared

        override fun getPermissionNames(permission: AndroidPermission) =
            permission.resolveNames(sdkInt, 36, false)
    }
}

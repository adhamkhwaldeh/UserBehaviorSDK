package com.github.adhamkhwaldeh.androidPermissions.models

import android.Manifest.permission.READ_EXTERNAL_STORAGE
import android.Manifest.permission.READ_MEDIA_IMAGES
import android.Manifest.permission.READ_MEDIA_VIDEO
import android.Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
import android.Manifest.permission.WRITE_EXTERNAL_STORAGE
import com.github.adhamkhwaldeh.androidPermissions.exceptions.MissingManifestPermissionsException
import com.github.adhamkhwaldeh.androidPermissions.managers.AndroidAccessManager
import com.github.adhamkhwaldeh.androidPermissions.managers.IPermissionManager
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
    fun requestsLaunchOneBatchOfDistinctSupportedNames() {
        val manager = permissionManager(
            34,
            declared = setOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
        )
        val launches = mutableListOf<List<String>>()

        assertTrue(manager.requestPermissions(listOf(AccessFile, AccessPhotos, AccessSelectedMedia)) {
            launches.add(it.toList())
        })
        assertTrue(manager.requestPermission(AccessVideos) { launches.add(it.toList()) })
        assertFalse(manager.requestPermissions(emptyList()) { launches.add(it.toList()) })
        assertEquals(
            listOf(
                listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
                listOf(READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED),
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

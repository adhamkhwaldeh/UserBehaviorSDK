package com.github.adhamkhwaldeh.androidPermissions.managers

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.MANAGE_EXTERNAL_STORAGE
import android.Manifest.permission.SYSTEM_ALERT_WINDOW
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.github.adhamkhwaldeh.androidPermissions.exceptions.MissingManifestPermissionsException
import com.github.adhamkhwaldeh.androidPermissions.internal.PermissionRules.READ_PRIVILEGED_PHONE_STATE
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManager
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions

/** Checks and requests Android permissions for the consuming app. */
interface IPermissionManager : BaseManager<CallbackListener, ErrorListener, BaseSDKOptions> {
    /** Checks an Android permission by name, such as a constant from `android.Manifest.permission`. */
    fun hasPermission(permission: String): Boolean

    /** Checks whether the app can draw overlays on top of other apps. */
    fun canDrawOverlays(): Boolean = hasPermission(SYSTEM_ALERT_WINDOW)

    /** Returns the permissions declared in the host app's installed manifest for this device. */
    fun getDeclaredPermissionNames(): Set<String>

    /** Resolves the platform permission names for this app and device. An empty list means unsupported. */
    fun getPermissionNames(permission: AndroidPermission): List<String>

    /** Pairs each input permission with its platform names in input order. */
    fun getPermissionNames(
        permissions: Iterable<AndroidPermission>,
    ): List<Pair<AndroidPermission, List<String>>> =
        permissions.map { it to getPermissionNames(it) }

    /**
     * Checks whether this permission is supported and its required access is granted.
     * A fine location grant satisfies both foreground location checks.
     */
    fun hasPermission(permission: AndroidPermission): Boolean = when (permission) {
        AndroidPermission.AccessLocation -> hasPermission(ACCESS_COARSE_LOCATION) || hasPermission(ACCESS_FINE_LOCATION)
        AndroidPermission.AccessPreciseLocation -> hasPermission(ACCESS_FINE_LOCATION)
        else -> {
            val names = getPermissionNames(permission)
            names.isNotEmpty() && names.all { hasPermission(it) }
        }
    }

    /** Pairs each input permission with its grant status in input order. */
    fun hasPermissions(permissions: Iterable<AndroidPermission>): List<Pair<AndroidPermission, Boolean>> =
        permissions.map { it to hasPermission(it) }

    /** Returns true when every requested permission is granted, including for an empty list. */
    fun hasAllPermissions(permissions: Iterable<AndroidPermission>): Boolean =
        permissions.all { hasPermission(it) }

    /** Returns true when every Android permission name is granted, including for an empty list. */
    fun <T : List<String>> hasAllPermissions(permissionNames: T): Boolean =
        permissionNames.all { hasPermission(it) }

    /** Requests one permission with the host's runtime permission launcher. */
    @Throws(MissingManifestPermissionsException::class, IllegalArgumentException::class)
    fun requestPermission(permission: AndroidPermission, launch: (Array<String>) -> Unit): Boolean =
        requestPermissions(listOf(permission), launch)

    /**
     * Opens Settings for DIRECTORY on Android 11+. Recheck hasPermission in onResume.
     * Other runtime requests, including DIRECTORY on older devices, use [launch].
     * Returns false if all files access is already granted or Settings is unavailable.
     */
    fun requestPermission(
        permission: AndroidPermission,
        activity: Activity,
        launch: (Array<String>) -> Unit,
    ): Boolean {
        if (permission != AndroidPermission.DIRECTORY || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return requestPermission(permission, launch)
        }
        if (hasPermission(permission)) return false
        if (MANAGE_EXTERNAL_STORAGE !in getDeclaredPermissionNames()) {
            throw MissingManifestPermissionsException(listOf(MANAGE_EXTERNAL_STORAGE))
        }
        val settings = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.fromParts("package", activity.packageName, null),
        )
        try {
            activity.startActivity(settings)
        } catch (_: ActivityNotFoundException) {
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (_: ActivityNotFoundException) {
                return false
            }
        }
        return true
    }

    /**
     * Resolves and validates the distinct platform names before invoking [launch] once.
     * Visual media requests include selected-media access on supported devices.
     * Call from the main thread with a launcher registered by the host.
     * @return true if the launcher was invoked, or false if there were no supported names.
     * @throws MissingManifestPermissionsException if any name is missing from the host manifest.
     * @throws IllegalArgumentException if selected-media access is requested on its own or
     * if all files, overlay or privileged phone-state access is included. Request overlay access through
     * Android Settings. Android grants privileged phone-state access to eligible system apps.
     */
    @Throws(MissingManifestPermissionsException::class, IllegalArgumentException::class)
    fun requestPermissions(
        permissions: Iterable<AndroidPermission>,
        launch: (Array<String>) -> Unit,
    ): Boolean {
        val resolved = getPermissionNames(permissions)
        val names = resolved.flatMapTo(linkedSetOf()) { (_, names) -> names }
        if (names.isEmpty()) return false
        require(MANAGE_EXTERNAL_STORAGE !in names) {
            "Use requestPermission(AndroidPermission.DIRECTORY, activity, launch) for all files access."
        }
        require(SYSTEM_ALERT_WINDOW !in names) {
            "Request DrawOverlays through Settings.ACTION_MANAGE_OVERLAY_PERMISSION."
        }
        require(READ_PRIVILEGED_PHONE_STATE !in names) {
            "Use hasPermission to check ReadPrivilegedPhoneState. Android grants it to eligible system apps."
        }

        val requestsVisualMedia = resolved.any { (permission, _) -> permission.kind.isVisualMedia }
        val selectedMediaNames = getPermissionNames(AndroidPermission.AccessSelectedMedia)
        require(requestsVisualMedia || names.none { it in selectedMediaNames }) {
            "Request AccessSelectedMedia with AccessPhotos, AccessVideos, or AccessFile."
        }
        if (requestsVisualMedia) names.addAll(selectedMediaNames)

        val missing = names - getDeclaredPermissionNames()
        if (missing.isNotEmpty()) throw MissingManifestPermissionsException(missing.toList())

        launch(names.toTypedArray())
        return true
    }

    companion object {
        /** Creates a checker scoped to the application. */
        fun create(context: Context): IPermissionManager =
            PermissionManager(context.applicationContext)
    }
}

internal class PermissionManager(private val context: Context) : AndroidAccessManager(), IPermissionManager {
    override fun hasPermission(permission: String): Boolean =
        if (permission == MANAGE_EXTERNAL_STORAGE) {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
        } else if (permission == SYSTEM_ALERT_WINDOW) {
            Settings.canDrawOverlays(context)
        } else {
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }

    override fun getDeclaredPermissionNames(): Set<String> {
        @Suppress("DEPRECATION")
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val names = packageInfo.requestedPermissions.orEmpty()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return names.toSet()

        val flags = packageInfo.requestedPermissionsFlags
        return names.filterIndexed { index, _ ->
            val permissionFlags = flags?.getOrNull(index) ?: 0
            (permissionFlags and PackageInfo.REQUESTED_PERMISSION_IMPLICIT) == 0
        }.toSet()
    }

    override fun getPermissionNames(permission: AndroidPermission): List<String> {
        val targetSdk = context.applicationInfo.targetSdkVersion
        val usesLegacyStorage = permission == AndroidPermission.AccessFile &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            targetSdk < Build.VERSION_CODES.R &&
            Environment.isExternalStorageLegacy()
        return permission.resolveNames(Build.VERSION.SDK_INT, targetSdk, usesLegacyStorage)
    }
}

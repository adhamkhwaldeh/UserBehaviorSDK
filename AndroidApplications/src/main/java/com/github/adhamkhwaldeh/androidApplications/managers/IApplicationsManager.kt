package com.github.adhamkhwaldeh.androidApplications.managers

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManager
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationChange
import com.github.adhamkhwaldeh.androidApplications.models.ApplicationsState
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.io.IOException

/** Provides access to installed applications, their system actions, and base APKs. */
interface IApplicationsManager : BaseManager<CallbackListener, ErrorListener, BaseSDKOptions> {
    /** Initial visible packages and refreshed snapshots after package broadcasts. */
    fun observeApplications(): Flow<ApplicationsState>

    /** Live package events. Replacement broadcasts suppress intermediate remove/add events. */
    fun observeApplicationChanges(): Flow<ApplicationChange>

    companion object {
        /** Creates a manager backed by the application's package manager. */
        @JvmStatic
        fun create(context: Context): IApplicationsManager =
            ApplicationsManager(context.applicationContext)
    }

    /**
     * Queries all installed applications visible to the caller, including system apps.
     * Each call queries Android again and can run in any manager lifecycle state.
     * Call from a background thread. Android package visibility rules apply.
     */
    fun getInstalledApplications(): List<ApplicationInfo>

    /** Returns true if Android accepted the request to launch [packageName]. */
    fun openApp(packageName: String): Boolean

    /** Returns true if Android accepted the request to open the app's settings. */
    fun openAppDetails(packageName: String): Boolean

    /** Opens the Play Store listing, falling back to its HTTPS URL if needed. */
    fun openPlayStore(packageName: String): Boolean

    /** Requests Android's uninstall confirmation. True means the activity was started. */
    fun requestUninstall(packageName: String): Boolean

    /** Returns the default backup location within the host app's internal files. */
    fun getBackupDirectory(): File

    /** Builds a single filename in the form appName_versionName.apk. */
    fun getApkFilename(appName: String, versionName: String): String

    /** Returns the backup file path under [directory]. */
    fun getBackupFile(directory: File, appName: String, versionName: String): File

    /**
     * Copies a base APK (for example, ApplicationInfo.sourceDir) to [destination].
     * Call from a background thread. A successful copy replaces any existing destination file.
     * A base APK copy excludes split APKs and app data.
     *
     * @throws IOException if the copy fails.
     */
    @Throws(IOException::class)
    fun backupBaseApk(source: File, destination: File): File

    /**
     * Creates an ACTION_SEND intent with read access to [file].
     * [fileProviderAuthority] must refer to a host FileProvider configured to serve the file.
     */
    fun createApkShareIntent(file: File, fileProviderAuthority: String): Intent
}

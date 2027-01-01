package com.github.adhamkhwaldeh.androidApplications.managers

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.system.ErrnoException
import android.system.Os
import androidx.core.content.FileProvider
import com.github.adhamkhwaldeh.commonsdk.listeners.callbacks.CallbackListener
import com.github.adhamkhwaldeh.commonsdk.listeners.errors.ErrorListener
import com.github.adhamkhwaldeh.commonsdk.logging.Logger
import com.github.adhamkhwaldeh.commonsdk.managers.BaseManagerImpl
import com.github.adhamkhwaldeh.commonsdk.options.BaseSDKOptions
import java.io.File
import java.io.IOException

internal class ApplicationsManager(
    private val context: Context,
) : BaseManagerImpl<CallbackListener, ErrorListener, BaseSDKOptions>(
    object : BaseSDKOptions() {},
    ApplicationsLogger,
), IApplicationsManager {
    private val packageManager = context.packageManager

    private val observation by lazy { ApplicationObservation(packageSignals(context), ::getInstalledApplications) }

    override fun observeApplications() = observation.states

    override fun observeApplicationChanges() = observation.changes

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

    @Suppress("DEPRECATION")
    override fun getInstalledApplications(): List<ApplicationInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
        } else {
            packageManager.getInstalledApplications(0)
        }

    override fun openApp(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return startActivity(intent)
    }

    override fun openAppDetails(packageName: String): Boolean =
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(packageName)))

    override fun openPlayStore(packageName: String): Boolean {
        val marketUri = Uri.parse("market://details").buildUpon()
            .appendQueryParameter("id", packageName)
            .build()
        val webUri = Uri.parse("https://play.google.com/store/apps/details").buildUpon()
            .appendQueryParameter("id", packageName)
            .build()
        return startActivity(Intent(Intent.ACTION_VIEW, marketUri)) ||
            startActivity(Intent(Intent.ACTION_VIEW, webUri))
    }

    override fun requestUninstall(packageName: String): Boolean =
        startActivity(Intent(Intent.ACTION_DELETE, packageUri(packageName)))

    override fun getBackupDirectory(): File = File(context.filesDir, "apk-backups")

    override fun getApkFilename(appName: String, versionName: String): String =
        "${safeFilenamePart(appName)}_${safeFilenamePart(versionName)}.apk"

    override fun getBackupFile(directory: File, appName: String, versionName: String): File =
        File(directory, getApkFilename(appName, versionName))

    override fun backupBaseApk(source: File, destination: File): File {
        val backupFile = destination.absoluteFile
        val directory = backupFile.parentFile
            ?: throw IOException("The APK backup requires a destination directory")
        if (!source.isFile) throw IOException("The source APK is not a regular file")
        if (!directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Could not create the APK backup directory")
        }

        val temporaryFile = File.createTempFile("apk-backup-", ".tmp", directory)
        try {
            source.inputStream().use { input ->
                temporaryFile.outputStream().use { output -> input.copyTo(output) }
            }
            try {
                Os.rename(temporaryFile.path, backupFile.path)
            } catch (error: ErrnoException) {
                throw IOException("Could not save the APK backup", error)
            }
        } finally {
            temporaryFile.delete()
        }
        return backupFile
    }

    override fun createApkShareIntent(file: File, fileProviderAuthority: String): Intent {
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority, file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("APK", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun startActivity(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun packageUri(packageName: String): Uri = Uri.fromParts("package", packageName, null)

    private fun safeFilenamePart(value: String): String =
        value.replace(unsafeFilenameCharacters, "_").trim { it.isWhitespace() || it == '.' }
            .ifEmpty { "unknown" }
}

private val unsafeFilenameCharacters = Regex("""[\p{Cc}/\\:*?"<>|]""")

private object ApplicationsLogger : Logger {
    override fun d(tag: String, message: String, config: BaseSDKOptions) = Unit
    override fun e(tag: String, message: String, config: BaseSDKOptions, throwable: Throwable?) = Unit
    override fun w(tag: String, message: String, config: BaseSDKOptions) = Unit
    override fun i(tag: String, message: String, config: BaseSDKOptions) = Unit
}

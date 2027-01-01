# Module UserBehaviorSDK

# Integration Guide: UserBehaviorSDK

## Table of Contents
1. [Design & Patterns](#design--patterns)
2. [Scalability & Integrations](#scalability--integrations)
3. [Introduction](#introduction)
4. [Modules](#modules)
   - [Android permissions and file access](#android-permissions-and-file-access)
   - [Android contacts](#android-contacts)
5. [Prerequisites](#prerequisites)
6. [Setup Instructions](#setup-instructions)
   - [Step 1: Install Dependencies](#step-1-install-dependencies)
   - [Step 2: Initialize the SDK](#step-2-initialize-the-sdk)
   - [Step 3: Using the SDK](#step-3-using-the-sdk)
7. [Configuration](#configuration)
8. [Jetpack Compose Integration](#jetpack-compose-integration)
9. [Screenshots](#screenshots)
10. [Demo](#demo)
11. [API Reference](#api-reference)
12. [Testing Recommendations](#testing-recommendations)
13. [Securing the Application with ProGuard/R8 Rules](#securing-the-application-with-proguardr8-rules)
14. [Documentation Generation](#documentation-generation)
15. [Code Conventions](#code-conventions)
16. [Areas for Enhancement](#areas-for-enhancement)
17. [Common Errors & Troubleshooting](#common-errors--troubleshooting)
18. [FAQs](#faqs)
19. [Support](#support)

---

## Design & Patterns

This SDK follows a few deliberate design patterns to keep the public API small, testable, and stable
while allowing flexible implementations internally:

- Facade Pattern
    - `UserBehaviorCoreSDK` acts as the public facade for the SDK. Consumers interact only with this
      single entry point to create/fetch managers and perform high-level operations. The facade
      hides the details of the concrete manager implementations and wiring.

- Contracts / Interfaces ("Contractor")
    - Managers are exposed via well-defined interfaces (for example `ISensorsManager`,
      `ITouchManager`) instead of concrete classes. This contract-based approach prevents leaking
      internal implementation details and makes it easy to replace or mock managers in tests.
    - Factory methods on the facade (`fetchOrCreateSensorManager(...)`,
      `fetchOrCreateActivityTouchManager(...)`) return the contract types rather than concrete
      implementations.

- Builder Pattern
    - Configuration objects and user-like entities use builder-style APIs (for example
      `SensorConfig`, `TouchConfig`, or a potential `UserBuilder`) so callers can fluently
      construct complex options without many overloaded constructors. Builders make configuration
      explicit and easier to extend.

- Proxy Pattern for Logging
    - The SDK can wrap internal managers with proxy decorators that add cross-cutting concerns such
      as logging or metrics. This proxy-based approach keeps the core logic clean and enables
      enabling/disabling logging (or swapping logger implementations) without changing manager code.
    - In the sample app we show wiring to Timber and `com.orhanobut:logger` as examples; a proxy
      layer is used in the SDK to forward calls and inject logging behavior.

Why these patterns?

- They keep the public API stable and small.
- They enforce separation of concerns (configuration, runtime behavior, and cross-cutting concerns
  like logging are decoupled).
- They improve testability by allowing easy mocking or replacement of managers.

---

## Scalability & Integrations

We validated the SDK's scalability and compatibility with modern Android architectures by integrating it across several patterns and tooling:

- LiveData: `LiveDataViewModel` exposes SDK events as LiveData for classic View-based UIs.
- Kotlin Coroutines / Flow: `CoroutineViewModel` exposes StateFlow/Flow, enabling idiomatic coroutine-based consumption and Compose-friendly state handling.
- Jetpack Compose: `userBehaviorSDK-Compose` provides `ProvideUserBehaviorSDK` and `LocalUserBehaviorCoreSDK` so composables can access the SDK directly.
- SensorsManager abstraction: we introduced a `SensorsManager`-style abstraction to centralize sensor registration, lifecycle, and scaling across many sensor types (accelerometer, gyroscope, magnetometer, etc.).

These integrations demonstrate the SDK is usable in both legacy (LiveData) and modern (Flow + Compose) stacks and can be scaled across modules and sensor types without exposing internal managers directly.

---

## Introduction

This guide provides step-by-step instructions for integrating the **UserBehaviorSDK** into your
Android project. Follow these instructions to quickly get started collecting sensor and touch data
with a modern, scalable, and easy-to-use API.

---

## Modules

This project is organized into several modules to promote separation of concerns and scalability:

| Module                    | Description                                                                                              |
|---------------------------|----------------------------------------------------------------------------------------------------------|
| `UserBehaviorSDK`         | The core module containing the main SDK logic, managers, and configuration builders.                     |
| `userBehaviorSDK-Ktx`     | Provides Kotlin Coroutine extensions (`Flow`) for collecting data from managers asynchronously.          |
| `userBehaviorSDK-Compose` | Provides Jetpack Compose extensions (`remember...`, `Modifier.collect...`) for idiomatic UI integration. |
| `AndroidPermissions`      | Extends `UserBehaviorSDK` with Android permission checks and access to user-selected files.              |
| `AndroidFiles`            | Lists directories and reads files from local storage and the Android document picker.                    |
| `AndroidApplications`     | Extends `UserBehaviorSDK` with access to installed applications through Android's package manager.       |
| `AndroidContact`          | Extends `UserBehaviorSDK` with read access to Android contacts.                                           |
| `app`                     | A sample application demonstrating how to use the SDK with both Views and Jetpack Compose.               |

---

## Choosing an observation API

| What the app needs | Manager method | First emission |
| --- | --- | --- |
| Visible installed apps | [`observeApplications()`](AndroidApplications/README.md) | Current list or error |
| Package name and Android action | [`observeApplicationChanges()`](AndroidApplications/README.md) | Next package event |
| Contacts for search | [`observeContacts()`](AndroidContact/README.md) | Current list, denial or error |
| Contact edits, additions and deletions | [`observeContactChanges()`](AndroidContact/README.md) | First difference after the baseline |
| MediaStore refresh notifications | [`observeFileChanges()`](AndroidFiles/README.md) | Next notification, possibly a null URI |
| Files in one folder | [`observeDirectory(directory)`](AndroidFiles/README.md) | Current listing, denial or error |

Use snapshots to reconcile a cache after a screen or service restarts. Live events
are only available while observing. Collect separate flows in separate coroutines.

## Installed applications

See [AndroidApplications observation](AndroidApplications/README.md) for live package
events and installed application snapshots without an app-owned broadcast receiver.

Add `implementation(project(":AndroidApplications"))` to the consuming module's Gradle dependencies.
Call `getInstalledApplications()` from a background thread to get a fresh list of `ApplicationInfo` objects for the current Android user, including visible system apps.

```kotlin
import com.github.adhamkhwaldeh.androidApplications.getApplicationsManager

val installedApps = sdk.getApplicationsManager().getInstalledApplications()
```

On Android 11 and later, Android filters this list for apps targeting API 30 or higher. The host app can declare `<queries>` for specific packages. For eligible apps that need broad visibility, declare `<uses-permission android:name="android.permission.QUERY_ALL_PACKAGES" />` in the host app's manifest. See [Android package visibility](https://developer.android.com/training/package-visibility) and the [Google Play policy](https://support.google.com/googleplay/android-developer/answer/10158779).

### Migrating from `ApplicationHelper.java`

| Helper method | `IApplicationsManager` replacement |
|----------------|------------------------------------|
| `OpenApp` | `openApp(packageName)` |
| `PropertiesApp` | `openAppDetails(packageName)` |
| `PlayStoreApp` | `openPlayStore(packageName)` |
| `UnInstallApp` | `requestUninstall(packageName)` |
| `getAppFolder` | `getBackupDirectory()` or a writable directory supplied by the host app |
| `getAPKFilename` | `getApkFilename(appName, versionName)` returns the full name including `.apk` |
| `getOutputFilename` | `getBackupFile(directory, appName, versionName)` |
| `BackupApp`, `copyFile` | `backupBaseApk(source, destination)` returns the copied file or throws `IOException` |
| `getShareIntent` | `createApkShareIntent(file, fileProviderAuthority)` |

```java
import android.content.Intent;
import com.github.adhamkhwaldeh.androidApplications.AndroidApplicationExtensionsKt;
import com.github.adhamkhwaldeh.androidApplications.managers.IApplicationsManager;
import java.io.File;

IApplicationsManager apps = AndroidApplicationExtensionsKt.getApplicationsManager(sdk);
// Run the APK copy on a background thread.
File destination = apps.getBackupFile(
    apps.getBackupDirectory(), appThing.getName(), appThing.getVersion());
File backup = apps.backupBaseApk(new File(appThing.getSource()), destination);
Intent share = apps.createApkShareIntent(backup, fileProviderAuthority);
// From an Activity, launch the intent with Intent.createChooser(share, null).
```

`getBackupDirectory()` uses the host app's internal `filesDir/apk-backups` directory. To share from that directory, map it in the host's `FileProvider` paths with `<files-path name="apk_backups" path="apk-backups/" />` and pass the provider's authority. `backupBaseApk` copies the base APK only. Apps installed with splits may require those splits when reinstalled. [FileProvider documentation](https://developer.android.com/reference/androidx/core/content/FileProvider)

The app actions return whether Android accepted the activity launch. `requestUninstall` starts the system confirmation flow. Declare `android.permission.REQUEST_DELETE_PACKAGES` in the host manifest when targeting Android 9 or later and using uninstall requests. [Android permission reference](https://developer.android.com/reference/android/Manifest.permission#REQUEST_DELETE_PACKAGES)

## Android permissions and file access

Add `implementation(project(":AndroidPermissions"))` to the consuming module's Gradle dependencies.
The library includes `UserBehaviorSDK` and provides Kotlin extensions on `UserBehaviorCoreSDK`.
Each extension creates its manager on first use and reuses it for that SDK instance.

`AndroidPermission` is a sealed class. Pass an item or a list of items to resolve the Android
permission names for the device and the host app's target SDK. You can combine the items'
stable flags for storage and recover the items with `AndroidPermission.fromMask(mask)`.

```kotlin
import com.github.adhamkhwaldeh.androidPermissions.getPermissionManager
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission

val permissions = sdk.getPermissionManager()
val fileNames = permissions.getPermissionNames(AndroidPermission.AccessFile)
val canAccessFiles = permissions.hasPermission(AndroidPermission.AccessFile)
val media = listOf(AndroidPermission.AccessPhotos, AndroidPermission.AccessVideos)
val namesByPermission = permissions.getPermissionNames(media)
val grantsByPermission = permissions.hasPermissions(media)
val hasAllMediaAccess = permissions.hasAllPermissions(media)
```

Both list methods return one pair per input item in input order. An unsupported permission
returns an empty list of names and a grant status of `false`.

`AccessFile` checks legacy external storage read and write permissions on API 24–28.
On scoped-storage devices through API 32 it checks external storage read permission. On
API 33 and above it checks both shared photo and video permissions for apps targeting API 33+
and uses legacy read permission for older targets. Legacy-storage apps with an effective
write permission can also resolve the write permission on API 29 and later. [Android shared media guide](https://developer.android.com/training/data-storage/shared/media)

Use `AccessPhotos`, `AccessVideos`, or `AccessAudio` when you only need one media type.
`AccessAudio` maps to `READ_MEDIA_AUDIO` on API 33 and above for apps targeting API 33+
and to `READ_EXTERNAL_STORAGE` otherwise. Declare `READ_MEDIA_AUDIO` in the host manifest
if you request it. Omit `AccessAudio` from the request list when the feature doesn't need
shared audio access. An empty request list skips the launcher.

On Android 14 and higher, photo and video requests include selected-media access for apps
targeting API 33 or higher. Check
`AccessSelectedMedia` separately from full access when processing the result.
[Android selected photos guide](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)

The manager also supports direct permission names through `hasPermission(permissionName)`.

Use `AndroidPermission.PostNotifications` to check or request `android.permission.POST_NOTIFICATIONS`
on Android 13 (API 33) and higher. Declare it in the consuming app's manifest before requesting it.
Check `hasPermission` before launching a request. On earlier Android versions, the manager skips
this permission when building runtime requests. If your app targets API 32 or lower, Android
controls when the notification permission prompt appears.
[Android notification permission](https://developer.android.com/develop/ui/compose/notifications/notification-permission)

Use `AndroidPermission.ReadPhoneState` to check or request `android.permission.READ_PHONE_STATE`.
Declare it in the consuming app's manifest before requesting it.
[Android phone-state permission](https://developer.android.com/reference/android/Manifest.permission#READ_PHONE_STATE)

Use `hasPermission(AndroidPermission.ReadPrivilegedPhoneState)` to check whether Android has
granted `android.permission.READ_PRIVILEGED_PHONE_STATE` to the app. Android grants this
permission to eligible system apps. Passing it to a runtime request throws
`IllegalArgumentException`. [Android privileged permission guidance](https://source.android.com/docs/core/permissions/immutable-device-ids#privileged-packages-access)

Use `permissions.hasPermission(AndroidPermission.DrawOverlays)` or `permissions.canDrawOverlays()`
to check whether the app can draw on top of other apps.
Declare `android.permission.SYSTEM_ALERT_WINDOW` in the host app's manifest and use Android's
`Settings.ACTION_MANAGE_OVERLAY_PERMISSION` intent with a separate activity launcher to let the
user grant access. Check the permission again when the app returns from Settings.

For direct access, pass `AndroidPermission.WriteContacts`, `AndroidPermission.CallPhone`, or
`AndroidPermission.Camera` to the same check and request methods. Declare the matching permission
in the consuming app's manifest for each feature you use.

| SDK permission | App manifest permission | Use |
| --- | --- | --- |
| `WriteContacts` | `android.permission.WRITE_CONTACTS` | Direct contacts provider writes on Android versions and targets that honor this grant. |
| `CallPhone` | `android.permission.CALL_PHONE` | Place calls directly with `ACTION_CALL`. |
| `Camera` | `android.permission.CAMERA` | Access the camera directly, for example through CameraX. |

For user-confirmed actions, use the system contacts editor, `ACTION_DIAL`, or the system camera
capture intent. For capture through the system camera alone, omit `CAMERA` from the app manifest.
Android has announced a move to `MANAGE_CONTACTS` special access for direct writes on future
targets. [Android common intents](https://developer.android.com/guide/components/intents-common.html)
[Android contacts guidance](https://developer.android.com/blog/posts/reliable-way-to-add-and-edit-contacts-android)
[Android permission guidance](https://developer.android.com/privacy-and-security/minimize-permission-requests#take-photo)

### Requesting permissions

In an AndroidX activity, register a `RequestMultiplePermissions` launcher during
initialization. Pass it to the manager from a user action. The manager sends one batch of the
platform permission names, and the launcher callback can read the updated grants. If a
declaration is missing from the installed app manifest, the manager throws
`MissingManifestPermissionsException` with the missing names and skips the launcher.

Android Studio and Gradle lint report `SdkMissingManifestPermission` at calls that request
permission items lint can resolve. The warning lists the missing declarations and the first
affected API level for each one. The inspection uses the app variant's merged manifest.

```kotlin
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.github.adhamkhwaldeh.androidPermissions.exceptions.MissingManifestPermissionsException
import com.github.adhamkhwaldeh.androidPermissions.getPermissionManager
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission

// Activity members, with sdk provided by your app.
private val permissions by lazy { sdk.getPermissionManager() }
private val media = listOf(
    AndroidPermission.AccessPhotos,
    AndroidPermission.AccessVideos,
    AndroidPermission.AccessSelectedMedia,
)

private val mediaLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val grantsByPermission = permissions.hasPermissions(media)
        // Update the UI using the full and selected-media grants.
    }

private fun requestMediaAccess() {
    try {
        permissions.requestPermissions(media) { names -> mediaLauncher.launch(names) }
    } catch (error: MissingManifestPermissionsException) {
        Toast.makeText(this, error.message, Toast.LENGTH_LONG).show()
    }
}
```

Use `requestPermission(item, launch)` for one item. Both methods return `false` when the
list of platform names is empty and the launcher is skipped. Otherwise the return value
confirms that the launcher was invoked. Read the actual grant in the launcher callback.
When included explicitly in a request, `AccessSelectedMedia` must accompany at least one of
`AccessPhotos`, `AccessVideos`, or `AccessFile`.

For the media request above in an app targeting API 33 or higher, declare these permissions
in the app's manifest. Apps that use the legacy write mapping for `AccessFile` should also
declare `WRITE_EXTERNAL_STORAGE` for the devices where they use legacy storage.
[Android runtime permissions guide](https://developer.android.com/training/permissions/requesting)

```xml
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" android:maxSdkVersion="32" />
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_MEDIA_VISUAL_USER_SELECTED" />
```

### Foreground location

Use `AndroidPermission.AccessLocation` to request approximate location. Declare
`ACCESS_COARSE_LOCATION` in the consuming app's manifest. For features that require
precise location, also declare `ACCESS_FINE_LOCATION` and request
`AndroidPermission.AccessPreciseLocation`. The manager sends both permissions in a
single request so Android can offer the user a choice of accuracy.
[Android location permission guide](https://developer.android.com/develop/sensors-and-location/location/permissions/runtime)

```xml
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<!-- Add this when requesting precise location. -->
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
```

```kotlin
// Activity members, with sdk provided by your app.
private val permissions by lazy { sdk.getPermissionManager() }
private val locationLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val hasPreciseLocation = permissions.hasPermission(AndroidPermission.AccessPreciseLocation)
        val hasLocation = permissions.hasPermission(AndroidPermission.AccessLocation)
        // Update the feature for precise access, approximate access, or denial.
    }

private fun requestLocation(needsPreciseLocation: Boolean) {
    val permission = if (needsPreciseLocation) AndroidPermission.AccessPreciseLocation
    else AndroidPermission.AccessLocation
    permissions.requestPermission(permission) { locationLauncher.launch(it) }
}
```

Check both grants after a precise request. If the user chooses approximate access,
`hasLocation` is true and `hasPreciseLocation` is false.

### Opening a document

For files selected through the system picker, call `sdk.getFileAccessManager().hasReadPermission(uri)`
with the document URI. This checks the URI grant. A provider can still fail to open a document
that has moved or been deleted. If the grant is missing, let the user reopen the picker.

In an AndroidX activity, register the result launcher before the activity starts, then launch it
from a user action.

```kotlin
import androidx.activity.result.contract.ActivityResultContracts
import com.github.adhamkhwaldeh.androidPermissions.getFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.managers.IFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult

// Optional extension shared by screens that open PDFs.
fun IFileAccessManager.createOpenPdfIntent() = createOpenFileIntent("application/pdf")

// Activity members, with sdk provided by your app.
private val fileAccess by lazy { sdk.getFileAccessManager() }
private val openFile = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    when (val selection = fileAccess.parseOpenFileResult(result.resultCode, result.data)) {
        is FileAccessResult.Selected -> {
            // On a background thread, call fileAccess.openInputStream(selection.uri).use { ... }.
        }
        FileAccessResult.Cancelled -> Unit
        FileAccessResult.InvalidResult -> {
            // Show an error and let the user reopen the picker.
        }
    }
}

private fun choosePdf() {
    openFile.launch(fileAccess.createOpenPdfIntent())
}
```

The manager uses the Storage Access Framework on API 24 and higher and requires no storage
permissions in the manifest. For access after a restart, call `persistReadAccess(selection.uri)`
while the picker grant is active and save the URI after the call succeeds. Android can reject a
persist request, and moved or deleted files may need to be picked again. On Android 11 and higher,
the picker restricts access to `Android/data` and `Android/obb`. See the
[Android document access guide](https://developer.android.com/training/data-storage/shared/documents-files).

## Android files

See [AndroidFiles observation](AndroidFiles/README.md) to watch MediaStore or track
changes in a local directory or a folder granted through the system picker.

Add `implementation(project(":AndroidFiles"))` to the consuming module. The library registers
one file manager per SDK instance and uses Apache Commons IO for directory traversal on API 26+
and buffered streams on all supported Android versions.

Use an app-accessible local directory, such as `context.filesDir`. List or open files on a
background thread. Each entry includes its URI, name, directory status, and available size and
modification time.

```kotlin
import com.github.adhamkhwaldeh.androidFiles.getFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val files = sdk.getFileManager()
val entries = withContext(Dispatchers.IO) {
    files.listDirectory(context.filesDir, recursive = true)
}
val firstFile = entries.firstOrNull { !it.isDirectory }
if (firstFile != null) {
    val firstByte = withContext(Dispatchers.IO) {
        files.openInputStream(firstFile.uri).use { it.read() }
    }
}
```

For shared storage, launch `files.createOpenDirectoryIntent()` from a user action with
`ActivityResultContracts.StartActivityForResult()`. Pass the result code and intent to
`files.parseOpenDirectoryResult(result.resultCode, result.data)`. For
`FileAccessResult.Selected`, call `files.listDirectory(selection.uri)` on a background thread.
Pass a returned directory URI to the same method to navigate into it, or pass a file URI to
`openInputStream()`. To keep access after a restart, call `files.persistReadAccess(selection.uri)`
with the picker URI and save it after the call succeeds. Android's folder picker grants access
to the selected tree using the [Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files).

### Migrating from FileDirHelper

Use the same file manager from Java with `AndroidFileExtensionsKt.getFileManager(sdk)`.

| FileDirHelper | AndroidFiles |
| --- | --- |
| `canListFiles`, `isReadable`, `parseFilePermission` | Use the same names with a `File`. |
| `isWritable`, `isWritableNormalOrSaf`, `checkFolder` | Use `isWritable(File)` for local entries and `hasWritePermission(Uri)` for a picker grant. The provider determines which operations it supports. |
| `folderSize`, `getSpaces` | Use `folderSize(File)` or pass a `LongConsumer` for cumulative progress. `getSpaces(File)` returns a `FileSpace` with named byte counts. These methods report I/O failures. |
| `recursiveDelete`, `deleteFile`, `delete` | Use `recursiveDelete(File)` for a local tree, `delete(File)` for a file or empty directory, or `deleteDocument(Uri)` for a provider entry. |
| `mkdir`, `mkfile`, `renameFolder` | Use `mkdir(File)`, `mkfile(File)`, or `rename(File, displayName)` locally. For picked documents use `createDocument` or `renameDocument`. Use `DocumentsContract.Document.MIME_TYPE_DIR` when creating a folder. |
| `getInputStream`, `getOutputStream` | Use `openInputStream` and `openOutputStream` with a `File` or URI. Close the stream after use. |
| `getDocumentFile` | Use `findDocument(treeUri, "folder", "file.txt")` for lookup. Use `createDocument` explicitly when you need to create an entry. |
| `getStorageDirectories`, `getExtSdCardPathsForActivity`, `isOnExtSdCard`, `getMainDir` | Build shortcut items from `getStorageDirectories()` for app-specific storage and saved picker URIs for shared folders. Choose labels and icons in the app. |
| `getUriFromFile`, `normalizeMediaPath`, `scanFile` | Use the picker URI for shared files or a host-configured `FileProvider` URI for local files shared with other apps. Call `scanFile(File, listener)` when a local media file should be indexed. |
| `OpenFileThing`, `openUnknown`, `openWith` | Browse folders with `listDirectory`. For a file, pass its content URI to `createViewIntent` and launch it from the app. Supply a MIME type or wrap it with `Intent.createChooser` for your existing open-as UI. |

For editing shared files, launch `createOpenDirectoryIntent(writable = true)`, then use the
returned tree URI and its descendants. To keep write access across restarts, call
`persistWriteAccess` while the grant is active and save the original tree URI.
[Android document operations](https://developer.android.com/reference/android/provider/DocumentsContract)

## Android contacts

See the [AndroidContact guide](AndroidContact/README.md) to observe additions, edits and
deletions with Kotlin Flow, handle permission changes and keep a local cache in sync.

Add `implementation(project(":AndroidContact"))` to your Gradle dependencies and declare
`READ_CONTACTS` in your app manifest.

```xml
<uses-permission android:name="android.permission.READ_CONTACTS" />
```

In an activity, request the permission using the Android runtime permission launcher. After
the user grants it, call `loadContacts()` on a background thread. The manager returns a fresh
list of contacts available to the app, including entries without a phone number or email address.
Each entry includes its ID, lookup key, display name, phone numbers, email addresses, and
contact thumbnail URI when available.

```kotlin
import com.github.adhamkhwaldeh.androidContact.getContactManager

val contactManager = sdk.getContactManager()
if (contactManager.hasReadPermission()) {
    val contacts = withContext(Dispatchers.IO) { contactManager.loadContacts() }
    // Use contacts here.
}
```

`loadContacts()` throws `SecurityException` if access is denied or revoked and `IOException`
if the provider returns no cursor. See the [Android Permissions sample] for a runtime permission flow.

[Android Permissions sample]: app/src/main/java/com/behaviosec/android/sample/activities/AndroidPermissionsActivity.kt

### Migrating from ContactHelper

Java callers can use `AndroidContactExtensionsKt.getContactManager(sdk)` with an existing
SDK instance or `IContactManager.create(context)` to use the manager directly.
Keep passing the values from your existing contact model during migration.

| Helper method | AndroidContact replacement |
|---|---|
| `Open(context, thing, view)` | `contacts.openContact(thing.getLookupKey(), view.getClipBounds())` |
| `launchCall(context, thing)` | `contacts.launchCall(thing.getPhone())` |
| `launchMessaging(context, thing)` | `contacts.launchMessaging(thing.getPhone())` |
| `getDrawable(context, thing)` | `contacts.loadContactPhoto(thing.getIcon(), fallbackDrawable)` |

The launch methods return whether Android accepted the activity request. Opening a contact
allows Android to reuse the existing Contacts task. Direct calls require the app to declare
and obtain the runtime `CALL_PHONE` grant. Messaging opens the SMS composer.
For photos, supply the app's styled fallback drawable and run decoding on a background
thread. With contacts loaded by the SDK, pass `contact.getPhotoThumbnailUri()`.

## Prerequisites

Before you begin the integration process, make sure you have the following:

- Android Studio & a modern Android project.
- Access to your [system’s] configuration settings.
- Android Studio and a modern Android toolchain (JDK 11+ recommended).
- Optional: a DI framework (Koin is used in the samples).
- In the future, an API Key from the [UserBehaviorSDK] service will be required.

## Setup Instructions

### Step 1: Install Dependencies

Add the SDK as a dependency to your app-level `build.gradle` or `build.gradle.kts` file.

If you're working inside this repo the modules are already included. If you publish the SDK
separately, consumers would add a Gradle dependency. Example module inclusion (local):

In `settings.gradle`:

```gradle
include ':app', ':UserBehaviorSDK', ':userBehaviorSDK-Ktx', ':userBehaviorSDK-Compose'
```

In `app/build.gradle` (example):

```kotlin
dependencies {
    implementation(project(":UserBehaviorSDK"))
    implementation(project(":userBehaviorSDK-Ktx"))
    implementation(project(":userBehaviorSDK-Compose"))

    // optional dev helpers used in the sample
    implementation("io.insert-koin:koin-android:3.4.0")
    implementation("com.jakewharton.timber:timber:5.0.1")
    implementation("com.orhanobut:logger:2.2.0")
}
```

### Step 2: Initialize the SDK

The SDK's main entrypoint is `UserBehaviorCoreSDK`. Initialize it once (for example in your
Application class) and provide it via your DI container.
The main entry point to the SDK is `UserBehaviorCoreSDK`. The best practice is to initialize it once
and provide it via a dependency injection framework like Koin or Hilt.

Koin + Sample `Application` example:

> Note: If you use Compose, ensure Compose library versions are compatible with your Android Gradle
> Plugin (AGP). See the Compatibility note in Troubleshooting.

**Example: Initializing in your `Application` class (or DI module):**

```kotlin
class SampleApp : Application() {
    override fun onCreate() {
        super.onCreate()

        // optional: init loggers for development
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
            com.orhanobut.logger.Logger.addLogAdapter(com.orhanobut.logger.AndroidLogAdapter())
        }

        startKoin {
            androidContext(this@SampleApp)
            modules(appModule)
        }
    }
}

val appModule = module {
    single {
        UserBehaviorSDKConfig.Builder().setDebugMode(true).setLogLevel(
            LogLevel.DEBUG
        ).setLoggingEnabled(true).build()
    }

    single { (app: Application) ->
        UserBehaviorCoreSDK.Builder(app.applicationContext)
            .withConfig(get())
            .addLogger(CustomLogger())
            .addLogger(TimberLogger())
            .addLogger(CustomOrhanLogger())
            .build()
    }
}
```

### Step 3: Using the SDK

Common patterns:

- Obtain `UserBehaviorCoreSDK` from DI: `val sdk: UserBehaviorCoreSDK by lazy { get() }` (Koin) or
  inject via your DI framework.
- Create managers:
    - `sdk.fetchOrCreateSensorManager(ManagerAccelerometerSensorKey)`
    - `sdk.fetchOrCreateActivityTouchManager(activity)`
    - `sdk.createTouchManager()`
- Configure managers, add listeners and error listeners, then call `start()` / `stop()`.

Example usage:

#### Listener-Based (Java/Kotlin)

```kotlin
val accel = sdk.fetchOrCreateSensorManager(ManagerAccelerometerSensorKey)
accel.setLoggingEnabled(true)
accel.addListener(object : SensorListener {
    override fun onSensorChanged(model: SensorEventModel) { /* handle */ }
    override fun onAccuracyChanged(model: SensorAccuracyChangedModel) { /* handle */ }
})
accel.addErrorListener(object : SensorErrorListener {
    override fun onError(error: BaseSDKException) { /* handle */ }
})
accel.start()
```

#### Modern Coroutine-Based (Kotlin + Flow)

For modern Kotlin applications, use the `-ktx` extensions to collect data via `Flow`. This is the recommended approach.

```kotlin
// In a CoroutineScope (e.g., a ViewModel)
viewModelScope.launch {
    val accelManager = sdk.fetchOrCreateSensorManager(ManagerAccelerometerSensorKey)
    accelManager.start()

    // The flow emits a Result, making error handling seamless
    accelManager.sensorResultFlow().collect { result ->
        result.onSuccess { event ->
            // Handle SensorsResult.SensorChanged or .AccuracyChanged
        }.onFailure { error ->
            // Handle exceptions
        }
    }
}
```



**Global SDK Actions & Observables**

The `UserBehaviorCoreSDK` provides global methods to control all registered managers at once, as well as observe global events.

- **Global Actions**:
  - `sdk.startAll()`: Starts all registered managers.
  - `sdk.stopAll()`: Stops all managers.
  - `sdk.pauseAll()`: Pauses all managers.
  - `sdk.resumeAll()`: Resumes all managers.

This is useful for managing data collection based on application lifecycle events (e.g., in `onPause` or `onResume` of a base Activity).

- **Global Observables**:
  - `sdk.addGlobalErrorListener(...)`: Receive errors from *any* manager in a single listener.
  - `sdk.globalErrorsResultFlow()`: A Kotlin Flow that emits a `Result.failure` for any error from any manager.


---

## Configuration

Configuration objects included in the SDK:

- `SensorConfig` — configuration for sensor managers.
- `TouchConfig` — configuration for touch managers (debounce, view tracking options, etc.).

Each manager is initialized with a **default configuration**. You can override this default for specific instances by passing a custom config object when you fetch or create a manager.

**Example: Overriding the Default Configuration**

```kotlin
// 1. Get a manager using the default, built-in configuration
val defaultManager = sdk.fetchOrCreateSensorManager(ManagerAccelerometerSensorKey)

// 2. Create a custom configuration for a specific screen
val customConfig = SensorConfig.Builder().setDebugMode(true).setLoggingEnabled(true).build()

// 3. Get a new or existing manager instance with the custom config applied
val customManager = sdk.fetchOrCreateSensorManager(ManagerAccelerometerSensorKey, customConfig)
```

This pattern allows you to set a general behavior for your app while fine-tuning data collection for specific features or screens as needed.

---

## Jetpack Compose Integration

The `userBehaviorSDK-Compose` module provides `ProvideUserBehaviorSDK` and a `CompositionLocal` to
access the SDK from composables.

Example:


The `userBehaviorSDK-Compose` module provides composable functions to make SDK integration seamless and lifecycle-aware. The most common pattern is to use the `remember...` hooks and collect the resulting `Flow` as state.

**Example: Displaying Accelerometer Data in a Composable**

```kotlin
@OptIn(ExperimentalUserBehaviorSDKComposeApi::class)
@Composable
fun MySensorScreen() {
    // 1. This hook remembers the manager and handles its lifecycle (start/stop).
    val accelerometerManager = rememberSensorManager(ManagerAccelerometerSensorKey)

    val result by accelerometerManager.sensorResultFlow().collectAsState(initial = null)
    val reading = (result?.getOrNull() as? SensorsResult.SensorChanged)?.model?.event
    Text(text = "Accelerometer: " + (reading?.values?.joinToString() ?: "Idle"))
}

// Don't forget to provide the SDK instance at the root of your Compose hierarchy.
setContent {
    ProvideUserBehaviorSDK(sdk) {
        MySensorScreen()
    }
}
```

```kotlin
setContent {
    ProvideUserBehaviorSDK(sdk) {
        ComposeSampleScreen()
    }
}

@Composable
fun ComposeSampleScreen() {
    val sdk = LocalUserBehaviorCoreSDK.current
    // interact with sdk — create managers, collect flows, etc.
}
```

When using Compose, prefer `CoroutineViewModel` (Flow / StateFlow) in your composables and collect
state using `collectAsState()`.

---

## Screenshots
|Main Screen | LiveData Screen | SDK Actions Screen |
| :---: | :---: | :---: |
| <img src="demos/Screenshot_20251005_221458.png" width="250"> | <img src="demos/Screenshot_20251005_214607.png" width="250"> | <img src="demos/Screenshot_20251005_214633.png" width="250"> |

|  Sensors Screen | Compose Screen |
| :---: | :---: |
| <img src="demos/Screenshot_20251005_214703.png" width="250"> | <img src="demos/Screenshot_20251005_215314.png" width="250"> |


---


## Demo

See the `app` module for sample activities:

- `StartActivity` — navigation entry to samples.
- `JavaSampleActivity` — Java-based samples.
- `KotlinSampleActivity` — Compose-based Kotlin sample.
- `ComposeSampleActivity` — Compose sample showing manager controls.
- `CoroutineSampleActivity` — Flow-based sample.
- `LiveDataSampleActivity` — LiveData-based sample using `LiveDataViewModel`.

Run the sample app from Android Studio or via Gradle:

```bash
./gradlew :app:installDebug
```

---

## API Reference

This README is a quick integration reference. For API details consult the public API in
`UserBehaviorSDK` module sources and the Ktx helpers in `userBehaviorSDK-Ktx`.

Primary entry points

- `UserBehaviorCoreSDK` — main SDK instance and manager factory methods.
- Manager interfaces: `ISensorsManager`, `ITouchManager`, etc.
- Listener interfaces and models: `SensorListener`, `TouchListener`,
  `SensorEventModel`, `MotionEventModel`, `ManagerErrorModel`.

---

## Testing Recommendations

- Add unit tests for managers and ViewModel logic; use mocking libraries like MockK for Android
  components.
- Add instrumentation tests to verify lifecycle behavior and UI integration with real or simulated
  sensors.
- Test error handling paths from `ManagerErrorModel`.

---

## Securing the Application with ProGuard/R8 Rules

Add the following to `proguard-rules.pro` to avoid obfuscation of the SDK public API:

```proguard
-keep class com.github.adhamkhwaldeh.userBehaviorSDK.** { *; }
```

---

## Documentation Generation

The project uses KDoc and Dokka to generate documentation. To generate HTML docs for the SDK module:

```bash
./gradlew :UserBehaviorSDK:dokkaHtml
```

Adjust task names as configured in the module Gradle files.

---

## Code Conventions

- Use `detekt` and `ktlint` for code style.
- Keep public APIs stable and well-documented with KDoc.

---

## Areas for Enhancement

- Add more integration examples (geolocation, activity recognition).
- Improve CI with detekt/ktlint checks and unit/instrumentation test runs.
- Add examples for analytics / crash reporting integration.

---

## Common Errors & Troubleshooting

- AGP vs Compose dependency mismatch: some Compose libs require newer AGP. Pin `activity-compose` or
  upgrade AGP.
- Koin DI issues: ensure `startKoin { androidContext(...) }` runs in your `Application` and that
  `SampleApp` is registered in the manifest.
- `getKoin().get` / `androidContext(this)` not found from Java: prefer Kotlin for Koin DSL usage or
  use the Java-compatible Koin API.

---

## FAQs

Q: Where do I register activities?
A: Activities are registered in `app/src/main/AndroidManifest.xml`.

Q: How do I get sensor events in Compose?
A: Use `CoroutineViewModel` that exposes StateFlow, then collect via `collectAsState()` in your
composable.

---

## Support

Open an issue on the repository: https://github.com/adhamkhwaldeh/UserBehaviorSDK/issues

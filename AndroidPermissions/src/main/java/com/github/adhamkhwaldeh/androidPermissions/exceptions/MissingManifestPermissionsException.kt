package com.github.adhamkhwaldeh.androidPermissions.exceptions

/** The host app must declare [missingPermissions] before requesting them at runtime. */
class MissingManifestPermissionsException(
    val missingPermissions: List<String>,
) : IllegalStateException(
    "Missing <uses-permission> declarations in the app manifest: ${missingPermissions.joinToString()}",
)

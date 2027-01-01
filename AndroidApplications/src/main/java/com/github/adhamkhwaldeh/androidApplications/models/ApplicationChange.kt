package com.github.adhamkhwaldeh.androidApplications.models

import android.content.pm.ApplicationInfo

/** The original Android package action and package name. */
data class ApplicationChange(val packageName: String, val action: String)

sealed interface ApplicationsState {
    data class Success(val applications: List<ApplicationInfo>) : ApplicationsState
    data class Error(val exception: Exception) : ApplicationsState
}

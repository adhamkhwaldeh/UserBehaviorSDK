package com.behaviosec.android.sample.activities

import android.Manifest.permission.READ_CONTACTS
import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.behaviosec.android.sample.R
import com.github.adhamkhwaldeh.androidContact.getContactManager
import com.github.adhamkhwaldeh.androidPermissions.exceptions.MissingManifestPermissionsException
import com.github.adhamkhwaldeh.androidPermissions.getFileAccessManager
import com.github.adhamkhwaldeh.androidPermissions.getPermissionManager
import com.github.adhamkhwaldeh.androidPermissions.models.AndroidPermission
import com.github.adhamkhwaldeh.androidPermissions.models.FileAccessResult
import com.github.adhamkhwaldeh.userBehaviorSDK.UserBehaviorCoreSDK
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.get
import org.koin.core.parameter.parametersOf
import java.io.IOException

class AndroidPermissionsActivity : ComponentActivity() {
    private val sdk by lazy { get<UserBehaviorCoreSDK> { parametersOf(application) } }
    private val permissions by lazy { sdk.getPermissionManager() }
    private val fileAccess by lazy { sdk.getFileAccessManager() }
    private val contacts by lazy { sdk.getContactManager() }
    private var grants by mutableStateOf<Map<AndroidPermission, Boolean>>(emptyMap())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PermissionsShowcase()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshGrants()
    }

    private fun refreshGrants() {
        grants = permissions.hasPermissions(mediaSamples.map { (permission, _) -> permission }).toMap()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun PermissionsShowcase() {
        var permissionError by rememberSaveable { mutableStateOf<String?>(null) }
        var documentStatus by rememberSaveable { mutableStateOf(R.string.permissions_document_prompt) }
        var checkingDocument by remember { mutableStateOf(false) }
        var loadingContacts by remember { mutableStateOf(false) }
        var contactsStatus by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        val loadContacts: () -> Unit = {
            loadingContacts = true
            contactsStatus = null
            scope.launch {
                try {
                    val count = withContext(Dispatchers.IO) { contacts.loadContacts().size }
                    contactsStatus = resources.getQuantityString(R.plurals.contacts_loaded, count, count)
                } catch (_: SecurityException) {
                    contactsStatus = getString(R.string.contacts_permission_denied)
                } catch (_: IOException) {
                    contactsStatus = getString(R.string.contacts_load_failed)
                } finally {
                    loadingContacts = false
                }
            }
        }
        val requestContacts = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) loadContacts()
            else contactsStatus = getString(R.string.contacts_permission_denied)
        }
        val requestMedia = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { refreshGrants() }
        val openDocument = rememberLauncherForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            when (val selection = fileAccess.parseOpenFileResult(result.resultCode, result.data)) {
                FileAccessResult.Cancelled -> documentStatus = R.string.permissions_document_cancelled
                FileAccessResult.InvalidResult -> documentStatus = R.string.permissions_document_invalid
                is FileAccessResult.Selected -> {
                    checkingDocument = true
                    scope.launch {
                        documentStatus = withContext(Dispatchers.IO) {
                            try {
                                if (fileAccess.hasReadPermission(selection.uri)) {
                                    fileAccess.openInputStream(selection.uri).use { it.read() }
                                    R.string.permissions_document_read
                                } else {
                                    R.string.permissions_document_no_grant
                                }
                            } catch (_: IOException) {
                                R.string.permissions_document_unreadable
                            } catch (_: SecurityException) {
                                R.string.permissions_document_no_grant
                            }
                        }
                        checkingDocument = false
                    }
                }
            }
        }

        Scaffold(
            topBar = { TopAppBar(title = { Text(stringResource(R.string.android_permissions_showcase)) }) },
        ) { insets ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(insets)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.permissions_shared_media), style = MaterialTheme.typography.titleLarge)
                for ((permission, label) in mediaSamples) {
                    val names = permissions.getPermissionNames(permission)
                    val status = when {
                        names.isEmpty() -> R.string.permissions_unsupported
                        grants[permission] == true -> R.string.permissions_granted
                        else -> R.string.permissions_not_granted
                    }
                    Text(
                        stringResource(R.string.permissions_sample_status, stringResource(label), stringResource(status)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (names.isNotEmpty()) {
                        Text(names.joinToString("\n"), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (names.isNotEmpty() && permission != AndroidPermission.AccessSelectedMedia) {
                        val requestLabel = when (permission) {
                            AndroidPermission.AccessPhotos -> R.string.permissions_request_photos
                            AndroidPermission.AccessVideos -> R.string.permissions_request_videos
                            AndroidPermission.AccessAudio -> R.string.permissions_request_audio
                            else -> R.string.permissions_request_photos_and_videos
                        }
                        Button(onClick = {
                            permissionError = null
                            try {
                                permissions.requestPermission(permission) { requestMedia.launch(it) }
                            } catch (error: MissingManifestPermissionsException) {
                                permissionError = error.message
                            }
                        }) {
                            Text(stringResource(requestLabel))
                        }
                    }
                }
                permissionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                HorizontalDivider()
                Text(stringResource(R.string.permissions_document), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(if (checkingDocument) R.string.permissions_document_checking else documentStatus))
                Button(
                    enabled = !checkingDocument,
                    onClick = {
                        try {
                            openDocument.launch(fileAccess.createOpenFileIntent())
                        } catch (_: ActivityNotFoundException) {
                            documentStatus = R.string.permissions_document_picker_unavailable
                        }
                    },
                ) {
                    Text(stringResource(R.string.permissions_document_choose))
                }
                HorizontalDivider()
                Text(stringResource(R.string.contacts_title), style = MaterialTheme.typography.titleLarge)
                contactsStatus?.let { Text(it) }
                Button(
                    enabled = !loadingContacts,
                    onClick = {
                        if (contacts.hasReadPermission()) loadContacts()
                        else requestContacts.launch(READ_CONTACTS)
                    },
                ) {
                    Text(stringResource(if (loadingContacts) R.string.contacts_loading else R.string.contacts_load))
                }
            }
        }
    }

    private companion object {
        val mediaSamples = listOf(
            AndroidPermission.AccessPhotos to R.string.permissions_photos,
            AndroidPermission.AccessVideos to R.string.permissions_videos,
            AndroidPermission.AccessAudio to R.string.permissions_audio,
            AndroidPermission.AccessFile to R.string.permissions_photos_and_videos,
            AndroidPermission.AccessSelectedMedia to R.string.permissions_selected_media,
        )
    }
}

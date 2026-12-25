/*
 * Copyright 2026 Alexandr
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.adm.lite.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.adm.lite.BuildConfig
import com.adm.lite.R
import com.adm.lite.data.prefs.AppSettings
import com.adm.lite.data.prefs.TIMEOUT_RANGE_MS
import com.adm.lite.ldap.cnFromDn
import com.adm.lite.ldap.parseCertificates
import com.adm.lite.ui.common.BackButton
import com.adm.lite.ui.common.MaxContentWidth
import com.adm.lite.ui.common.SectionTitle
import com.adm.lite.ui.common.screenBarColors
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.update.UpdateDialog
import com.adm.lite.ui.update.UpdateViewModel
import java.io.IOException
import java.security.cert.CertificateException
import java.text.DateFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    factory: ViewModelProvider.Factory,
    viewModel: SettingsViewModel = viewModel(factory = factory),
    updateViewModel: UpdateViewModel = viewModel(factory = factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenColor,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { BackButton(onBack) },
                colors = screenBarColors(),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .padding(start = 16.dp, end = 16.dp, bottom = 32.dp)
            ) {
                SecuritySection(state, viewModel, snackbar)
                NetworkSection(state, viewModel)
                DataSection(viewModel, snackbar)
                AboutSection(updateViewModel, snackbar)
            }
        }
    }
}

/** A dangerous setting waiting for confirmation. */
private class Confirmation(val title: Int, val text: Int, val apply: () -> Unit)

@Composable
private fun SecuritySection(state: AppSettings, viewModel: SettingsViewModel, snackbar: SnackbarHostState) {
    var confirmation by remember { mutableStateOf<Confirmation?>(null) }

    SectionTitle(R.string.settings_security)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        // Only the change that weakens protection asks for confirmation.
        SwitchRow(R.string.settings_secure_channel, state.requireSecureChannelForPassword, 0) { enable ->
            if (enable) {
                viewModel.setRequireSecureChannel(true)
            } else {
                confirmation = Confirmation(
                    R.string.settings_secure_channel, R.string.settings_secure_channel_warning
                ) { viewModel.setRequireSecureChannel(false) }
            }
        }
        SwitchRow(R.string.settings_trust_all, state.trustAllCertificates, 1) { enable ->
            if (enable) {
                confirmation = Confirmation(
                    R.string.settings_trust_all, R.string.settings_trust_all_warning
                ) { viewModel.setTrustAllCertificates(true) }
            } else {
                viewModel.setTrustAllCertificates(false)
            }
        }
        CertificateRow(state.customCaPem, viewModel, snackbar)
    }

    confirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text(stringResource(pending.title)) },
            text = { Text(stringResource(pending.text)) },
            confirmButton = {
                TextButton(onClick = {
                    pending.apply()
                    confirmation = null
                }) {
                    Text(
                        text = stringResource(
                            if (pending.title == R.string.settings_trust_all) R.string.action_toggle_enable
                            else R.string.action_toggle_disable
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, index: Int, onCheckedChange: (Boolean) -> Unit) {
    SegmentedListItem(
        colors = segmentColors(),
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = ListItemDefaults.segmentedShapes(index, 3),
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.semantics { role = Role.Switch }
    ) {
        Text(stringResource(label))
    }
}

@Composable
private fun CertificateRow(pem: String?, viewModel: SettingsViewModel, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val invalid = stringResource(R.string.settings_ca_invalid)

    suspend fun save(bytes: ByteArray) {
        viewModel.setCaCertificate(bytes).onFailure { snackbar.showSnackbar(invalid) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    save(context.contentResolver.readAll(uri))
                } catch (e: IOException) {
                    snackbar.showSnackbar(e.message ?: invalid)
                }
            }
        }
    }

    SegmentedListItem(
        colors = segmentColors(),
        shapes = ListItemDefaults.segmentedShapes(2, 3),
        supportingContent = {
            Column {
                Text(if (pem == null) stringResource(R.string.settings_ca_none) else describeCertificates(pem))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Certificates come with all kinds of MIME types, so the picker shows every file.
                    TextButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Text(stringResource(R.string.settings_ca_file))
                    }
                    TextButton(onClick = {
                        scope.launch {
                            val text = clipboard.getClipEntry()?.clipData?.getItemAt(0)?.coerceToText(context)
                            save(text?.toString().orEmpty().toByteArray())
                        }
                    }) {
                        Text(stringResource(R.string.settings_ca_paste))
                    }
                    if (pem != null) {
                        TextButton(onClick = viewModel::removeCaCertificate) {
                            Text(stringResource(R.string.settings_ca_remove), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    ) {
        Text(stringResource(R.string.settings_custom_ca))
    }
}

@Composable
private fun describeCertificates(pem: String): String {
    val certificates = remember(pem) {
        try {
            parseCertificates(pem.toByteArray())
        } catch (e: CertificateException) {
            emptyList()
        }
    }
    if (certificates.isEmpty()) return stringResource(R.string.settings_ca_invalid)
    val dates = DateFormat.getDateInstance(DateFormat.MEDIUM)
    return certificates.map {
        stringResource(R.string.settings_ca_until, cnFromDn(it.subjectX500Principal.name), dates.format(it.notAfter))
    }.joinToString("\n")
}

@Composable
private fun NetworkSection(state: AppSettings, viewModel: SettingsViewModel) {
    SectionTitle(R.string.settings_network)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        TimeoutRow(R.string.settings_connect_timeout, state.connectTimeoutMs, 0, viewModel::setConnectTimeout)
        TimeoutRow(R.string.settings_response_timeout, state.responseTimeoutMs, 1, viewModel::setResponseTimeout)
    }
}

@Composable
private fun TimeoutRow(label: Int, valueMs: Int, index: Int, onChange: (Int) -> Unit) {
    var seconds by remember(valueMs) { mutableFloatStateOf(valueMs / 1000f) }
    val name = stringResource(label)
    SegmentedListItem(
        colors = segmentColors(),
        shapes = ListItemDefaults.segmentedShapes(index, 2),
        trailingContent = { Text(stringResource(R.string.settings_seconds, seconds.roundToInt())) },
        supportingContent = {
            Slider(
                value = seconds,
                onValueChange = { seconds = it },
                onValueChangeFinished = { onChange(seconds.roundToInt() * 1000) },
                valueRange = TIMEOUT_RANGE_MS.first / 1000f..TIMEOUT_RANGE_MS.last / 1000f,
                modifier = Modifier.semantics { contentDescription = name }
            )
        }
    ) {
        Text(name)
    }
}

@Composable
private fun DataSection(viewModel: SettingsViewModel, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val resources = LocalResources.current

    /** Runs [block] and shows the message it returns, or [errorRes] with the reason. */
    fun run(errorRes: Int, block: suspend () -> String) {
        scope.launch {
            val message = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                resources.getString(errorRes, e.message ?: e.javaClass.simpleName)
            }
            snackbar.showSnackbar(message)
        }
    }

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            run(R.string.export_error) {
                resolver.writeAll(uri, viewModel.exportData().toJson().toByteArray())
                resources.getString(R.string.export_success)
            }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            run(R.string.import_error) {
                val result = viewModel.importData(String(resolver.readAll(uri))).getOrThrow()
                resources.getString(
                    if (result.skippedUnsafe) R.string.import_skipped_unsafe else R.string.import_success,
                    result.servers
                )
            }
        }
    }

    SectionTitle(R.string.settings_data)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SegmentedListItem(
            colors = segmentColors(),
            onClick = { exporter.launch("adm_backup.json") },
            shapes = ListItemDefaults.segmentedShapes(0, 2),
            supportingContent = { Text(stringResource(R.string.settings_export_hint)) }
        ) {
            Text(stringResource(R.string.settings_export))
        }
        SegmentedListItem(
            colors = segmentColors(),
            // Many file managers do not know the JSON type and would grey the backup out.
            onClick = { importer.launch(arrayOf("*/*")) },
            shapes = ListItemDefaults.segmentedShapes(1, 2),
            supportingContent = { Text(stringResource(R.string.settings_import_hint)) }
        ) {
            Text(stringResource(R.string.settings_import))
        }
    }
}

@Composable
private fun AboutSection(viewModel: UpdateViewModel, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var checking by remember { mutableStateOf(false) }

    SectionTitle(R.string.settings_about)
    SegmentedListItem(
        colors = segmentColors(),
        enabled = !checking,
        onClick = {
            checking = true
            scope.launch {
                val result = viewModel.check()
                checking = false
                // A found update is shown by the dialog below.
                result.fold(
                    onSuccess = { if (it == null) snackbar.showSnackbar(resources.getString(R.string.update_none)) },
                    onFailure = { snackbar.showSnackbar(resources.getString(R.string.update_error, it.message)) }
                )
            }
        },
        shapes = ListItemDefaults.segmentedShapes(0, 1),
        supportingContent = {
            Text(
                if (checking) stringResource(R.string.update_checking)
                else stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)
            )
        }
    ) {
        Text(stringResource(R.string.update_check))
    }
    UpdateDialog(viewModel)
}

private suspend fun ContentResolver.readAll(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Cannot read file")
}

private suspend fun ContentResolver.writeAll(uri: Uri, bytes: ByteArray) = withContext(Dispatchers.IO) {
    // "wt" truncates: overwriting a longer backup must not leave its tail behind.
    openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("Cannot write file")
}

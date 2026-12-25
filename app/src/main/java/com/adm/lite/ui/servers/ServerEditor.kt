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

package com.adm.lite.ui.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.adm.lite.R
import com.adm.lite.model.AdServer
import com.adm.lite.model.TlsMode
import com.adm.lite.ui.common.MaxContentWidth
import com.adm.lite.ui.common.PasswordField
import com.adm.lite.ui.common.WarningCard
import com.adm.lite.ui.common.screenBarColors
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors

@Composable
internal fun ServerEditor(
    server: AdServer,
    state: ServersViewModel.UiState,
    viewModel: ServersViewModel
) {
    var password by remember { mutableStateOf("") }
    val save = { viewModel.save(password) }

    Scaffold(
        containerColor = screenColor,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (server.id == 0L) R.string.server_add else R.string.server_edit),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = viewModel::cancelEdit) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_cancel))
                    }
                },
                // Always reachable, whatever the screen height and the keyboard.
                actions = {
                    Button(
                        onClick = save,
                        shapes = ButtonDefaults.shapes(),
                        enabled = !state.saving,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(stringResource(R.string.server_save))
                    }
                },
                colors = screenBarColors()
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.saveError?.let { WarningCard(it) }

                Field("name", server.name, R.string.server_name, state, viewModel, technical = false)
                Field("host", server.host, R.string.server_host, state, viewModel, placeholder = "dc01.corp.local")
                TlsModePicker(server.tlsMode) { viewModel.updateField("tlsMode", it.name) }
                if (server.tlsMode == TlsMode.PLAIN) {
                    WarningCard(stringResource(R.string.plain_text_warning))
                }
                PortField(server, state.fieldErrors["port"]) { viewModel.updateField("port", it) }
                Field("baseDn", server.baseDn, R.string.server_base_dn, state, viewModel, placeholder = "DC=corp,DC=local")
                Field(
                    "bindDn", server.bindDn, R.string.server_bind_dn, state, viewModel,
                    hint = stringResource(R.string.server_login_hint)
                )
                SegmentedListItem(
                    colors = segmentColors(),
                    checked = server.rememberPassword,
                    onCheckedChange = { viewModel.updateField("rememberPassword", it.toString()) },
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    trailingContent = { Switch(checked = server.rememberPassword, onCheckedChange = null) },
                    modifier = Modifier.semantics { role = Role.Switch }
                ) {
                    Text(stringResource(R.string.server_remember_password))
                }
                if (server.rememberPassword) {
                    val error = state.fieldErrors["password"]
                    PasswordField(
                        value = password,
                        onValueChange = { password = it },
                        label = stringResource(R.string.server_password_placeholder),
                        supportingText = when {
                            error != null -> stringResource(error)
                            state.passwordStored -> stringResource(R.string.server_password_keep)
                            else -> null
                        },
                        isError = error != null,
                        onImeAction = save
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(
    key: String,
    value: String,
    label: Int,
    state: ServersViewModel.UiState,
    viewModel: ServersViewModel,
    placeholder: String? = null,
    hint: String? = null,
    technical: Boolean = true
) {
    val error = state.fieldErrors[key]
    val supporting = error?.let { stringResource(it) } ?: hint
    OutlinedTextField(
        value = value,
        onValueChange = { viewModel.updateField(key, it) },
        label = { Text(stringResource(label)) },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        isError = error != null,
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = if (technical) {
            // Addresses and DNs must not be auto-corrected or capitalised.
            KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
        } else {
            KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
        },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun TlsModePicker(selected: TlsMode, onSelect: (TlsMode) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.server_tls_mode),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            TlsMode.entries.forEachIndexed { index, mode ->
                ToggleButton(
                    checked = mode == selected,
                    onCheckedChange = { onSelect(mode) },
                    shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        TlsMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceBright
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { role = Role.RadioButton }
                ) {
                    Text(mode.label, maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortField(server: AdServer, error: Int?, onPortChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val presets = listOf(
        "${server.tlsMode.label} (${server.tlsMode.defaultPort})" to server.tlsMode.defaultPort,
        "Global Catalog (${server.tlsMode.globalCatalogPort})" to server.tlsMode.globalCatalogPort
    )
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = if (server.port == 0) "" else server.port.toString(),
            onValueChange = onPortChange,
            label = { Text(stringResource(R.string.server_port)) },
            supportingText = error?.let { { Text(stringResource(it)) } },
            isError = error != null,
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(
                    expanded = expanded,
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            presets.forEach { (label, port) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onPortChange(port.toString())
                        expanded = false
                    }
                )
            }
        }
    }
}

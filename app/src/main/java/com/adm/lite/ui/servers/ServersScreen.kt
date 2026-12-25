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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.adm.lite.R
import com.adm.lite.model.AdServer
import com.adm.lite.model.TlsMode
import com.adm.lite.ui.common.EmptyState
import com.adm.lite.ui.common.IconBadge
import com.adm.lite.ui.common.MaxContentWidth
import com.adm.lite.ui.common.StatusLabel
import com.adm.lite.ui.common.screenBarColors
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.theme.DnsIcon

@Composable
fun ServersScreen(
    onServerClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    factory: ViewModelProvider.Factory,
    viewModel: ServersViewModel = viewModel(factory = factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val editing = uiState.editing
    if (editing != null) {
        BackHandler(onBack = viewModel::cancelEdit)
        ServerEditor(server = editing, state = uiState, viewModel = viewModel)
    } else {
        ServerList(
            servers = uiState.servers,
            onServerClick = onServerClick,
            onSettingsClick = onSettingsClick,
            onCreate = viewModel::startCreate,
            onEdit = viewModel::startEdit,
            onDelete = viewModel::delete
        )
    }
}

@Composable
private fun ServerList(
    servers: List<AdServer>?,
    onServerClick: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    onCreate: () -> Unit,
    onEdit: (AdServer) -> Unit,
    onDelete: (AdServer) -> Unit
) {
    var serverToDelete by remember { mutableStateOf<AdServer?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenColor,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.nav_servers)) },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings_title))
                    }
                },
                colors = screenBarColors(),
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.server_add)) },
                // Screen readers get the label from the icon, this button hides its text from them.
                icon = { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.server_add)) },
                onClick = onCreate
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = MaxContentWidth),
                // The bottom gap keeps the last row clear of the button.
                contentPadding = padding + PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                // Inside the list, not behind it: covered content is invisible to screen readers.
                if (servers != null && servers.isEmpty()) {
                    item {
                        EmptyState(
                            icon = DnsIcon,
                            title = stringResource(R.string.server_empty_title),
                            text = stringResource(R.string.server_empty_text)
                        )
                    }
                }
                itemsIndexed(servers.orEmpty(), key = { _, server -> server.id }) { index, server ->
                    SegmentedListItem(
                        colors = segmentColors(),
                        onClick = { onServerClick(server.id) },
                        shapes = ListItemDefaults.segmentedShapes(index, servers.orEmpty().size),
                        leadingContent = { IconBadge(DnsIcon) },
                        supportingContent = {
                            Text("${server.host}:${server.port}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        overlineContent = { TlsLabel(server.tlsMode) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { onEdit(server) }) {
                                    Icon(Icons.Default.Edit, stringResource(R.string.server_edit))
                                }
                                IconButton(onClick = { serverToDelete = server }) {
                                    Icon(Icons.Default.Delete, stringResource(R.string.server_delete))
                                }
                            }
                        },
                        modifier = Modifier.animateItem()
                    ) {
                        Text(server.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    serverToDelete?.let { server ->
        AlertDialog(
            onDismissRequest = { serverToDelete = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text(stringResource(R.string.server_delete)) },
            text = { Text(stringResource(R.string.server_delete_confirm, server.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(server)
                    serverToDelete = null
                }) {
                    Text(stringResource(R.string.server_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { serverToDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

/** Unencrypted servers stand out in the error colour. */
@Composable
fun TlsLabel(mode: TlsMode) {
    if (mode == TlsMode.PLAIN) {
        StatusLabel(
            text = mode.label,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    } else {
        StatusLabel(mode.label)
    }
}

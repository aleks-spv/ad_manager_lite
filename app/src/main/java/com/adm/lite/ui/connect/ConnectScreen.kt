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

package com.adm.lite.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.adm.lite.R
import com.adm.lite.model.AdServer
import com.adm.lite.model.ConnectionState
import com.adm.lite.model.TlsMode
import com.adm.lite.ui.common.BackButton
import com.adm.lite.ui.common.ErrorCard
import com.adm.lite.ui.common.MaxContentWidth
import com.adm.lite.ui.common.PasswordField
import com.adm.lite.ui.common.WarningCard
import com.adm.lite.ui.common.screenBarColors
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.servers.TlsLabel

@Composable
fun ConnectScreen(
    serverId: Long,
    onConnected: () -> Unit,
    onBack: () -> Unit,
    factory: ViewModelProvider.Factory,
    viewModel: ConnectViewModel = viewModel(factory = factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    // When connect() succeeds, navigate to users screen (only once, not on back navigation)
    LaunchedEffect(uiState.shouldNavigateToUsers) {
        if (uiState.shouldNavigateToUsers) {
            viewModel.consumeNavigation()
            onConnected()
        }
    }

    LaunchedEffect(serverId) {
        viewModel.load(serverId)
    }

    // The bar appears together with the server, a moment after the database answers.
    val server = uiState.server
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = screenColor,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(server?.name.orEmpty()) },
                subtitle = { Text(statusText(uiState.connectionState)) },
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
                .imePadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            if (server != null) {
                Column(
                    modifier = Modifier
                        .widthIn(max = MaxContentWidth)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    (uiState.connectionState as? ConnectionState.Failed)?.let { ErrorCard(it.error) }
                    ServerInfo(server)
                    if (server.tlsMode == TlsMode.PLAIN) {
                        WarningCard(stringResource(R.string.plain_text_warning))
                    }
                    if (uiState.connectionState is ConnectionState.Connected) {
                        ConnectedActions(onOpen = onConnected, onDisconnect = viewModel::disconnect)
                    } else {
                        SignIn(uiState = uiState, onConnect = viewModel::connect)
                    }
                }
            }
        }
    }
}

@Composable
private fun statusText(state: ConnectionState): String = when (state) {
    is ConnectionState.Disconnected -> stringResource(R.string.connect_status_disconnected)
    is ConnectionState.Connecting -> stringResource(R.string.connect_status_connecting)
    is ConnectionState.Connected -> stringResource(R.string.connect_status_connected, state.boundAs)
    is ConnectionState.Failed -> stringResource(R.string.connect_status_failed)
}

@Composable
private fun ServerInfo(server: AdServer) {
    val rows = listOf(
        R.string.server_host to "${server.host}:${server.port}",
        R.string.server_base_dn to server.baseDn,
        R.string.server_bind_dn to server.bindDn
    )
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, (label, value) ->
            SegmentedListItem(
                colors = segmentColors(),
                shapes = ListItemDefaults.segmentedShapes(index, rows.size),
                overlineContent = { Text(stringResource(label)) },
                trailingContent = if (index == 0) { { TlsLabel(server.tlsMode) } } else null
            ) {
                Text(value)
            }
        }
    }
}

@Composable
private fun SignIn(uiState: ConnectViewModel.ConnectUiState, onConnect: (String) -> Unit) {
    var password by remember { mutableStateOf("") }
    val connecting = uiState.connectionState is ConnectionState.Connecting

    // Pre-fill password when saved password loads from credential store
    LaunchedEffect(uiState.savedPassword) {
        if (uiState.savedPassword != null && password.isEmpty()) {
            password = uiState.savedPassword
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PasswordField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(R.string.connect_password),
            supportingText = if (uiState.credentialsLost) {
                stringResource(R.string.error_credentials_reentered)
            } else {
                null
            },
            isError = uiState.credentialsLost,
            enabled = !connecting,
            imeAction = ImeAction.Go,
            onImeAction = { if (password.isNotEmpty()) onConnect(password) }
        )
        Button(
            onClick = { onConnect(password) },
            shapes = ButtonDefaults.shapes(),
            enabled = !connecting && password.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            Text(stringResource(if (connecting) R.string.connect_status_connecting else R.string.connect_bind))
        }
        if (connecting) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ConnectedActions(onOpen: () -> Unit, onDisconnect: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onOpen,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.connect_open_users))
        }
        OutlinedButton(
            onClick = onDisconnect,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.connect_disconnect))
        }
    }
}

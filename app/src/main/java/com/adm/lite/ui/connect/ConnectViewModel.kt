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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adm.lite.data.repo.ServerRepository
import com.adm.lite.ldap.LdapSession
import com.adm.lite.model.AdServer
import com.adm.lite.model.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ConnectViewModel(
    private val serverRepository: ServerRepository,
    private val session: LdapSession
) : ViewModel() {

    data class ConnectUiState(
        val server: AdServer? = null,
        /** State of the shared session as seen by [server]: another server's session does not count. */
        val connectionState: ConnectionState = ConnectionState.Disconnected,
        val savedPassword: String? = null,
        val credentialsLost: Boolean = false,
        val shouldNavigateToUsers: Boolean = false
    )

    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    fun load(serverId: Long) {
        // LaunchedEffect calls this again after rotation and when coming back to the screen.
        if (_uiState.value.server?.id == serverId) return
        viewModelScope.launch {
            val server = serverRepository.get(serverId) ?: return@launch
            val savedPassword = if (server.rememberPassword) serverRepository.savedPassword(serverId) else null
            _uiState.update {
                it.copy(
                    server = server,
                    savedPassword = savedPassword,
                    // rememberPassword is set but the stored blob was unreadable
                    // and has been cleared — the user must type the password again.
                    credentialsLost = server.rememberPassword && savedPassword == null
                )
            }
            session.state.collect { showSessionState(serverId) }
        }
    }

    private fun showSessionState(serverId: Long) {
        val own = if (session.currentServerId == serverId) session.state.value else ConnectionState.Disconnected
        _uiState.update { it.copy(connectionState = own) }
    }

    fun connect(password: String) {
        val server = _uiState.value.server ?: return
        if (_uiState.value.connectionState is ConnectionState.Connecting) return
        _uiState.update { it.copy(connectionState = ConnectionState.Connecting) }
        viewModelScope.launch {
            val result = session.bind(server, password)
            showSessionState(server.id)
            if (result.isSuccess) {
                _uiState.update { it.copy(shouldNavigateToUsers = true) }
            }
        }
    }

    fun consumeNavigation() {
        _uiState.update { it.copy(shouldNavigateToUsers = false) }
    }

    fun disconnect() {
        viewModelScope.launch {
            session.disconnect()
        }
    }
}

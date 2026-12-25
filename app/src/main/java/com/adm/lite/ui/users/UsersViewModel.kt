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

package com.adm.lite.ui.users

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adm.lite.data.repo.DirectoryRepository
import com.adm.lite.ldap.LdapSession
import com.adm.lite.model.AdError
import com.adm.lite.model.AdUser
import com.adm.lite.model.ConnectionState
import com.adm.lite.model.toAdError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class UsersViewModel(
    private val directory: DirectoryRepository,
    private val session: LdapSession
) : ViewModel() {

    data class UsersUiState(
        val query: String = "",
        val loading: Boolean = true,
        val users: List<AdUser> = emptyList(),
        val selected: AdUser? = null,
        val error: AdError? = null,
        /** Paging cookie; not null while the server has more results. */
        val nextCookie: String? = null
    )

    private val _uiState = MutableStateFlow(UsersUiState())
    val uiState: StateFlow<UsersUiState> = _uiState.asStateFlow()

    /** The only running search. A new one replaces it, so a late answer never overwrites a newer one. */
    private var searchJob: Job? = null

    val serverId: Long get() = session.currentServerId
    val serverName: String get() = session.currentServerName.orEmpty()
    val isPlaintext: Boolean get() = session.isPlaintext

    init {
        searchJob = viewModelScope.launch {
            session.state.first { it is ConnectionState.Connected }
            load("")
        }
    }

    /** The text field stays responsive; the LDAP search starts once typing pauses. */
    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query, loading = true, error = null) }
        startSearch {
            delay(SEARCH_DEBOUNCE_MS)
            load(query)
        }
    }

    /** Fetches the next page using the cookie returned by the previous search. */
    fun loadMore() {
        val state = _uiState.value
        if (state.nextCookie == null || state.loading) return
        startSearch { load(state.query, state.users, state.nextCookie) }
    }

    /** Re-reads everything that is already on screen, not just the first page. */
    fun refreshUsers() {
        val state = _uiState.value
        startSearch { load(state.query, minCount = state.users.size) }
    }

    private fun startSearch(block: suspend () -> Unit) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch { block() }
    }

    private suspend fun load(
        query: String,
        loaded: List<AdUser> = emptyList(),
        cookie: String? = null,
        minCount: Int = 0
    ) {
        _uiState.update { it.copy(loading = true, error = null) }
        var users = loaded
        var next = cookie
        do {
            val (page, nextCookie) = directory.searchUsers(query.trim(), PAGE_SIZE, next).getOrElse { e ->
                _uiState.update { it.copy(loading = false, error = e.toAdError()) }
                return
            }
            users = users + page
            next = nextCookie?.ifEmpty { null }
        } while (next != null && users.size < minCount)

        val sorted = users.distinctBy { it.dn }.sortedBy { it.title.lowercase() }
        _uiState.update { state ->
            state.copy(
                loading = false,
                users = sorted,
                nextCookie = next,
                // Keep the open card in sync with fresh data; the DN changes after a rename.
                // Close it when the user is gone: its DN is stale and every action would fail.
                selected = state.selected?.let { sel ->
                    sorted.find {
                        it.dn == sel.dn || (sel.sAMAccountName != null && it.sAMAccountName == sel.sAMAccountName)
                    }
                }
            )
        }
    }

    fun selectUser(user: AdUser) {
        _uiState.update { it.copy(selected = user) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selected = null) }
    }

    private companion object {
        /** Page size requested from the directory server per LDAP search. */
        const val PAGE_SIZE = 500

        /** Idle time in ms before the typed query is sent to the directory server. */
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

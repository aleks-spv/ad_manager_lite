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

package com.adm.lite.ui.actions

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adm.lite.R
import com.adm.lite.data.repo.DirectoryRepository
import com.adm.lite.ldap.cnFromDn
import com.adm.lite.ldap.ops.AccountProperties
import com.adm.lite.ldap.ops.ChangePasswordUseCase
import com.adm.lite.ldap.ops.ModifyGroupsResult
import com.adm.lite.model.AdError
import com.adm.lite.model.AdGroup
import com.adm.lite.model.toAdError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class UserActionsViewModel(
    private val directory: DirectoryRepository
) : ViewModel() {

    sealed interface ActionResult {
        data object Idle : ActionResult
        data object InProgress : ActionResult
        data class Success(@StringRes val messageRes: Int) : ActionResult

        /** Some groups were updated and some were rejected. */
        data class PartialGroups(val applied: Int, val total: Int, val failedNames: String) : ActionResult
        data class Failure(val error: AdError) : ActionResult
    }

    data class GroupSearch(
        val loading: Boolean = false,
        val results: List<AdGroup> = emptyList(),
        val error: AdError? = null
    )

    private val _result = MutableStateFlow<ActionResult>(ActionResult.Idle)
    val result: StateFlow<ActionResult> = _result.asStateFlow()

    private val _accountProperties = MutableStateFlow<AccountProperties?>(null)
    val accountProperties: StateFlow<AccountProperties?> = _accountProperties.asStateFlow()

    private val _groupSearch = MutableStateFlow(GroupSearch())
    val groupSearch: StateFlow<GroupSearch> = _groupSearch.asStateFlow()

    private var groupSearchJob: Job? = null

    /** Runs one directory operation at a time and publishes its outcome to [result]. */
    private fun <T> perform(operation: suspend () -> Result<T>, onSuccess: (T) -> ActionResult) {
        if (_result.value is ActionResult.InProgress) return
        _result.value = ActionResult.InProgress
        viewModelScope.launch {
            _result.value = operation().fold(onSuccess) { ActionResult.Failure(it.toAdError()) }
        }
    }

    fun changePassword(serverId: Long, userDn: String, newPassword: String) = perform({
        directory.changePassword(
            serverId, userDn, ChangePasswordUseCase.Mode.ADMIN_RESET, null, newPassword
        )
    }) { ActionResult.Success(R.string.action_change_password_ok) }

    fun modifyGroups(userDn: String, addGroupDns: List<String>, removeGroupDns: List<String>) =
        perform({ directory.modifyGroups(userDn, addGroupDns, removeGroupDns) }, ::groupsOutcome)

    private fun groupsOutcome(result: ModifyGroupsResult): ActionResult {
        val firstError = result.failures.firstOrNull()?.second
        return when {
            firstError == null -> ActionResult.Success(R.string.action_groups_ok)
            result.appliedDns.isEmpty() -> ActionResult.Failure(firstError)
            else -> ActionResult.PartialGroups(
                applied = result.appliedDns.size,
                total = result.appliedDns.size + result.failures.size,
                failedNames = result.failures.joinToString { cnFromDn(it.first) }
            )
        }
    }

    fun editName(userDn: String, firstName: String?, lastName: String?) =
        perform({ directory.editName(userDn, firstName, lastName) }) {
            ActionResult.Success(R.string.action_rename_ok)
        }

    fun toggleEnabled(userDn: String, enable: Boolean) =
        perform({ directory.toggleAccountEnabled(userDn, enable) }) {
            ActionResult.Success(R.string.action_toggle_ok)
        }

    fun unlockAccount(userDn: String) = perform({ directory.unlockAccount(userDn) }) {
        ActionResult.Success(R.string.action_unlock_ok)
    }

    fun loadAccountProperties(userDn: String) = perform({ directory.getAccountProperties(userDn) }) {
        _accountProperties.value = it
        ActionResult.Idle
    }

    fun saveAccountProperties(userDn: String, properties: AccountProperties) =
        perform({ directory.setAccountProperties(userDn, properties) }) {
            ActionResult.Success(R.string.action_apply_ok)
        }

    fun resetAccountProperties() { _accountProperties.value = null }

    /** Forgets a finished result; a running operation stays, so a second one cannot start next to it. */
    fun resetResult() {
        _result.update { if (it is ActionResult.InProgress) it else ActionResult.Idle }
    }

    fun searchGroups(query: String) {
        groupSearchJob?.cancel()
        if (query.isBlank()) {
            _groupSearch.value = GroupSearch()
            return
        }
        _groupSearch.update { it.copy(loading = true, error = null) }
        groupSearchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            _groupSearch.value = directory.searchGroups(query.trim()).fold(
                onSuccess = { (groups, _) -> GroupSearch(results = groups.sortedBy { it.name.lowercase() }) },
                onFailure = { GroupSearch(error = it.toAdError()) }
            )
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}

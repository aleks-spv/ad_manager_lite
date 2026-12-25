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

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adm.lite.R
import com.adm.lite.model.AdUser
import com.adm.lite.ui.actions.AccountPropertiesDialog
import com.adm.lite.ui.actions.ActionDialog
import com.adm.lite.ui.actions.ChangePasswordDialog
import com.adm.lite.ui.actions.GroupsSheet
import com.adm.lite.ui.actions.RenameUserDialog
import com.adm.lite.ui.actions.UserActionsViewModel
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult

/** The dialog for [action]. It stays open until the directory accepts the change. */
@Composable
internal fun UserActionDialog(
    action: UserAction?,
    user: AdUser,
    serverId: Long,
    isPlaintext: Boolean,
    result: ActionResult,
    viewModel: UserActionsViewModel,
    onDismiss: () -> Unit
) {
    when (action) {
        UserAction.CHANGE_PASSWORD -> ChangePasswordDialog(
            result = result,
            isPlaintext = isPlaintext,
            onConfirm = { viewModel.changePassword(serverId, user.dn, it) },
            onDismiss = onDismiss
        )
        UserAction.GROUPS -> {
            val search by viewModel.groupSearch.collectAsStateWithLifecycle()
            GroupsSheet(
                currentGroups = user.groups,
                search = search,
                result = result,
                onSearch = viewModel::searchGroups,
                onApply = { add, remove -> viewModel.modifyGroups(user.dn, add, remove) },
                onDismiss = onDismiss
            )
        }
        UserAction.RENAME -> RenameUserDialog(
            currentFirstName = user.givenName.orEmpty(),
            currentLastName = user.sn.orEmpty(),
            result = result,
            onConfirm = { firstName, lastName -> viewModel.editName(user.dn, firstName, lastName) },
            onDismiss = onDismiss
        )
        UserAction.PROPERTIES -> {
            val properties by viewModel.accountProperties.collectAsStateWithLifecycle()
            LaunchedEffect(user.dn) {
                viewModel.resetAccountProperties()
                viewModel.loadAccountProperties(user.dn)
            }
            AccountPropertiesDialog(
                properties = properties,
                result = result,
                onReload = { viewModel.loadAccountProperties(user.dn) },
                onConfirm = { viewModel.saveAccountProperties(user.dn, it) },
                onDismiss = onDismiss
            )
        }
        UserAction.TOGGLE_ENABLED -> ActionDialog(
            title = stringResource(if (user.enabled) R.string.action_toggle_disable else R.string.action_toggle_enable),
            result = result,
            confirmText = stringResource(
                if (user.enabled) R.string.action_toggle_disable else R.string.action_toggle_enable
            ),
            onConfirm = { viewModel.toggleEnabled(user.dn, !user.enabled) },
            onDismiss = onDismiss
        ) {
            Text(
                stringResource(
                    if (user.enabled) R.string.action_confirm_disable else R.string.action_confirm_enable,
                    user.title
                )
            )
        }
        null -> Unit
    }
}

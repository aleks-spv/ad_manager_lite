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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.adm.lite.R
import com.adm.lite.ldap.ops.AccountProperties
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult
import com.adm.lite.ui.common.segmentColors

/** @param properties null while they are being read, or when reading failed */
@Composable
internal fun AccountPropertiesDialog(
    properties: AccountProperties?,
    result: ActionResult,
    onReload: () -> Unit,
    onConfirm: (AccountProperties) -> Unit,
    onDismiss: () -> Unit
) {
    var forceChange by rememberSaveable(properties) { mutableStateOf(properties?.forcePasswordChange == true) }
    var neverExpires by rememberSaveable(properties) { mutableStateOf(properties?.passwordNeverExpires == true) }
    val conflict = forceChange && neverExpires
    val edited = AccountProperties(forcePasswordChange = forceChange, passwordNeverExpires = neverExpires)

    ActionDialog(
        title = stringResource(R.string.action_account_properties),
        result = result,
        confirmEnabled = properties != null && edited != properties && !conflict,
        onConfirm = { onConfirm(edited) },
        onDismiss = onDismiss,
        onRetry = if (properties == null) onReload else null
    ) {
        if (properties != null) {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                SwitchRow(R.string.action_force_password_change, forceChange, 0) { forceChange = it }
                SwitchRow(R.string.action_password_never_expires, neverExpires, 1) { neverExpires = it }
            }
            if (conflict) {
                Text(
                    text = stringResource(R.string.error_password_never_expires_and_force),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, index: Int, onCheckedChange: (Boolean) -> Unit) {
    SegmentedListItem(
        colors = segmentColors(),
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = ListItemDefaults.segmentedShapes(index, 2),
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.semantics { role = Role.Switch }
    ) {
        Text(stringResource(label))
    }
}

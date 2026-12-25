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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.adm.lite.R
import com.adm.lite.model.AdUser
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult
import com.adm.lite.ui.common.ErrorCard
import com.adm.lite.ui.common.SectionTitle
import com.adm.lite.ui.common.WarningCard
import com.adm.lite.ui.common.rememberCopy
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.theme.BlockIcon
import com.adm.lite.ui.theme.ContentCopyIcon
import com.adm.lite.ui.theme.GroupIcon
import com.adm.lite.ui.theme.LockOpenIcon

enum class UserAction { CHANGE_PASSWORD, GROUPS, RENAME, PROPERTIES, TOGGLE_ENABLED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UserSheet(
    user: AdUser,
    enabled: Boolean,
    result: ActionResult,
    onAction: (UserAction) -> Unit,
    onUnlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val scroll = rememberScrollState()
    // The outcome is shown at the top, the button that caused it is at the bottom.
    LaunchedEffect(result) { if (result !is ActionResult.Idle) scroll.animateScrollTo(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        ),
        containerColor = screenColor
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
        ) {
            Header(user)
            when (result) {
                is ActionResult.InProgress -> LinearWavyProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                )
                is ActionResult.Failure -> ErrorCard(result.error, modifier = Modifier.padding(top = 16.dp))
                is ActionResult.PartialGroups -> WarningCard(
                    text = stringResource(
                        R.string.action_groups_partial_ok, result.applied, result.total, result.failedNames
                    ),
                    modifier = Modifier.padding(top = 16.dp)
                )
                is ActionResult.Idle, is ActionResult.Success -> Unit
            }
            Details(user)
            Actions(user, enabled, onAction, onUnlock)
        }
    }
}

@Composable
private fun Header(user: AdUser) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(user, size = 64.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = user.title,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }
            )
            UserStatus(user)
        }
    }
}

/** Every row copies its value on tap. */
@Composable
private fun Details(user: AdUser) {
    val copy = rememberCopy()
    val rows = listOf(
        R.string.users_login to user.sAMAccountName,
        R.string.users_upn to user.userPrincipalName,
        R.string.users_mail to user.mail
    ).mapNotNull { (label, value) -> value?.ifBlank { null }?.let { label to it } }
    if (rows.isEmpty()) return

    SectionTitle(R.string.users_section_details)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, (label, value) ->
            SegmentedListItem(
                colors = segmentColors(),
                onClick = { copy(value) },
                shapes = ListItemDefaults.segmentedShapes(index, rows.size),
                overlineContent = { Text(stringResource(label)) },
                trailingContent = { Icon(ContentCopyIcon, contentDescription = stringResource(R.string.action_copy)) }
            ) {
                Text(value)
            }
        }
    }
}

private class ActionRow(val icon: ImageVector, val title: Int, val onClick: () -> Unit)

@Composable
private fun Actions(user: AdUser, enabled: Boolean, onAction: (UserAction) -> Unit, onUnlock: () -> Unit) {
    val rows = listOfNotNull(
        if (user.lockedOut) ActionRow(LockOpenIcon, R.string.action_unlock_account, onUnlock) else null,
        ActionRow(Icons.Default.Lock, R.string.action_change_password) { onAction(UserAction.CHANGE_PASSWORD) },
        ActionRow(GroupIcon, R.string.users_groups) { onAction(UserAction.GROUPS) },
        ActionRow(Icons.Default.Edit, R.string.action_rename_user) { onAction(UserAction.RENAME) },
        ActionRow(Icons.Default.Settings, R.string.action_account_properties) { onAction(UserAction.PROPERTIES) },
        if (user.enabled) {
            ActionRow(BlockIcon, R.string.action_toggle_disable) { onAction(UserAction.TOGGLE_ENABLED) }
        } else {
            ActionRow(Icons.Default.CheckCircle, R.string.action_toggle_enable) { onAction(UserAction.TOGGLE_ENABLED) }
        }
    )

    SectionTitle(R.string.users_section_actions)
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { index, row ->
            SegmentedListItem(
                colors = segmentColors(),
                onClick = row.onClick,
                enabled = enabled,
                shapes = ListItemDefaults.segmentedShapes(index, rows.size),
                leadingContent = { Icon(row.icon, contentDescription = null) },
                trailingContent = if (row.icon === GroupIcon) { { Text(user.groups.size.toString()) } } else null
            ) {
                Text(stringResource(row.title))
            }
        }
    }
}

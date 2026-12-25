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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.adm.lite.R
import com.adm.lite.ldap.cnFromDn
import com.adm.lite.ldap.parentDn
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult
import com.adm.lite.ui.actions.UserActionsViewModel.GroupSearch
import com.adm.lite.ui.common.EmptyState
import com.adm.lite.ui.common.ErrorCard
import com.adm.lite.ui.common.rememberCopy
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.theme.ContentCopyIcon
import com.adm.lite.ui.theme.GroupIcon
import com.adm.lite.ui.users.SearchField

/** Membership of one user: untick to leave a group, search and tick to join one, then apply. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupsSheet(
    currentGroups: List<String>,
    search: GroupSearch,
    result: ActionResult,
    onSearch: (String) -> Unit,
    onApply: (add: List<String>, remove: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    // Groups whose tick differs from the current membership.
    var changed by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val copy = rememberCopy()
    LaunchedEffect(Unit) { onSearch(query) }

    val shown = if (query.isBlank()) {
        (currentGroups + (changed - currentGroups.toSet())).sortedBy { cnFromDn(it).lowercase() }
    } else {
        search.results.map { it.dn }
    }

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
                .fillMaxSize()
                .imePadding()
        ) {
            Text(
                text = stringResource(R.string.users_groups),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(start = 24.dp, bottom = 16.dp)
                    .semantics { heading() }
            )
            SearchField(
                query = query,
                onQueryChange = {
                    query = it
                    onSearch(it)
                },
                placeholder = stringResource(R.string.action_search_groups)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center
            ) {
                if (search.loading || result is ActionResult.InProgress) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            val error = (result as? ActionResult.Failure)?.error ?: search.error
            if (error != null) {
                ErrorCard(error, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                if (shown.isEmpty() && !search.loading && error == null) {
                    item {
                        EmptyState(
                            icon = GroupIcon,
                            title = stringResource(
                                if (query.isBlank()) R.string.groups_empty else R.string.groups_nothing_found
                            )
                        )
                    }
                }
                itemsIndexed(shown, key = { _, dn -> dn }) { index, dn ->
                    SegmentedListItem(
                        colors = segmentColors(),
                        checked = (dn in currentGroups) != (dn in changed),
                        onCheckedChange = { changed = if (dn in changed) changed - dn else changed + dn },
                        enabled = result !is ActionResult.InProgress,
                        shapes = ListItemDefaults.segmentedShapes(index, shown.size),
                        leadingContent = {
                            Checkbox(checked = (dn in currentGroups) != (dn in changed), onCheckedChange = null)
                        },
                        supportingContent = { Text(parentDn(dn)) },
                        trailingContent = {
                            IconButton(onClick = { copy(dn) }) {
                                Icon(ContentCopyIcon, contentDescription = stringResource(R.string.action_copy))
                            }
                        }
                    ) {
                        Text(cnFromDn(dn))
                    }
                }
            }
            Button(
                onClick = { onApply(changed.filter { it !in currentGroups }, changed.filter { it in currentGroups }) },
                shapes = ButtonDefaults.shapes(),
                enabled = changed.isNotEmpty() && result !is ActionResult.InProgress,
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Text(
                    if (changed.isEmpty()) {
                        stringResource(R.string.action_apply)
                    } else {
                        stringResource(R.string.action_apply_count, changed.size)
                    }
                )
            }
        }
    }
}

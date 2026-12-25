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

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.adm.lite.R
import com.adm.lite.model.AdUser
import com.adm.lite.ui.actions.UserActionsViewModel
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult
import com.adm.lite.ui.common.BackButton
import com.adm.lite.ui.common.EmptyState
import com.adm.lite.ui.common.ErrorCard
import com.adm.lite.ui.common.MaxContentWidth
import com.adm.lite.ui.common.StatusLabel
import com.adm.lite.ui.common.screenBarColors
import com.adm.lite.ui.common.screenColor
import com.adm.lite.ui.common.segmentColors
import com.adm.lite.ui.common.titleRes

@Composable
fun UsersScreen(
    onBack: () -> Unit,
    factory: ViewModelProvider.Factory,
    viewModel: UsersViewModel = viewModel(factory = factory),
    actionsViewModel: UserActionsViewModel = viewModel(factory = factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val result by actionsViewModel.result.collectAsStateWithLifecycle()
    var action by rememberSaveable { mutableStateOf<UserAction?>(null) }
    val context = LocalContext.current

    LaunchedEffect(result) {
        when (val r = result) {
            is ActionResult.Success -> {
                Toast.makeText(context, r.messageRes, Toast.LENGTH_SHORT).show()
                action = null
                actionsViewModel.resetResult()
                viewModel.refreshUsers()
            }
            is ActionResult.PartialGroups -> {
                action = null
                viewModel.refreshUsers()
            }
            is ActionResult.Failure -> if (viewModel.uiState.value.selected == null) {
                // The card was closed while the operation was still running.
                Toast.makeText(context, r.error.kind.titleRes, Toast.LENGTH_LONG).show()
                actionsViewModel.resetResult()
            }
            else -> Unit
        }
    }

    Scaffold(
        containerColor = screenColor,
        topBar = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_users)) },
                    subtitle = { Text(viewModel.serverName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { BackButton(onBack) },
                    colors = screenBarColors()
                )
                SearchField(uiState.query, viewModel::onQueryChange, stringResource(R.string.users_search_hint))
            }
        }
    ) { padding ->
        UserList(
            uiState = uiState,
            onRefresh = viewModel::refreshUsers,
            onLoadMore = viewModel::loadMore,
            onUserClick = {
                actionsViewModel.resetResult()
                viewModel.selectUser(it)
            },
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        )
    }

    uiState.selected?.let { user ->
        UserSheet(
            user = user,
            // Until the list is re-read, the DN on the card may be outdated.
            enabled = result !is ActionResult.InProgress && !uiState.loading,
            // An open dialog shows its own progress and errors.
            result = if (action == null) result else ActionResult.Idle,
            onAction = {
                actionsViewModel.resetResult()
                action = it
            },
            onUnlock = { actionsViewModel.unlockAccount(user.dn) },
            onDismiss = {
                action = null
                viewModel.clearSelection()
            }
        )
        UserActionDialog(
            action = action,
            user = user,
            serverId = viewModel.serverId,
            isPlaintext = viewModel.isPlaintext,
            result = result,
            viewModel = actionsViewModel,
            onDismiss = {
                actionsViewModel.resetResult()
                action = null
            }
        )
    }
}

@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceBright
) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_clear))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { focus.clearFocus() },
        modifier = modifier
            .widthIn(max = MaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    )
}

@Composable
private fun UserList(
    uiState: UsersViewModel.UsersUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onUserClick: (AdUser) -> Unit,
    modifier: Modifier = Modifier
) {
    val users = uiState.users
    val listState = rememberLazyListState()

    // Results of a new query start from the top; "load more" and refresh keep the position.
    var shownQuery by remember { mutableStateOf(uiState.query) }
    LaunchedEffect(users) {
        if (shownQuery != uiState.query) {
            shownQuery = uiState.query
            listState.scrollToItem(0)
        }
    }

    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.loading) { if (!uiState.loading) pulled = false }

    Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .widthIn(max = MaxContentWidth)
                .fillMaxWidth()
                .height(16.dp)
                .padding(horizontal = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.loading && !pulled) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        PullToRefreshBox(
            isRefreshing = pulled && uiState.loading,
            onRefresh = {
                pulled = true
                onRefresh()
            },
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = MaxContentWidth)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                uiState.error?.let { error ->
                    item(key = "error") {
                        ErrorCard(error, modifier = Modifier.padding(bottom = 12.dp), onRetry = onRefresh)
                    }
                }
                if (users.isEmpty() && !uiState.loading && uiState.error == null) {
                    item(key = "empty") {
                        EmptyState(Icons.Default.Search, stringResource(R.string.users_no_results))
                    }
                }
                itemsIndexed(users, key = { _, user -> user.dn }) { index, user ->
                    UserItem(user, ListItemDefaults.segmentedShapes(index, users.size), onUserClick)
                }
                if (uiState.nextCookie != null && users.isNotEmpty()) {
                    item(key = "more") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.users_truncated, users.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton(onClick = onLoadMore, enabled = !uiState.loading) {
                                Text(stringResource(R.string.users_load_more))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserItem(user: AdUser, shapes: ListItemShapes, onClick: (AdUser) -> Unit) {
    SegmentedListItem(
        colors = segmentColors(),
        onClick = { onClick(user) },
        shapes = shapes,
        leadingContent = { Avatar(user) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                user.sAMAccountName?.takeIf { it != user.title }?.let {
                    Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                UserStatus(user)
            }
        }
    ) {
        Text(user.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Nothing for a normal account; "Locked" is louder than "Disabled", because it needs attention. */
@Composable
internal fun UserStatus(user: AdUser) {
    if (user.enabled && !user.lockedOut) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!user.enabled) {
            StatusLabel(
                text = stringResource(R.string.users_disabled),
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (user.lockedOut) {
            StatusLabel(
                text = stringResource(R.string.users_locked),
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
internal fun Avatar(user: AdUser, size: Dp = 40.dp) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = if (user.enabled) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (user.enabled) colors.onPrimaryContainer else colors.onSurfaceVariant,
        // The name is right next to it, a screen reader does not need the initials.
        modifier = Modifier
            .size(size)
            .clearAndSetSemantics {}
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initials(user.title),
                style = if (size > 40.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall
            )
        }
    }
}

/** "Иванов Пётр Иванович" → "ИП", "svc-backup" → "S". */
internal fun initials(title: String): String =
    title.split(' ').filter { it.firstOrNull()?.isLetterOrDigit() == true }.take(2)
        .joinToString("") { it.take(1).uppercase() }

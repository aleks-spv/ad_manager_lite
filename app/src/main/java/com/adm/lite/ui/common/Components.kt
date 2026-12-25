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

package com.adm.lite.ui.common

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.adm.lite.R
import com.adm.lite.model.AdError
import com.adm.lite.ui.theme.VisibilityIcon
import com.adm.lite.ui.theme.VisibilityOffIcon
import kotlinx.coroutines.launch

/** Content never gets wider than this, so forms stay readable on tablets and in landscape. */
val MaxContentWidth = 640.dp

/** Background behind the segmented lists; the segments themselves use the brighter surface. */
val screenColor: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceContainer

@Composable
fun screenBarColors() = TopAppBarDefaults.topAppBarColors(
    containerColor = screenColor,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
)

/** The default segment is darker than the screen in the dark theme and looks like a hole in it. */
@Composable
fun segmentColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceBright
)

@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
    }
}

@Composable
fun SectionTitle(@StringRes text: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

/** Small coloured pill: "Disabled", "Locked", "LDAPS". */
@Composable
fun StatusLabel(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer
) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun IconBadge(
    icon: ImageVector,
    size: Dp = 40.dp,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Surface(shape = CircleShape, color = containerColor, contentColor = contentColor, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(size * 0.55f))
        }
    }
}

/** Icon, title and an optional explanation in place of missing content. */
@Composable
fun EmptyState(icon: ImageVector, title: String, modifier: Modifier = Modifier, text: String? = null) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconBadge(icon, size = 80.dp)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (text != null) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 320.dp)
            )
        }
    }
}

@Composable
fun WarningCard(text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Warning, contentDescription = null)
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Human-readable reason first; the raw server answer is one tap away and can be copied. */
@Composable
fun ErrorCard(
    error: AdError,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    var expanded by remember(error) { mutableStateOf(false) }
    val details = error.details()
    val copy = rememberCopy()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)
        ) {
            Text(stringResource(error.kind.titleRes), style = MaterialTheme.typography.titleSmall)
            if (expanded) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Row(modifier = Modifier.align(Alignment.End)) {
                if (expanded) {
                    ErrorCardButton(R.string.action_copy) { copy(details) }
                }
                if (details.isNotEmpty()) {
                    ErrorCardButton(
                        if (expanded) R.string.error_hide_details else R.string.error_show_details
                    ) { expanded = !expanded }
                }
                if (onRetry != null) ErrorCardButton(R.string.action_retry, onRetry)
            }
        }
    }
}

@Composable
private fun ErrorCardButton(@StringRes text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(stringResource(text), color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

/** Raw server answer plus the numeric codes an administrator can look up. */
fun AdError.details(): String = listOfNotNull(
    rawMessage?.trim()?.ifEmpty { null },
    resultCode?.let { "LDAP: $it" },
    hexData?.let { "AD: 0x$it" }
).joinToString("\n")

@get:StringRes
val AdError.Kind.titleRes: Int
    get() = when (this) {
        AdError.Kind.INVALID_CREDENTIALS -> R.string.error_invalid_credentials
        AdError.Kind.ACCOUNT_DISABLED -> R.string.error_account_disabled
        AdError.Kind.ACCOUNT_LOCKED -> R.string.error_account_locked
        AdError.Kind.PASSWORD_POLICY -> R.string.error_password_policy
        AdError.Kind.WRONG_OLD_PASSWORD -> R.string.error_wrong_old_password
        AdError.Kind.MUST_CHANGE_PASSWORD -> R.string.error_must_change_password
        AdError.Kind.INSUFFICIENT_RIGHTS -> R.string.error_insufficient_rights
        AdError.Kind.NOT_FOUND -> R.string.error_not_found
        AdError.Kind.ALREADY_EXISTS -> R.string.error_already_exists
        AdError.Kind.INSECURE_CHANNEL -> R.string.error_insecure_channel
        AdError.Kind.TIMEOUT -> R.string.error_timeout
        AdError.Kind.VALIDATION -> R.string.error_invalid_new_cn
        AdError.Kind.SERVER_MISMATCH -> R.string.error_server_mismatch
        AdError.Kind.NETWORK -> R.string.error_hint_network
        AdError.Kind.TLS -> R.string.error_hint_tls
        AdError.Kind.UNKNOWN -> R.string.error_unknown
    }

@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    enabled: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        supportingText = supportingText?.let { { Text(it) } },
        isError = isError,
        enabled = enabled,
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        // The password type also stops the keyboard from learning the text.
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions { if (onImeAction != null) onImeAction() else defaultKeyboardAction(imeAction) },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) VisibilityOffIcon else VisibilityIcon,
                    contentDescription = stringResource(R.string.connect_toggle_password_visibility)
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

/** Copies text to the clipboard; Android 13+ confirms it on its own, older versions need a hint. */
@Composable
fun rememberCopy(): (String) -> Unit {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return { text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.action_copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

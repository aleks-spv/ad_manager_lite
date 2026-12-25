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

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.adm.lite.R
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult

@Composable
internal fun RenameUserDialog(
    currentFirstName: String,
    currentLastName: String,
    result: ActionResult,
    onConfirm: (firstName: String?, lastName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var firstName by rememberSaveable { mutableStateOf(currentFirstName) }
    var lastName by rememberSaveable { mutableStateOf(currentLastName) }

    // A blank name means "leave as is" for the directory call, so clearing a filled one is an error.
    val firstCleared = firstName.isBlank() && currentFirstName.isNotBlank()
    val lastCleared = lastName.isBlank() && currentLastName.isNotBlank()
    val changed = firstName.trim() != currentFirstName || lastName.trim() != currentLastName

    ActionDialog(
        title = stringResource(R.string.action_rename_user),
        result = result,
        confirmEnabled = changed && !firstCleared && !lastCleared,
        onConfirm = { onConfirm(firstName.trim().ifEmpty { null }, lastName.trim().ifEmpty { null }) },
        onDismiss = onDismiss
    ) {
        NameField(lastName, { lastName = it }, R.string.action_last_name, lastCleared, ImeAction.Next)
        NameField(firstName, { firstName = it }, R.string.action_first_name, firstCleared, ImeAction.Done)
    }
}

@Composable
private fun NameField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    cleared: Boolean,
    imeAction: ImeAction
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        supportingText = if (cleared) { { Text(stringResource(R.string.validation_required)) } } else null,
        isError = cleared,
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = imeAction),
        modifier = Modifier.fillMaxWidth()
    )
}

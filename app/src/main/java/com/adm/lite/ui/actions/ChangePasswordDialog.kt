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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.adm.lite.R
import com.adm.lite.model.Validators
import com.adm.lite.ui.actions.UserActionsViewModel.ActionResult
import com.adm.lite.ui.common.PasswordField
import com.adm.lite.ui.common.WarningCard

@Composable
internal fun ChangePasswordDialog(
    result: ActionResult,
    isPlaintext: Boolean,
    onConfirm: (newPassword: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    val mismatch = if (confirmPassword.isEmpty()) {
        null
    } else {
        Validators.validatePasswordsMatch(newPassword, confirmPassword)
    }
    val valid = newPassword.isNotEmpty() && confirmPassword.isNotEmpty() && mismatch == null

    ActionDialog(
        title = stringResource(R.string.action_change_password),
        result = result,
        confirmEnabled = valid,
        onConfirm = { onConfirm(newPassword) },
        onDismiss = onDismiss
    ) {
        if (isPlaintext) WarningCard(stringResource(R.string.plain_text_warning))
        PasswordField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = stringResource(R.string.action_new_password),
            imeAction = ImeAction.Next
        )
        PasswordField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = stringResource(R.string.action_confirm_password),
            supportingText = mismatch?.let { stringResource(it) },
            isError = mismatch != null,
            onImeAction = { if (valid && result !is ActionResult.InProgress) onConfirm(newPassword) }
        )
    }
}

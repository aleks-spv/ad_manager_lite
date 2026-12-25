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

package com.adm.lite.ui.update

import android.widget.Toast
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adm.lite.R

/** Checks for an update when the app comes to the screen, at most once a day. */
@Composable
fun DailyUpdateCheck(viewModel: UpdateViewModel) {
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkDaily() }
    UpdateDialog(viewModel)
}

/** Offers the found release. The browser downloads it, so the app needs no install permission. */
@Composable
fun UpdateDialog(viewModel: UpdateViewModel) {
    val available by viewModel.available.collectAsStateWithLifecycle()
    val update = available ?: return
    val browser = LocalUriHandler.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = viewModel::dismiss,
        title = { Text(stringResource(R.string.update_title, update.version)) },
        text = { Text(update.notes, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            TextButton(onClick = {
                viewModel.dismiss()
                try {
                    browser.openUri(update.downloadUrl)
                } catch (e: IllegalArgumentException) {
                    // No browser on the device.
                    Toast.makeText(context, e.message, Toast.LENGTH_LONG).show()
                }
            }) {
                Text(stringResource(R.string.update_download))
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::dismiss) { Text(stringResource(R.string.update_later)) }
        }
    )
}

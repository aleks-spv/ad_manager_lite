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

package com.adm.lite.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adm.lite.data.BackupData
import com.adm.lite.data.db.toDomain
import com.adm.lite.data.db.toEntity
import com.adm.lite.data.prefs.SettingsStore
import com.adm.lite.data.prefs.AppSettings
import com.adm.lite.data.repo.ServerRepository
import com.adm.lite.ldap.parseCertificates
import com.adm.lite.ldap.toPem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settings: SettingsStore,
    private val serverRepository: ServerRepository
) : ViewModel() {

    val state: StateFlow<AppSettings> = settings.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    fun setRequireSecureChannel(value: Boolean) {
        viewModelScope.launch { settings.setRequireSecureChannel(value) }
    }

    fun setTrustAllCertificates(value: Boolean) {
        viewModelScope.launch { settings.setTrustAllCertificates(value) }
    }

    /** Accepts a PEM bundle or a binary DER file; nothing is saved when it cannot be parsed. */
    suspend fun setCaCertificate(bytes: ByteArray): Result<Unit> = runCatching {
        settings.setCustomCaPem(parseCertificates(bytes).toPem())
    }

    fun removeCaCertificate() {
        viewModelScope.launch { settings.setCustomCaPem(null) }
    }

    fun setConnectTimeout(ms: Int) {
        viewModelScope.launch { settings.setConnectTimeout(ms) }
    }

    fun setResponseTimeout(ms: Int) {
        viewModelScope.launch { settings.setResponseTimeout(ms) }
    }

    /**
     * Snapshot of the current settings and every stored server, without credentials.
     */
    suspend fun exportData(): BackupData = BackupData(
        settings = settings.settings.first(),
        servers = serverRepository.observeServers().first().map { it.toEntity().copy(rememberPassword = false) }
    )

    /** @param skippedUnsafe the backup tried to switch protection off and that part was ignored */
    data class ImportResult(val servers: Int, val skippedUnsafe: Boolean)

    /**
     * Applies [json] produced by [exportData]: settings are overwritten and servers
     * are upserted by name.
     *
     * A backup file is plain text that anyone could have edited, so it can only tighten the
     * security switches, never weaken them. For the same reason a saved password survives only
     * if the server entry still points to the same place and trusts the same CA: otherwise the
     * file could redirect the password to a foreign host.
     */
    suspend fun importData(json: String): Result<ImportResult> = runCatching {
        val backup = BackupData.fromJson(json)
        val current = settings.settings.first()
        val new = backup.settings

        settings.setRequireSecureChannel(current.requireSecureChannelForPassword || new.requireSecureChannelForPassword)
        settings.setTrustAllCertificates(current.trustAllCertificates && new.trustAllCertificates)
        settings.setConnectTimeout(new.connectTimeoutMs)
        settings.setResponseTimeout(new.responseTimeoutMs)
        settings.setCustomCaPem(new.customCaPem)

        val sameCa = new.customCaPem == current.customCaPem
        val existingByName = serverRepository.observeServers().first().associateBy { it.name }
        val servers = backup.servers.map { it.toDomain() }.distinctBy { it.name }
        for (server in servers) {
            val existing = existingByName[server.name]
            val sameTarget = existing != null &&
                existing.host == server.host && existing.port == server.port &&
                existing.tlsMode == server.tlsMode && existing.bindDn == server.bindDn
            serverRepository.save(
                server.copy(
                    id = existing?.id ?: 0,
                    rememberPassword = sameCa && sameTarget && existing.rememberPassword
                ),
                null
            )
        }
        ImportResult(
            servers = servers.size,
            skippedUnsafe = (new.trustAllCertificates && !current.trustAllCertificates) ||
                (!new.requireSecureChannelForPassword && current.requireSecureChannelForPassword)
        )
    }
}

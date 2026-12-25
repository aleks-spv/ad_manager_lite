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

package com.adm.lite

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.adm.lite.data.crypto.CredentialCodec
import com.adm.lite.data.crypto.CredentialStore
import com.adm.lite.data.crypto.SecretKeyProvider
import com.adm.lite.data.db.ServerDao
import com.adm.lite.data.db.ServerEntity
import com.adm.lite.data.repo.ServerRepository
import com.adm.lite.model.AdServer
import com.adm.lite.model.TlsMode
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class MemDao : ServerDao {
    val flow = MutableStateFlow<List<ServerEntity>>(emptyList())
    override fun observeAll(): Flow<List<ServerEntity>> = flow
    override suspend fun getById(id: Long) = flow.value.find { it.id == id }
    override suspend fun insert(e: ServerEntity): Long {
        val id = (flow.value.maxOfOrNull { it.id } ?: 0) + 1
        flow.value = flow.value + e.copy(id = id)
        return id
    }
    override suspend fun update(e: ServerEntity) {
        flow.value = flow.value.map { if (it.id == e.id) e else it }
    }
    override suspend fun deleteById(id: Long) { flow.value = flow.value.filter { it.id != id } }
}

fun tmpStore(name: String) = PreferenceDataStoreFactory.create {
    File(Files.createTempDirectory("adm").toFile(), "$name.preferences_pb")
}

fun memRepo(): ServerRepository {
    val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    return ServerRepository(MemDao(), CredentialStore(tmpStore("cred"), CredentialCodec(SecretKeyProvider { key })))
}

val testServer = AdServer(
    name = "Prod", host = "dc.example.com", port = 636, baseDn = "dc=example,dc=com",
    tlsMode = TlsMode.LDAPS, bindDn = "cn=admin,dc=example,dc=com", rememberPassword = true
)

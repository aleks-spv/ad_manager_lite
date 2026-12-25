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

package com.adm.lite.ldap

import com.adm.lite.model.AdError
import com.adm.lite.model.AdError.Kind
import com.adm.lite.model.AdServer
import com.adm.lite.model.ConnectionState
import com.adm.lite.model.TlsMode
import com.unboundid.ldap.sdk.LDAPConnection
import com.unboundid.ldap.sdk.LDAPException
import com.unboundid.ldap.sdk.ResultCode
import com.unboundid.ldap.sdk.SimpleBindRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Allows callers to execute an LDAP operation against the current connection.
 */
interface LdapExecutor {
    suspend fun <T> execute(block: (LDAPConnection) -> T): T
}

/**
 * LDAP session manages connection lifecycle. Bind creates new connection; disconnect releases it.
 *
 * Close connection on errors: never leave connection in broken state
 */
class LdapSession(
    private val factory: LdapConnector,
    private val errors: LdapErrorMapper
) : LdapExecutor {

    @Volatile
    private var connection: LDAPConnection? = null

    /** Base DN from the currently connected server. Set during [bind], cleared on [disconnect]. */
    @Volatile
    var baseDn: String = ""
        private set

    @Volatile
    var currentServerId: Long = 0L
        private set

    @Volatile
    var currentServerName: String? = null
        private set

    /** True when the current server is used without any encryption. */
    val isPlaintext: Boolean
        get() = lastServer?.tlsMode == TlsMode.PLAIN

    /** Credentials for the last successful [bind], cached for transparent reconnection. */
    @Volatile
    private var lastServer: AdServer? = null

    @Volatile
    private var lastPassword: String? = null

    private val mutex = Mutex()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)

    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    /**
     * Bind to the given [AdServer] using the provided password.
     *
     * Creates a new connection and updates state accordingly. Connection is discarded
     * if bind fails.
     */
    suspend fun bind(server: AdServer, password: String): Result<Unit> {
        return try {
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    clearConnectionLocked()
                    currentServerId = server.id
                    currentServerName = server.name
                    _state.value = ConnectionState.Connecting
                    try {
                        connection = openConnection(server, password)
                        baseDn = server.baseDn
                        lastServer = server
                        lastPassword = password
                        _state.value = ConnectionState.Connected(server.id, server.bindDn)
                        Result.success(Unit)
                    } catch (e: AdError) {
                        _state.value = ConnectionState.Failed(e)
                        Result.failure(e)
                    } catch (e: CancellationException) {
                        _state.value = ConnectionState.Disconnected
                        throw e
                    }
                }
            }
        } catch (e: CancellationException) {
            // The caller left while the blocking bind was finishing: nobody owns the result.
            withContext(NonCancellable + Dispatchers.IO) {
                mutex.withLock {
                    if (lastServer === server) {
                        clearConnectionLocked()
                        _state.value = ConnectionState.Disconnected
                    }
                }
            }
            throw e
        }
    }

    /**
     * Connect and bind; the connection is closed again on any failure.
     *
     * @throws AdError when the server cannot be reached or rejects the credentials
     */
    private suspend fun openConnection(server: AdServer, password: String): LDAPConnection {
        var conn: LDAPConnection? = null
        try {
            conn = factory.connect(server)
            val result = conn.bind(SimpleBindRequest(server.bindDn, password))
            if (result.resultCode != ResultCode.SUCCESS) throw errors.map(result)
            return conn
        } catch (e: Exception) {
            conn?.close()
            throw when (e) {
                is CancellationException, is AdError -> e
                is LDAPException -> errors.map(e)
                else -> AdError(Kind.UNKNOWN, null, null, e.message ?: "Connection failed")
            }
        }
    }

    private fun clearConnectionLocked() {
        connection?.close()
        connection = null
        baseDn = ""
        lastServer = null
        lastPassword = null
    }

    /**
     * Disconnect from the current server and release the connection.
     *
     * Takes [mutex], so it never tears the connection out from under a running
     * [execute] or [bind]. Cached bind credentials ([lastServer], [lastPassword])
     * are discarded.
     */
    suspend fun disconnect() {
        // Closing sends an unbind request, and Android forbids network I/O on the main thread.
        withContext(Dispatchers.IO) { mutex.withLock { clearConnectionLocked() } }
        _state.value = ConnectionState.Disconnected
    }

    /**
     * Execute a block against the current LDAP connection.
     *
     * Takes [mutex] for the whole block: the connection is re-checked under the
     * lock, so two coroutines cannot both notice a dead socket and race to
     * replace it. When the cached connection is dead, it is closed and re-bound
     * transparently so the block always runs against a live socket.
     *
     * @throws AdError if no connection is established or reconnect fails
     */
    override suspend fun <T> execute(block: (LDAPConnection) -> T): T {
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                val conn = connection?.takeIf { it.isConnected } ?: rebindOrThrowLocked()
                try {
                    block(conn)
                } catch (e: LDAPException) {
                    // After a network switch the socket still looks alive but never answers.
                    // Drop it, so the next operation reconnects instead of timing out again.
                    if (e.resultCode in DEAD_CONNECTION_CODES) conn.close()
                    throw e
                }
            }
        }
    }

    /**
     * Re-connect and re-bind using the credentials from the last successful [bind].
     *
     * Active Directory closes idle connections via MaxIdleTime (~15 min by default),
     * so the first operation after an idle period would otherwise fail with a raw
     * network error. A network failure keeps the cached credentials, so the next
     * operation can try again; any other failure drops the password, because every
     * replay of a wrong password counts towards the account lockout.
     *
     * @throws AdError if no cached credentials exist or reconnection fails
     */
    private suspend fun rebindOrThrowLocked(): LDAPConnection {
        val server = lastServer
        val password = lastPassword
        if (server == null || password == null) {
            throw AdError(Kind.NETWORK, null, null, "Not connected")
        }
        connection?.close()
        connection = null
        try {
            return openConnection(server, password).also {
                connection = it
                _state.value = ConnectionState.Connected(server.id, server.bindDn)
            }
        } catch (e: AdError) {
            if (e.kind != Kind.NETWORK && e.kind != Kind.TIMEOUT) lastPassword = null
            _state.value = ConnectionState.Failed(e)
            throw e
        }
    }

    private companion object {
        val DEAD_CONNECTION_CODES =
            setOf(ResultCode.TIMEOUT, ResultCode.SERVER_DOWN, ResultCode.CONNECT_ERROR)
    }
}

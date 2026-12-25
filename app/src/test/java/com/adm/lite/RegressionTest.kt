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

import com.adm.lite.data.prefs.SettingsStore
import com.adm.lite.ldap.LdapConnector
import com.adm.lite.ldap.LdapErrorMapper
import com.adm.lite.ldap.LdapExecutor
import com.adm.lite.ldap.LdapSession
import com.adm.lite.ldap.cnFromDn
import com.adm.lite.ldap.ops.EditNameImpl
import com.adm.lite.ldap.ops.ModifyGroupsImpl
import com.adm.lite.ldap.parentDn
import com.adm.lite.ldap.parseCertificates
import com.adm.lite.model.AdError
import com.adm.lite.model.AdServer
import com.adm.lite.ui.servers.ServersViewModel
import com.adm.lite.ui.settings.SettingsViewModel
import com.adm.lite.ui.users.initials
import com.unboundid.ldap.listener.InMemoryDirectoryServer
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig
import com.unboundid.ldap.sdk.DN
import com.unboundid.ldap.sdk.Entry
import com.unboundid.ldap.sdk.LDAPConnection
import com.unboundid.ldap.sdk.LDAPException
import com.unboundid.ldap.sdk.ResultCode
import java.security.cert.CertificateException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Bugs that once lost data, weakened protection or misreported an error. */
@RunWith(RobolectricTestRunner::class)
class RegressionTest {

    private lateinit var ldap: InMemoryDirectoryServer
    private val live = object : LdapExecutor {
        override suspend fun <T> execute(block: (LDAPConnection) -> T): T = block(ldap.connection)
    }

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Default)
        val cfg = InMemoryDirectoryServerConfig("DC=corp,DC=local").apply { setSchema(null) }
        ldap = InMemoryDirectoryServer(cfg)
        ldap.startListening()
        ldap.add(Entry("dn: DC=corp,DC=local", "objectClass: domain", "dc: corp"))
        ldap.add(
            Entry(
                "dn: CN=Иванов Иван Иванович,DC=corp,DC=local", "objectClass: user",
                "cn: Иванов Иван Иванович", "displayName: Иванов Иван Иванович",
                "sn: Иванов", "givenName: Иван"
            )
        )
        for (g in listOf("B", "C")) ldap.add(Entry("dn: CN=$g,DC=corp,DC=local", "objectClass: group", "cn: $g"))
    }

    @After fun tearDown() { ldap.shutDown(true); Dispatchers.resetMain() }

    @Test fun editingServerNameKeepsSavedPassword() = runBlocking {
        val repo = memRepo()
        val id = repo.save(testServer, "secret")
        val vm = ServersViewModel(repo)
        vm.startEdit(repo.get(id)!!)
        vm.updateField("name", "Prod renamed")
        vm.save("") // the editor always opens with an empty password box
        withTimeout(5000) { while (repo.get(id)!!.name != "Prod renamed" || vm.uiState.value.editing != null) delay(20) }
        assertEquals("secret", repo.savedPassword(id))
    }

    @Test fun applyWithoutChangesKeepsPatronymic() = runBlocking {
        val dn = "CN=Иванов Иван Иванович,DC=corp,DC=local"
        val res = EditNameImpl(live, LdapErrorMapper()).editName(dn, "Иван", "Иванов")
        assertEquals(dn, res.getOrThrow())
    }

    @Test fun policyErrorIsRecognised_code53() {
        val real = LDAPException(
            ResultCode.UNWILLING_TO_PERFORM,
            "0000052D: SvcErr: DSID-031A1248, problem 5003 (WILL_NOT_PERFORM), data 0"
        )
        check(real.resultCode.intValue() == 53)
        assertEquals(AdError.Kind.PASSWORD_POLICY, LdapErrorMapper().map(real).kind)
    }

    @Test fun oneFailedGroupDoesNotStopTheRest() = runBlocking {
        val dn = "CN=Иванов Иван Иванович,DC=corp,DC=local"
        val groups = listOf("CN=Missing,DC=corp,DC=local", "CN=B,DC=corp,DC=local", "CN=C,DC=corp,DC=local")
        val res = ModifyGroupsImpl(live, LdapErrorMapper()).modifyGroups(dn, groups, emptyList()).getOrThrow()
        assertEquals(groups.drop(1), res.appliedDns)
    }

    @Test fun importDoesNotSilentlyDisableTlsChecks() = runBlocking {
        val settings = SettingsStore(tmpStore("settings"))
        val vm = SettingsViewModel(settings, memRepo())
        vm.importData(
            """{"version":1,"settings":{"trustAllCertificates":true,"connectTimeoutMs":0},
               "servers":[{"name":"X","host":"h","tlsMode":"ldaps"}]}"""
        ).getOrThrow()
        val s = settings.settings.first()
        assertEquals("a zero timeout would mean waiting forever", 1_000, s.connectTimeoutMs)
        val tls = vm.exportData().servers.single().tlsMode
        assertEquals("trustAll=false, tls=LDAPS", "trustAll=${s.trustAllCertificates}, tls=$tls")
    }

    @Test fun importKeepsSavedPassword() = runBlocking {
        val repo = memRepo()
        val id = repo.save(testServer, "secret")
        val vm = SettingsViewModel(SettingsStore(tmpStore("settings")), repo)
        vm.importData(vm.exportData().toJson()).getOrThrow()
        assertEquals("secret", repo.savedPassword(id))
    }

    @Test fun importDropsSavedPasswordWhenHostChanges() = runBlocking {
        val repo = memRepo()
        val id = repo.save(testServer, "secret")
        val vm = SettingsViewModel(SettingsStore(tmpStore("settings")), repo)
        vm.importData(vm.exportData().toJson().replace("dc.example.com", "evil.example.com")).getOrThrow()
        assertEquals("evil.example.com", repo.get(id)!!.host)
        assertNull(repo.savedPassword(id))
    }

    @Test fun importRejectsInvalidServer() = runBlocking {
        val repo = memRepo()
        val vm = SettingsViewModel(SettingsStore(tmpStore("settings")), repo)
        val result = vm.importData("""{"version":1,"settings":{},"servers":[{"name":"X","host":"ldap://h"}]}""")
        assertTrue(result.isFailure)
        assertTrue(vm.exportData().servers.isEmpty())
    }

    @Test fun renameKeepsPatronymic() = runBlocking {
        val dn = "CN=Иванов Иван Иванович,DC=corp,DC=local"
        val newDn = EditNameImpl(live, LdapErrorMapper()).editName(dn, "Пётр", null).getOrThrow()
        assertEquals("CN=Иванов Пётр Иванович,DC=corp,DC=local", DN(newDn).toString())
        val entry = ldap.getEntry(newDn)
        assertEquals("Иванов Пётр Иванович", entry.getAttributeValue("displayName"))
        assertEquals("Пётр", entry.getAttributeValue("givenName"))
    }

    @Test fun rejectedPasswordIsNotReplayedAfterReconnect() = runBlocking {
        var password = "secret"
        var connects = 0
        val session = LdapSession(object : LdapConnector {
            override suspend fun connect(server: AdServer): LDAPConnection {
                connects++
                if (password != "secret") throw LDAPException(ResultCode.INVALID_CREDENTIALS, "data 52e")
                return ldap.connection
            }
        }, LdapErrorMapper())
        ldap.add(Entry("dn: CN=admin,DC=corp,DC=local", "objectClass: user", "cn: admin", "userPassword: secret"))
        session.bind(testServer.copy(bindDn = "CN=admin,DC=corp,DC=local"), "secret").getOrThrow()

        password = "changed on the server"
        session.execute { it.close() }
        repeat(3) { runCatching { session.execute { } } }
        assertEquals("one bind and a single failed reconnect", 2, connects)
    }

    @Test fun dnHelpersHandleEscapedComma() {
        val dn = "CN=Sales\\, East,OU=Groups,DC=corp"
        assertEquals("Sales, East", cnFromDn(dn))
        assertEquals("OU=Groups,DC=corp", parentDn(dn))
        assertEquals("not a dn", cnFromDn("not a dn"))
    }

    @Test fun initialsSkipPunctuation() {
        assertEquals("ИП", initials("Иванов Пётр Иванович"))
        assertEquals("S", initials("svc-backup"))
        assertEquals("AB", initials("Anna (HR) Bell"))
    }

    @Test(expected = CertificateException::class) fun garbageIsNotACertificate() {
        parseCertificates("hello".toByteArray())
    }
}

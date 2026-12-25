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

package com.adm.lite.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.adm.lite.data.prefs.SettingsStore
import com.adm.lite.data.repo.DirectoryRepository
import com.adm.lite.data.update.UpdateChecker
import com.adm.lite.ldap.LdapConnector
import com.adm.lite.ldap.LdapErrorMapper
import com.adm.lite.ldap.LdapSession
import com.adm.lite.ldap.ops.AccountProperties
import com.adm.lite.ldap.ops.AccountPropertiesUseCase
import com.adm.lite.ldap.ops.ChangePasswordImpl
import com.adm.lite.ldap.ops.EditNameImpl
import com.adm.lite.ldap.ops.ModifyGroupsImpl
import com.adm.lite.ldap.ops.SearchGroupsImpl
import com.adm.lite.ldap.ops.SearchUsersUseCase
import com.adm.lite.ldap.ops.ToggleAccountEnabledImpl
import com.adm.lite.ldap.ops.UnlockAccountImpl
import com.adm.lite.model.AdError
import com.adm.lite.model.AdServer
import com.adm.lite.model.AdUser
import com.adm.lite.memRepo
import com.adm.lite.testServer
import com.adm.lite.tmpStore
import com.adm.lite.ui.actions.UserActionsViewModel
import com.adm.lite.ui.servers.ServersScreen
import com.adm.lite.ui.servers.ServersViewModel
import com.adm.lite.ui.settings.SettingsScreen
import com.adm.lite.ui.settings.SettingsViewModel
import com.adm.lite.ui.update.UpdateViewModel
import com.adm.lite.ui.users.UsersScreen
import com.adm.lite.ui.users.UsersViewModel
import com.unboundid.ldap.listener.InMemoryDirectoryServer
import com.unboundid.ldap.listener.InMemoryDirectoryServerConfig
import com.unboundid.ldap.sdk.LDAPConnection
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Screens stay usable: long lists, typing, small displays and failed requests. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ScreensTest {

    @get:Rule val rule = createComposeRule()

    private val noFactory = object : ViewModelProvider.Factory {}
    private var ldap: InMemoryDirectoryServer? = null
    private var propertyLoads = 0
    private lateinit var usersVm: UsersViewModel

    @After fun tearDown() { ldap?.shutDown(true) }

    private fun showUsers(perPage: Int, cookie: String?) {
        val cfg = InMemoryDirectoryServerConfig("dc=example,dc=com").apply {
            setSchema(null)
            addAdditionalBindCredentials("cn=admin,dc=example,dc=com", "secret")
        }
        val server = InMemoryDirectoryServer(cfg).also { ldap = it; it.startListening() }
        val mapper = LdapErrorMapper()
        val session = LdapSession(object : LdapConnector {
            override suspend fun connect(server: AdServer): LDAPConnection = ldap!!.connection
        }, mapper)
        check(server.listenPort > 0)
        runBlocking { session.bind(testServer.copy(id = 1), "secret").getOrThrow() }
        val search = object : SearchUsersUseCase {
            override suspend fun search(query: String, baseDn: String, pageSize: Int, cookie: String?): Result<Pair<List<AdUser>, String?>> {
                withContext(Dispatchers.IO) { delay(300) } // a normal LDAP round trip
                val from = if (cookie == null) 0 else perPage
                return Result.success(
                    (from until from + perPage).map {
                        AdUser("CN=u$it,dc=example,dc=com", "login$it", null, "User %03d".format(it), null, null, null, true, false)
                    } to (if (cookie == null) nextCookie else null)
                )
            }
            val nextCookie = cookie
        }
        val props = object : AccountPropertiesUseCase {
            override suspend fun get(userDn: String): Result<AccountProperties> {
                propertyLoads++
                return Result.failure(AdError(AdError.Kind.TIMEOUT, null, null, "timeout"))
            }
            override suspend fun set(userDn: String, properties: AccountProperties) = Result.success(Unit)
        }
        val repo = memRepo()
        val settings = SettingsStore(tmpStore("settings"))
        val dir = DirectoryRepository(
            session, search, SearchGroupsImpl(session, mapper), ChangePasswordImpl(session, mapper),
            ModifyGroupsImpl(session, mapper), EditNameImpl(session, mapper), props,
            ToggleAccountEnabledImpl(session, mapper), UnlockAccountImpl(session, mapper), repo, settings
        )
        usersVm = UsersViewModel(dir, session)
        val actions = UserActionsViewModel(dir)
        rule.setContent { UsersScreen({}, noFactory, usersVm, actions) }
        waitLoaded()
    }

    /** Robolectric's looper clock only moves when told to, so delays need an explicit push. */
    private fun pump(what: String, done: () -> Boolean) {
        repeat(500) {
            if (done()) { rule.waitForIdle(); return }
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            Thread.sleep(10)
        }
        throw AssertionError("timed out waiting for: $what")
    }

    private fun waitLoaded() = pump("users loaded") {
        !usersVm.uiState.value.loading && usersVm.uiState.value.users.isNotEmpty()
    }

    @Test fun smallListIsShown() {
        showUsers(3, null)
        rule.onNodeWithText("User 000").assertIsDisplayed()
    }

    @Test fun loadMoreButtonIsVisible() {
        showUsers(500, "next")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(500)
        rule.onNodeWithText("Load more").assertIsDisplayed()
    }

    @Test fun loadMoreKeepsScrollPosition() {
        showUsers(500, "next")
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(450)
        rule.onNodeWithText("User 450").assertIsDisplayed()
        rule.runOnIdle { usersVm.loadMore() }
        pump("loading starts") { usersVm.uiState.value.loading }
        rule.waitForIdle()
        pump("second page") { usersVm.uiState.value.users.size == 1000 }
        rule.waitForIdle()
        rule.onNodeWithText("User 450").assertIsDisplayed()
    }

    @Test fun searchFieldKeepsFocusWhileTyping() {
        showUsers(3, null)
        val field = rule.onNode(hasSetTextAction())
        field.performClick()
        field.performTextInput("iv")
        field.assertIsFocused()
        pump("loading starts") { usersVm.uiState.value.loading }
        rule.waitForIdle()
        waitLoaded()
        rule.waitForIdle()
        field.assertIsFocused()
    }

    @Test fun propertiesCanBeRetriedAfterError() {
        showUsers(3, null)
        rule.onNodeWithText("User 000").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Properties").performScrollTo().performClick()
        rule.waitForIdle()
        pump("first read") { propertyLoads == 1 }
        rule.waitForIdle()
        rule.onNodeWithText("Retry").performClick()
        rule.waitForIdle()
        pump("second read") { propertyLoads == 2 }
    }

    private fun saveButtonVisible() {
        val vm = ServersViewModel(memRepo())
        rule.setContent { ServersScreen({}, {}, noFactory, vm) }
        rule.runOnIdle { vm.startCreate(); vm.updateField("bindDn", "admin@example.com") }
        rule.waitForIdle()
        assertEquals(1, rule.onAllNodesWithText("Save").fetchSemanticsNodes().size)
        rule.onNodeWithText("Save").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w411dp-h891dp") fun saveVisible_891dp() = saveButtonVisible()
    @Test @Config(qualifiers = "w360dp-h640dp") fun saveVisible_640dp() = saveButtonVisible()
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun saveVisible_landscape() = saveButtonVisible()

    @Test fun manualUpdateCheckOffersNewVersion() {
        val settings = SettingsStore(tmpStore("settings"))
        val url = "https://github.com/aleks-spv/ad_manager_lite/releases/download/v9.0/adm-lite-9.0.apk"
        val updates = UpdateViewModel(UpdateChecker(settings) {
            """{"tag_name":"v9.0","body":"What is new","assets":[{"browser_download_url":"$url"}]}"""
        })
        val settingsVm = SettingsViewModel(settings, memRepo())
        var opened: String? = null
        rule.setContent {
            CompositionLocalProvider(LocalUriHandler provides object : UriHandler {
                override fun openUri(uri: String) { opened = uri }
            }) {
                SettingsScreen({}, noFactory, settingsVm, updates)
            }
        }
        rule.onNodeWithText("Check for updates").performScrollTo().performClick()
        pump("update dialog") { updates.available.value != null }
        rule.onNodeWithText("What is new").assertIsDisplayed()
        rule.onNodeWithText("Download").performClick()
        rule.waitForIdle()
        assertEquals(url, opened)
        rule.onNodeWithText("Download").assertDoesNotExist()
    }
}

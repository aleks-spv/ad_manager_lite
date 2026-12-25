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

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.adm.lite.AdmApplication
import com.adm.lite.di.AdmViewModelFactory
import com.adm.lite.ui.nav.AdmNavGraph
import com.adm.lite.ui.nav.Route
import com.adm.lite.ui.theme.AdmLiteTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The whole app with its real database and view models. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class NavigationTest {

    @get:Rule val rule = createComposeRule()

    private lateinit var nav: NavHostController

    @Before fun launch() {
        val container = ApplicationProvider.getApplicationContext<AdmApplication>().container
        rule.setContent {
            nav = rememberNavController()
            AdmLiteTheme { AdmNavGraph(nav, AdmViewModelFactory(container), container.ldapSession) }
        }
    }

    private fun waitFor(text: String) =
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun type(label: String, value: String) =
        rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextInput(value)

    @Test fun addServerThenOpenAndLeaveIt() {
        waitFor("No servers yet")
        rule.onNodeWithContentDescription("Add Server").performClick()
        type("Server Name", "Office")
        type("Host", "dc01.corp.local")
        type("Base DN", "DC=corp,DC=local")
        type("Login", "admin@corp.local")
        rule.onNodeWithText("Save").performClick()

        // "Office" alone also matches the text field of the editor that is still closing.
        waitFor("dc01.corp.local:636")
        rule.onNodeWithText("Office").performClick()
        waitFor("Disconnected")
        waitFor("Base DN")
        rule.onNodeWithText("dc01.corp.local:636").assertIsDisplayed()

        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Add Server").assertIsDisplayed()
        assertEquals(Route.Servers.path, nav.currentDestination?.route)
    }

    @Test fun usersScreenWithoutSessionReturnsBack() {
        rule.runOnIdle { nav.navigate(Route.Users.path) }
        rule.waitUntil(5_000) { nav.currentDestination?.route == Route.Servers.path }
    }

    @Test fun doubleBackDoesNotLeaveBlankScreen() {
        rule.runOnIdle { nav.navigate(Route.Settings.path) }
        waitFor("Security")
        val back = rule.onNodeWithContentDescription("Back")
        rule.mainClock.autoAdvance = false
        back.performClick()
        back.performClick()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(Route.Servers.path, nav.currentDestination?.route)
    }
}

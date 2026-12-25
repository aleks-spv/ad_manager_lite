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

package com.adm.lite.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.adm.lite.ldap.LdapSession
import com.adm.lite.model.ConnectionState
import com.adm.lite.ui.connect.ConnectScreen
import com.adm.lite.ui.servers.ServersScreen
import com.adm.lite.ui.settings.SettingsScreen
import com.adm.lite.ui.users.UsersScreen

sealed class Route(val path: String) {
    data object Servers : Route("servers")
    data object Connect : Route("connect/{id}") {
        fun path(id: Long) = "connect/$id"
    }
    data object Users : Route("users")
    data object Settings : Route("settings")
}

@Composable
fun AdmNavGraph(
    navController: NavHostController,
    factory: ViewModelProvider.Factory,
    ldapSession: LdapSession
) {
    // A quick double tap must neither open a screen twice nor pop the start screen.
    fun open(path: String) = navController.navigate(path) { launchSingleTop = true }
    fun close(route: Route) = navController.popBackStack(route.path, inclusive = true)

    NavHost(navController = navController, startDestination = Route.Servers.path) {
        composable(Route.Servers.path) {
            ServersScreen(
                factory = factory,
                onServerClick = { serverId -> open(Route.Connect.path(serverId)) },
                onSettingsClick = { open(Route.Settings.path) }
            )
        }

        composable(
            Route.Connect.path,
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { backStackEntry ->
            ConnectScreen(
                serverId = backStackEntry.arguments?.getLong("id") ?: 0L,
                factory = factory,
                onConnected = { open(Route.Users.path) },
                onBack = { close(Route.Connect) }
            )
        }

        composable(Route.Users.path) {
            // Android restores the screen after killing the app, but the session is gone.
            val session by ldapSession.state.collectAsStateWithLifecycle()
            LaunchedEffect(session) {
                if (session is ConnectionState.Disconnected) close(Route.Users)
            }
            UsersScreen(
                factory = factory,
                onBack = { close(Route.Users) }
            )
        }

        composable(Route.Settings.path) {
            SettingsScreen(
                factory = factory,
                onBack = { close(Route.Settings) }
            )
        }
    }
}

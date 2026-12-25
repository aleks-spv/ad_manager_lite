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

package com.adm.lite.data.update

import com.adm.lite.BuildConfig
import com.adm.lite.data.prefs.SettingsStore
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

data class AppUpdate(val version: String, val notes: String, val downloadUrl: String)

/** Looks for a newer release of the app on GitHub. Nothing about the user or the servers is sent. */
class UpdateChecker(
    private val settings: SettingsStore,
    private val currentVersion: String = BuildConfig.VERSION_NAME,
    private val now: () -> Long = System::currentTimeMillis,
    private val fetch: () -> String = ::fetchLatestRelease
) {

    /** @return the newer release, or null when this version is the latest */
    suspend fun check(): Result<AppUpdate?> = try {
        val release = JSONObject(withContext(Dispatchers.IO) { fetch() })
        settings.setLastUpdateCheck(now())
        Result.success(parse(release))
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: JSONException) {
        Result.failure(e)
    }

    /** Checks once a day. A failed attempt does not count, so it is repeated on the next start. */
    suspend fun checkDaily(): AppUpdate? {
        val elapsed = now() - settings.lastUpdateCheck()
        // Negative when the device clock was moved back.
        if (elapsed in 0 until DAY_MS) return null
        return check().getOrNull()
    }

    private fun parse(release: JSONObject): AppUpdate? {
        val version = release.getString("tag_name").removePrefix("v")
        if (!isNewer(version, currentVersion)) return null
        val assets = release.getJSONArray("assets")
        val url = (0 until assets.length())
            .map { assets.getJSONObject(it).getString("browser_download_url") }
            .find { it.startsWith(DOWNLOAD_PREFIX) && it.endsWith(".apk") }
            ?: return null
        return AppUpdate(version, release.optString("body").trim(), url)
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val DOWNLOAD_PREFIX = "https://github.com/aleks-spv/ad_manager_lite/releases/download/"
    }
}

/** Compares numerically, so 1.10 is newer than 1.9. */
internal fun isNewer(candidate: String, current: String): Boolean {
    fun parts(version: String) = version.split('.').map { it.toIntOrNull() ?: 0 }
    val a = parts(candidate)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
        if (difference != 0) return difference > 0
    }
    return false
}

private fun fetchLatestRelease(): String {
    val url = URL("https://api.github.com/repos/aleks-spv/ad_manager_lite/releases/latest")
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        // The default one contains the device model and the Android version.
        connection.setRequestProperty("User-Agent", "ad-manager-lite")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("GitHub: HTTP ${connection.responseCode}")
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

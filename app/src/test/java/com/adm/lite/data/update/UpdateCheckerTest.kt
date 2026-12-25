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

import com.adm.lite.data.prefs.SettingsStore
import com.adm.lite.tmpStore
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateCheckerTest {

    private val day = 24 * 60 * 60 * 1000L
    private val apk = "https://github.com/aleks-spv/ad_manager_lite/releases/download/v1.10/adm-lite-1.10.apk"
    private var time = 100 * day
    private var requests = 0
    private var response = release("v1.10", apk)

    private val checker = UpdateChecker(SettingsStore(tmpStore("settings")), "1.9", { time }) {
        requests++
        response ?: throw IOException("offline")
    }

    private fun release(tag: String, url: String): String? =
        """{"tag_name":"$tag","body":"Notes","assets":[
            {"browser_download_url":"https://github.com/aleks-spv/ad_manager_lite/releases/download/v1.10/mapping.txt.gz"},
            {"browser_download_url":"$url"}]}"""

    @Test fun versionsAreComparedAsNumbers() {
        assertTrue(isNewer("1.10", "1.9"))
        assertTrue(isNewer("1.1.1", "1.1"))
        assertTrue(isNewer("2.0", "1.9.9"))
        assertFalse(isNewer("1.1", "1.1.0"))
        assertFalse(isNewer("1.1", "1.1.1"))
    }

    @Test fun newerReleaseIsOffered() = runBlocking {
        assertEquals(AppUpdate("1.10", "Notes", apk), checker.check().getOrThrow())
    }

    @Test fun sameVersionIsNotOffered() = runBlocking {
        response = release("v1.9", apk)
        assertNull(checker.check().getOrThrow())
    }

    @Test fun foreignDownloadLinkIsIgnored() = runBlocking {
        response = release("v1.10", "https://example.com/adm-lite-1.10.apk")
        assertNull(checker.check().getOrThrow())
    }

    @Test fun automaticCheckRunsOnceADay() = runBlocking {
        assertNotNull(checker.checkDaily())
        time += day - 1
        assertNull(checker.checkDaily())
        assertEquals(1, requests)
        time += 1
        assertNotNull(checker.checkDaily())
    }

    @Test fun failedCheckIsRepeated() = runBlocking {
        val good = response
        response = null
        assertNull(checker.checkDaily())
        assertTrue(checker.check().isFailure)
        response = good
        assertNotNull(checker.checkDaily())
    }

    @Test fun brokenAnswerIsAnError() = runBlocking {
        response = "<html>"
        assertTrue(checker.check().isFailure)
    }
}

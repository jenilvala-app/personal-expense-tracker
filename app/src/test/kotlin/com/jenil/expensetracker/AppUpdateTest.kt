package com.jenil.expensetracker

import com.jenil.expensetracker.services.AppUpdateService
import com.jenil.expensetracker.services.AppVersionComparator
import com.jenil.expensetracker.services.ReleaseJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {

    @Test
    fun versionComparatorHandlesTagsPaddingAndSuffixes() {
        assertTrue(AppVersionComparator.isRemoteNewer("1.2.1", "v2.0.0"))
        assertTrue(AppVersionComparator.isRemoteNewer("2.0.0", "v2.0.1"))
        assertTrue(AppVersionComparator.isRemoteNewer("2.0", "2.0.1"))
        assertTrue(AppVersionComparator.isRemoteNewer("2.0.5", "2.1"))
        assertFalse(AppVersionComparator.isRemoteNewer("2.0.0", "v2.0.0"))
        assertFalse(AppVersionComparator.isRemoteNewer("2.0.0-debug", "v2.0.0"))
        assertFalse(AppVersionComparator.isRemoteNewer("2.1.0", "v2.0.9"))
    }

    @Test
    fun releaseParserExtractsLatestReleaseApkOverDebugApkAndSkipsDrafts() {
        val sampleJson = """
            {
              "tag_name": "v2.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/jenilvala-app/personal-expense-tracker/releases/tag/v2.1.0",
              "body": "- Faster reports\n- Bug fixes",
              "assets": [
                {
                  "name": "Expense_Tracker_v2.1.0-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/jenilvala-app/personal-expense-tracker/releases/download/v2.1.0/Expense_Tracker_v2.1.0-debug.apk"
                },
                {
                  "name": "Expense_Tracker_v2.1.0.apk",
                  "size": 8600000,
                  "browser_download_url": "https://github.com/jenilvala-app/personal-expense-tracker/releases/download/v2.1.0/Expense_Tracker_v2.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = ReleaseJsonParser.parseLatestRelease(sampleJson)
        assertNotNull(parsed)
        assertEquals("v2.1.0", parsed!!.tagName)
        assertEquals("2.1.0", parsed.versionName)
        assertEquals("Expense_Tracker_v2.1.0.apk", parsed.apkFileName)
        assertEquals(8_600_000L, parsed.sizeBytes)
        assertTrue(parsed.releaseNotes.contains("Faster reports"))
        assertEquals("8.2 MB", AppUpdateService.formatMegabytes(8_598_323L))

        val draftJson = sampleJson.replace("\"draft\": false", "\"draft\": true")
        assertNull(ReleaseJsonParser.parseLatestRelease(draftJson))
    }
}

package com.chronoday.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionParserTest {

    @Test
    fun `extractBuildNumber parses CI release tags accurately`() {
        assertEquals(2, UpdateVersionParser.extractBuildNumber("build-2-2e211ef"))
        assertEquals(15, UpdateVersionParser.extractBuildNumber("build-15-abcdef0"))
        assertNull(UpdateVersionParser.extractBuildNumber("v1.2.0"))
    }

    @Test
    fun `isRemoteNewer compares CI build numbers accurately`() {
        assertTrue(UpdateVersionParser.isRemoteNewer("build-5-abc1234", localBuildNumber = 4, localVersionName = "1.1.4"))
        assertFalse(UpdateVersionParser.isRemoteNewer("build-4-abc1234", localBuildNumber = 4, localVersionName = "1.1.4"))
        assertFalse(UpdateVersionParser.isRemoteNewer("build-3-abc1234", localBuildNumber = 4, localVersionName = "1.1.4"))
    }

    @Test
    fun `isRemoteNewer supports semver tags`() {
        assertTrue(UpdateVersionParser.isRemoteNewer("v1.2.0", localBuildNumber = 1, localVersionName = "1.1.5"))
        assertFalse(UpdateVersionParser.isRemoteNewer("v1.1.5", localBuildNumber = 5, localVersionName = "1.1.5"))
        assertFalse(UpdateVersionParser.isRemoteNewer("v1.0.9", localBuildNumber = 1, localVersionName = "1.1.1"))
    }
}

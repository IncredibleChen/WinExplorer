package com.example.winexplorer

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareHelpLogicTest {

    @Test
    fun netUseCommandWithoutPasswordOnlyMapsUrl() {
        assertEquals(
            "net use Z: http://192.168.3.142:5280/",
            ShareHelpLogic.buildNetUseCommand("http://192.168.3.142:5280/", "win", "")
        )
    }

    @Test
    fun netUseCommandWithPasswordIncludesUserAndPassword() {
        assertEquals(
            "net use Y: http://192.168.3.142:5280/ /user:alice secret",
            ShareHelpLogic.buildNetUseCommand(
                url = "http://192.168.3.142:5280/",
                username = "alice",
                password = "secret",
                driveLetter = "y:"
            )
        )
    }

    @Test
    fun netUseCommandQuotesPasswordsWithSpacesAndFallsBackOnDefaults() {
        assertEquals(
            "net use Z: http://10.0.0.2:5280/ /user:win 'p@ss word'",
            ShareHelpLogic.buildNetUseCommand("http://10.0.0.2:5280/", "", "p@ss word", "  ")
        )
        assertEquals(
            "net use Z: http://10.0.0.2:5280/ /user:win 'it''s'",
            ShareHelpLogic.buildNetUseCommand("http://10.0.0.2:5280/", "win", "it's")
        )
    }

    @Test
    fun uncPathConvertsHttpUrlWithPortAndPath() {
        assertEquals(
            "\\\\192.168.3.142@5280\\DavWWWRoot",
            ShareHelpLogic.toUncWebDavPath("http://192.168.3.142:5280/")
        )
        assertEquals(
            "\\\\192.168.3.142@8080\\DavWWWRoot\\docs\\a.txt",
            ShareHelpLogic.toUncWebDavPath("http://192.168.3.142:8080/docs/a.txt")
        )
        assertEquals(
            "\\\\nas.local\\DavWWWRoot",
            ShareHelpLogic.toUncWebDavPath("http://nas.local/")
        )
        assertNull(ShareHelpLogic.toUncWebDavPath("https://nas.local/"))
        assertNull(ShareHelpLogic.toUncWebDavPath("http:///"))
    }

    @Test
    fun uncNetUseCommandIsFullyPrefilled() {
        assertEquals(
            "net use Z: \\\\192.168.3.142@5280\\DavWWWRoot /user:win secret",
            ShareHelpLogic.buildUncNetUseCommand("http://192.168.3.142:5280/", "win", "secret")
        )
        assertNull(ShareHelpLogic.buildUncNetUseCommand("ftp://x/", "win", ""))
    }

    @Test
    fun oneShotScriptWithoutPasswordStartsServiceThenMaps() {
        val script = ShareHelpLogic.buildOneShotMountScript(
            url = "http://192.168.3.142:5280/",
            username = "win",
            password = "",
            requirePassword = false
        )
        assertTrue(script.startsWith(ShareHelpLogic.PS_START_WEB_CLIENT))
        assertTrue(script.contains("Start-Sleep -Seconds 2"))
        assertTrue(script.endsWith("net use Z: http://192.168.3.142:5280/"))
        assertTrue(!script.contains("BasicAuthLevel"))
        assertTrue(!script.contains("/user:"))
    }

    @Test
    fun oneShotScriptWithPasswordAllowsBasicAuthAndIncludesCredentials() {
        val script = ShareHelpLogic.buildOneShotMountScript(
            url = "http://192.168.3.142:5280/",
            username = "win",
            password = "abc123",
            requirePassword = true,
            driveLetter = "x:"
        )
        assertTrue(script.startsWith(ShareHelpLogic.PS_START_WEB_CLIENT))
        assertTrue(script.contains(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP))
        assertTrue(script.contains(ShareHelpLogic.PS_RESTART_WEB_CLIENT))
        assertTrue(script.endsWith("net use X: http://192.168.3.142:5280/ /user:win abc123"))
    }

    @Test
    fun portTestCommandDerivesHostPortAndCurl() {
        assertEquals(
            "Test-NetConnection 192.168.3.142 -Port 5280; curl.exe -v --max-time 5 http://192.168.3.142:5280/",
            ShareHelpLogic.buildPortTestCommand("http://192.168.3.142:5280/")
        )
        assertEquals(
            "Test-NetConnection dav.example.com -Port 80; curl.exe -v --max-time 5 http://dav.example.com/",
            ShareHelpLogic.buildPortTestCommand("http://dav.example.com/")
        )
    }

    @Test
    fun localLoopbackUrlUsesSamePort() {
        assertEquals("http://127.0.0.1:5280/", ShareHelpLogic.localLoopbackUrl("http://192.168.3.142:5280/"))
        assertEquals("http://127.0.0.1:38547/", ShareHelpLogic.localLoopbackUrl("http://192.168.3.142:38547/"))
        assertEquals("http://127.0.0.1:5280/", ShareHelpLogic.localLoopbackUrl(""))
        assertEquals("http://127.0.0.1:5280/", ShareHelpLogic.localLoopbackUrl("http://192.168.3.142/"))
    }

    @Test
    fun deriveConnectionNameFillsHostFromUrl() {
        assertEquals("192.168.1.10:5280", ShareHelpLogic.deriveConnectionName("http://192.168.1.10:5280/"))
        assertEquals("dav.example.com", ShareHelpLogic.deriveConnectionName("https://dav.example.com/dav/"))
        assertEquals("192.168.1.5", ShareHelpLogic.deriveConnectionName("192.168.1.5"))
        assertEquals("", ShareHelpLogic.deriveConnectionName("   "))
    }

    @Test
    fun generatedSharePasswordIsSixReadableChars() {
        val generated = ShareHelpLogic.generateSharePassword(Random(42L))
        assertEquals(6, generated.length)
        assertTrue(generated.all { it in "23456789abcdefghjkmnpqrstuvwxyz" })
        assertEquals(generated, ShareHelpLogic.generateSharePassword(Random(42L)))
    }

    @Test
    fun windowsHelpCommandsContainKeyFragments() {
        assertTrue(ShareHelpLogic.PS_START_WEB_CLIENT.contains("Set-Service -Name WebClient"))
        assertTrue(ShareHelpLogic.PS_START_WEB_CLIENT.contains("Start-Service -Name WebClient"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.startsWith("reg add"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("\\Services\\WebClient\\Parameters"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("/v BasicAuthLevel"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("/d 2"))
        assertEquals("Restart-Service WebClient -Force", ShareHelpLogic.PS_RESTART_WEB_CLIENT)
    }
}

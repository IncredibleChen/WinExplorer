package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareHelpLogicTest {

    @Test
    fun netUseCommandWithoutPasswordOnlyMapsUrl() {
        assertEquals(
            "net use Z: http://192.168.3.142:38547/",
            ShareHelpLogic.buildNetUseCommand("http://192.168.3.142:38547/", "win", "")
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
            "net use Z: http://10.0.0.2:5280/ /user:win \"p@ss word\"",
            ShareHelpLogic.buildNetUseCommand("http://10.0.0.2:5280/", "", "p@ss word", "  ")
        )
        assertEquals(
            "net use Z: http://<手机IP>:5280/",
            ShareHelpLogic.buildNetUseCommand("  ", "  ", "")
        )
    }

    @Test
    fun windowsHelpCommandsContainKeyFragments() {
        assertTrue(ShareHelpLogic.PS_START_WEB_CLIENT.contains("Set-Service -Name WebClient"))
        assertTrue(ShareHelpLogic.PS_START_WEB_CLIENT.contains("Start-Service -Name WebClient"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.startsWith("reg add"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("\\Services\\WebClient\\Parameters"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("/v BasicAuthLevel"))
        assertTrue(ShareHelpLogic.CMD_ALLOW_BASIC_HTTP.contains("/d 2"))
        assertEquals("Restart-Service WebClient", ShareHelpLogic.PS_RESTART_WEB_CLIENT)
    }
}

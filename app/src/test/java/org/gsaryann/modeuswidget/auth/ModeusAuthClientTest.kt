package org.gsaryann.modeuswidget.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeusAuthClientTest {
    @Test fun allowsOnlyOfficialHttpsHosts() {
        assertTrue(ModeusAuthClient.isAllowedUrl("https://auth.modeus.org/oauth2/authorize"))
        assertTrue(ModeusAuthClient.isAllowedUrl("https://fs.utmn.ru/adfs/ls/"))
        assertTrue(ModeusAuthClient.isAllowedUrl("https://utmn.modeus.org/"))
        assertFalse(ModeusAuthClient.isAllowedUrl("http://auth.modeus.org/"))
        assertFalse(ModeusAuthClient.isAllowedUrl("https://evil.example/auth"))
        assertFalse(ModeusAuthClient.isAllowedUrl("https://auth.modeus.org.evil.example/"))
    }

    @Test fun parsesTokenFragmentAndState() {
        val values = ModeusAuthClient.parseFragment("id_token=abc%2Edef%2Eghi&state=state-123&expires_in=3600")
        assertEquals("abc.def.ghi", values["id_token"])
        assertEquals("state-123", values["state"])
        assertEquals("3600", values["expires_in"])
    }
}

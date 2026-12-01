package org.gsaryann.modeuswidget.data

import org.gsaryann.modeuswidget.auth.SessionMaterial
import java.time.Instant
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeusApiClientTest {
    @Test fun expiredSessionIsRejectedBeforeNetworkRequest() {
        try {
            ModeusApiClient().fetchSchedule(
                SessionMaterial("opaque-token", null, Instant.now().minusSeconds(1))
            )
            throw AssertionError("Expected an expired-session error")
        } catch (error: ModeusApiException) {
            assertTrue(error.sessionExpired)
        }
    }
}

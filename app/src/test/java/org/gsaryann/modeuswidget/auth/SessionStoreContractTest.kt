package org.gsaryann.modeuswidget.auth

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionStoreContractTest {
    private class FakeSessionStore : SessionStore {
        private var value: SessionMaterial? = null
        override fun read(): SessionMaterial? = value
        override fun write(session: SessionMaterial) { value = session }
        override fun clear() { value = null }
    }

    @Test fun absentSessionReadsNull() {
        assertNull(FakeSessionStore().read())
    }

    @Test fun savedSessionCanBeReadBack() {
        val store = FakeSessionStore()
        val session = SessionMaterial("opaque-id-token", "opaque-cookie", Instant.parse("2026-12-01T10:00:00Z"))
        store.write(session)
        assertEquals(session, store.read())
    }

    @Test fun clearRemovesSession() {
        val store = FakeSessionStore()
        store.write(SessionMaterial("token", null, null))
        store.clear()
        assertNull(store.read())
    }
}

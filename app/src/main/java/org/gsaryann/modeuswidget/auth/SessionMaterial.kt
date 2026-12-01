package org.gsaryann.modeuswidget.auth

import java.time.Instant

data class SessionMaterial(
    val idToken: String,
    val commonAuthId: String?,
    val expiresAt: Instant?
) {
    init {
        require(idToken.isNotBlank()) { "ID token must not be blank" }
    }

    fun isExpired(now: Instant = Instant.now()): Boolean =
        expiresAt?.let { !it.isAfter(now) } ?: false
}

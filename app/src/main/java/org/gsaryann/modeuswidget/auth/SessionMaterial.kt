package org.gsaryann.modeuswidget.auth

import java.time.Instant

data class SessionMaterial(
    val idToken: String,
    val commonAuthId: String?,
    val expiresAt: Instant?,
    val tokenType: String = "Bearer"
) {
    init {
        require(idToken.isNotBlank()) { "ID token must not be blank" }
        require(tokenType.isNotBlank() && tokenType.none { it.isWhitespace() }) { "Invalid token type" }
    }

    fun isExpired(now: Instant = Instant.now()): Boolean =
        expiresAt?.let { !it.isAfter(now) } ?: false
}

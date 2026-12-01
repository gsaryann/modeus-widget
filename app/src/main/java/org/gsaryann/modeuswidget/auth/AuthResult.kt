package org.gsaryann.modeuswidget.auth

sealed class AuthResult {
    data class Success(val session: SessionMaterial) : AuthResult()
    data object InvalidCredentials : AuthResult()
    data class InteractionRequired(val reason: String) : AuthResult()
    data class Failure(val reason: String) : AuthResult()
}

package org.gsaryann.modeuswidget.auth

interface SessionStore {
    fun read(): SessionMaterial?
    fun write(session: SessionMaterial)
    fun clear()
}

package org.gsaryann.modeuswidget.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetStatusTest {
    @Test
    fun statusLabel_returnsExpectedTextForEveryStatus() {
        assertEquals("Не подключено", statusLabel(WidgetStatus.NOT_CONNECTED))
        assertEquals("Загрузка…", statusLabel(WidgetStatus.LOADING))
        assertEquals("Расписание обновлено", statusLabel(WidgetStatus.READY))
        assertEquals("Офлайн-режим", statusLabel(WidgetStatus.OFFLINE))
    }
}

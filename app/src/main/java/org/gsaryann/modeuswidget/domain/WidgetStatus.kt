package org.gsaryann.modeuswidget.domain

enum class WidgetStatus {
    NOT_CONNECTED,
    LOADING,
    READY,
    OFFLINE
}

fun statusLabel(status: WidgetStatus): String = when (status) {
    WidgetStatus.NOT_CONNECTED -> "Не подключено"
    WidgetStatus.LOADING -> "Загрузка…"
    WidgetStatus.READY -> "Расписание обновлено"
    WidgetStatus.OFFLINE -> "Офлайн-режим"
}

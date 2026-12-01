package com.example.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateTimeFormatterUtil {
    private val shortTimeFormat = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
    private val fullTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val logTimeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun formatShort(timestamp: Long?): String {
        if (timestamp == null || timestamp <= 0L) return "—"
        return shortTimeFormat.format(Date(timestamp))
    }

    fun formatFull(timestamp: Long?): String {
        if (timestamp == null || timestamp <= 0L) return "—"
        return fullTimeFormat.format(Date(timestamp))
    }

    fun formatLogTime(timestamp: Long): String {
        return logTimeFormat.format(Date(timestamp))
    }
}

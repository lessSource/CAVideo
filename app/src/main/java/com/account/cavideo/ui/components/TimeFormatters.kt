package com.account.cavideo.ui.components

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import java.util.Locale

fun formatTimeMs(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatRelativeTime(timestamp: Long): String {
    val diff = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val min = diff / 60_000L
    val hour = min / 60L
    val day = hour / 24L
    return when {
        min < 1 -> "刚刚"
        min < 60 -> "${min}分钟前"
        hour < 24 -> "${hour}小时前"
        day < 30 -> "${day}天前"
        else -> "${day / 30}个月前"
    }
}

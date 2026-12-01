package com.musichub.ui

import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import kotlin.math.roundToInt

/** Es. 3725000 ms -> "1h 2m". */
fun formatDuration(ms: Long): String {
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

fun formatMinutes(ms: Long): String = NumberFormat.getIntegerInstance().format(ms / 60_000) + " min"

fun formatNumber(n: Int): String = NumberFormat.getIntegerInstance().format(n)

fun formatDate(millis: Long): String = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(millis))

fun formatPercent(fraction: Double): String = "${(fraction * 100).roundToInt()}%"

fun formatTrackDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

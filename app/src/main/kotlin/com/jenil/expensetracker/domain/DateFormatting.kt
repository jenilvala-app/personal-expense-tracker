package com.jenil.expensetracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure local-time date and time display helpers (API 26+ `java.time`). */
object DateFormatting {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun formatDate(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().format(dateFormatter)

    fun formatTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalTime().format(timeFormatter)

    fun formatEntryTimestamp(
        epochMillis: Long,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dateTime = Instant.ofEpochMilli(epochMillis).atZone(zone)
        val date = dateTime.toLocalDate()
        val timeText = dateTime.toLocalTime().format(timeFormatter)
        return when (date) {
            today -> "Today, $timeText"
            today.minusDays(1) -> "Yesterday, $timeText"
            else -> {
                val pattern = if (date.year == today.year) shortDateFormatter else dateFormatter
                "${date.format(pattern)}, $timeText"
            }
        }
    }
}

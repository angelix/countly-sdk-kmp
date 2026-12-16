// The calendar fields of a moment in a time zone on iOS, from kotlinx-datetime.
package ly.count.kmp.sdk

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal actual fun hourOfDay(timestampMs: Long, zoneId: String?): Int = localDateTime(timestampMs, zoneId).hour

internal actual fun dayOfWeek(timestampMs: Long, zoneId: String?): Int =
    // ISO days run from 1 for Monday to 7 for Sunday
    localDateTime(timestampMs, zoneId).dayOfWeek.isoDayNumber % 7

internal actual fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int =
    timeZone(zoneId).offsetAt(Instant.fromEpochMilliseconds(timestampMs)).totalSeconds / 60

private fun localDateTime(timestampMs: Long, zoneId: String?): LocalDateTime =
    Instant.fromEpochMilliseconds(timestampMs).toLocalDateTime(timeZone(zoneId))

private fun timeZone(zoneId: String?): TimeZone =
    if (zoneId == null) TimeZone.currentSystemDefault() else TimeZone.of(zoneId)

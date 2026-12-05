// Calendar fields of a moment in a time zone: the local hour, the day of week and the offset from
// UTC, from kotlinx-datetime. The device's time zone is read afresh each time, so a change of the
// device's time zone setting takes effect at once.
package ly.count.kmp.sdk

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The hour of day, 0 to 23, at [timestampMs] in the zone named [zoneId], or in the device's time
 * zone when it is null. Throws IllegalArgumentException for a zone name that is not known.
 */
internal fun hourOfDay(timestampMs: Long, zoneId: String?): Int = localDateTime(timestampMs, zoneId).hour

/** The day of week at [timestampMs] in the zone named [zoneId], 0 for Sunday to 6 for Saturday. */
internal fun dayOfWeek(timestampMs: Long, zoneId: String?): Int =
    // ISO days run from 1 for Monday to 7 for Sunday
    localDateTime(timestampMs, zoneId).dayOfWeek.isoDayNumber % 7

/** The offset from UTC in minutes at [timestampMs] in the zone named [zoneId]. */
internal fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int =
    timeZone(zoneId).offsetAt(Instant.fromEpochMilliseconds(timestampMs)).totalSeconds / 60

private fun localDateTime(timestampMs: Long, zoneId: String?): LocalDateTime =
    Instant.fromEpochMilliseconds(timestampMs).toLocalDateTime(timeZone(zoneId))

private fun timeZone(zoneId: String?): TimeZone =
    if (zoneId == null) TimeZone.currentSystemDefault() else TimeZone.of(zoneId)

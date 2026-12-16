// The calendar fields of a moment in a time zone on Android and the JVM, from java.util's time zones and calendar,
// which every Android version has. java.time, and kotlinx-datetime with it, needs Android 8.0 (API 26) or an app
// built with core library desugaring.
package ly.count.kmp.sdk

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

internal actual fun hourOfDay(timestampMs: Long, zoneId: String?): Int = calendar(timestampMs, zoneId).get(Calendar.HOUR_OF_DAY)

internal actual fun dayOfWeek(timestampMs: Long, zoneId: String?): Int =
    // Calendar's days run from 1 for Sunday to 7 for Saturday
    calendar(timestampMs, zoneId).get(Calendar.DAY_OF_WEEK) - 1

internal actual fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int = timeZone(zoneId).getOffset(timestampMs) / 60_000

private fun calendar(timestampMs: Long, zoneId: String?): Calendar =
    GregorianCalendar(timeZone(zoneId)).apply { timeInMillis = timestampMs }

/**
 * The zone named [zoneId], or the device's when it is null. java.util gives GMT for a name it does not know, which
 * shows in the name of the zone it gave.
 */
private fun timeZone(zoneId: String?): TimeZone {
    if (zoneId == null) return TimeZone.getDefault()
    val zone = TimeZone.getTimeZone(zoneId)
    require(zone.id == zoneId) { "Unknown time zone [$zoneId]" }
    return zone
}

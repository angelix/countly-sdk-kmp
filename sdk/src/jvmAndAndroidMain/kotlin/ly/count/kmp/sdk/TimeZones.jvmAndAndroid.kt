// Calendar fields of a moment on Android and the JVM, from java.util.Calendar, which every Android
// version provides.
package ly.count.kmp.sdk

import java.util.Calendar
import java.util.TimeZone

internal actual fun hourOfDay(timestampMs: Long, zoneId: String?): Int =
    calendarAt(timestampMs, zoneId).get(Calendar.HOUR_OF_DAY)

// Calendar days are 1-based, Countly days are 0-based
internal actual fun dayOfWeek(timestampMs: Long, zoneId: String?): Int =
    calendarAt(timestampMs, zoneId).get(Calendar.DAY_OF_WEEK) - 1

internal actual fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int =
    timeZone(zoneId).getOffset(timestampMs) / 60_000

private fun calendarAt(timestampMs: Long, zoneId: String?): Calendar =
    Calendar.getInstance(timeZone(zoneId)).apply { timeInMillis = timestampMs }

private fun timeZone(zoneId: String?): TimeZone {
    if (zoneId == null) return TimeZone.getDefault()
    // getTimeZone answers a name it does not know with GMT
    val zone = TimeZone.getTimeZone(zoneId)
    require(zone.id == zoneId) { "Unknown time zone $zoneId" }
    return zone
}

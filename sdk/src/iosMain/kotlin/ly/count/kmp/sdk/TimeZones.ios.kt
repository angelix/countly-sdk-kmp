// Calendar fields of a moment on iOS, from a Gregorian NSCalendar in the requested time zone.
package ly.count.kmp.sdk

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitHour
import platform.Foundation.NSCalendarUnitWeekday
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.localTimeZone
import platform.Foundation.timeZoneWithName

internal actual fun hourOfDay(timestampMs: Long, zoneId: String?): Int =
    calendarIn(zoneId).component(NSCalendarUnitHour, fromDate = dateOf(timestampMs)).toInt()

// NSCalendar weekdays are 1-based from Sunday, Countly days are 0-based
internal actual fun dayOfWeek(timestampMs: Long, zoneId: String?): Int =
    calendarIn(zoneId).component(NSCalendarUnitWeekday, fromDate = dateOf(timestampMs)).toInt() - 1

internal actual fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int =
    (timeZone(zoneId).secondsFromGMTForDate(dateOf(timestampMs)) / 60).toInt()

private fun dateOf(timestampMs: Long): NSDate = NSDate.dateWithTimeIntervalSince1970(timestampMs / 1000.0)

private fun calendarIn(zoneId: String?): NSCalendar {
    val calendar = requireNotNull(NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)) {
        "The Gregorian calendar is not available"
    }
    calendar.timeZone = timeZone(zoneId)
    return calendar
}

// The local time zone follows changes of the device's time zone setting.
private fun timeZone(zoneId: String?): NSTimeZone =
    if (zoneId == null) {
        NSTimeZone.localTimeZone
    } else {
        requireNotNull(NSTimeZone.timeZoneWithName(zoneId)) { "Unknown time zone $zoneId" }
    }

// Calendar fields of a moment in a time zone: the local hour, the day of week and the offset from
// UTC. Each platform reads them from time zones of its own: Android and the JVM from java.util, which every Android
// version has, and iOS through kotlinx-datetime. The device's time zone is read afresh each time, so a change of the
// device's time zone setting takes effect at once.
package ly.count.kmp.sdk

/**
 * The hour of day, 0 to 23, at [timestampMs] in the zone named [zoneId], or in the device's time
 * zone when it is null. Throws IllegalArgumentException for a zone name that is not known.
 */
internal expect fun hourOfDay(timestampMs: Long, zoneId: String?): Int

/** The day of week at [timestampMs] in the zone named [zoneId], 0 for Sunday to 6 for Saturday. */
internal expect fun dayOfWeek(timestampMs: Long, zoneId: String?): Int

/** The offset from UTC in minutes at [timestampMs] in the zone named [zoneId]. */
internal expect fun utcOffsetMinutes(timestampMs: Long, zoneId: String?): Int

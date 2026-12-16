// Tests that on Android and the JVM the hour, the day of week and the offset from UTC of a moment without a named
// zone are those of the device's time zone, read afresh each time, so a change of the zone takes effect at once.
package ly.count.kmp.sdk

import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceTimeZoneTest {
    private val zoneOfTheMachine: TimeZone = TimeZone.getDefault()

    @AfterTest
    fun restoreTheZone() {
        TimeZone.setDefault(zoneOfTheMachine)
    }

    private val sundayEvening = 1_579_463_653_876L // 2020-01-19 19:54:13.876 UTC, a Sunday

    @Test
    fun hourDayAndOffset_areThoseOfTheDevicesZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))

        val instant = UtilsTime.Instant.get(sundayEvening)

        assertEquals(4, instant.hour)
        assertEquals(1, instant.dow)
        assertEquals(540, UtilsTime.timezoneOffsetMinutes(sundayEvening))
    }

    @Test
    fun aChangeOfTheDevicesZone_takesEffectAtOnce() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        assertEquals(540, UtilsTime.timezoneOffsetMinutes(sundayEvening))

        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))

        assertEquals(-300, UtilsTime.timezoneOffsetMinutes(sundayEvening))
        assertEquals(14, UtilsTime.Instant.get(sundayEvening).hour)
        assertEquals(0, UtilsTime.Instant.get(sundayEvening).dow)
    }
}

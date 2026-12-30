package dev.glade.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneCommandsTest {
    @Test fun durationIsBoundedAndShownUnambiguously() {
        val five = PhoneCommand(PhoneAction.TIMER, "00:05:00", 300)
        listOf("таймер 5 минут", "запусти таймер на 5 мин.", "Поставь таймер на 300 секунд",
            "timer 5m", "SET A TIMER FOR 5 MINUTES").forEach {
            assertEquals(it, five, parsePhoneCommand(it))
        }
        assertEquals(PhoneCommand(PhoneAction.TIMER, "01:00:00", 3600), parsePhoneCommand("таймер 1 час"))
        assertEquals(PhoneCommand(PhoneAction.TIMER, "23:59:59", 86399), parsePhoneCommand("timer 86399 s"))
        listOf("таймер 0 секунд", "timer 24h", "timer 100000 minutes", "таймер 60", "таймер -1 минуту",
            "timer 1.5 min", "таймер завтра", "timer 99999 h").forEach { assertNull(it, parsePhoneCommand(it)) }
    }

    @Test fun alarmUsesMinutesSinceMidnight() {
        val morning = PhoneCommand(PhoneAction.ALARM, "07:30", 450)
        listOf("будильник 7:30", "Поставь  будильник  на  07:30 ", "set an alarm for 7:30 AM").forEach {
            assertEquals(it, morning, parsePhoneCommand(it))
        }
        assertEquals(PhoneCommand(PhoneAction.ALARM, "00:03", 3), parsePhoneCommand("alarm 12:03am"))
        assertEquals(PhoneCommand(PhoneAction.ALARM, "12:00", 720), parsePhoneCommand("alarm 12:00 pm"))
        assertEquals(PhoneCommand(PhoneAction.ALARM, "23:59", 1439), parsePhoneCommand("alarm 11:59 pm"))
        listOf("alarm 24:00", "alarm 7:60", "будильник 7:3", "alarm 0:30am", "alarm 16:00pm",
            "будильник 9:05 завтра").forEach { assertNull(it, parsePhoneCommand(it)) }
    }

    @Test fun mediaVolumeRejectsOutOfRangeValues() {
        val volume = PhoneCommand(PhoneAction.SET_VOLUME, "40%", 40)
        listOf("громкость 40%", "Громкость 40 %", "громкость медиа на 40 процентов", "set volume to 40",
            "media volume 40 percent").forEach { assertEquals(it, volume, parsePhoneCommand(it)) }
        assertEquals(0, parsePhoneCommand("громкость 0%")?.amount)
        assertEquals(100, parsePhoneCommand("volume 100%")?.amount)
        assertEquals(PhoneAction.LOUDER, parsePhoneCommand("громче")?.action)
        assertEquals(PhoneAction.QUIETER, parsePhoneCommand("volume down")?.action)
        assertEquals(PhoneAction.VOLUME_PANEL, parsePhoneCommand("громкость")?.action)
        listOf("громкость 101%", "volume -1%", "volume 1.2", "volume 1 2", "media volume 40% first")
            .forEach { assertNull(it, parsePhoneCommand(it)) }
    }

    @Test fun settingsAreAnExplicitBilingualList() {
        mapOf("Открой Wi-Fi" to PhoneAction.WIFI, "  open   WIFI " to PhoneAction.WIFI,
            "ПОКАЖИ настройки" to PhoneAction.SETTINGS, "открыть Bluetooth" to PhoneAction.BLUETOOTH,
            "open sound settings" to PhoneAction.SOUND, "яркость" to PhoneAction.DISPLAY,
            "покажи расход батареи" to PhoneAction.BATTERY, "открой камеру" to PhoneAction.CAMERA,
            "location" to PhoneAction.LOCATION, "настройки приложений" to PhoneAction.APPLICATIONS,
            "show alarms" to PhoneAction.ALARMS).forEach { (text, action) ->
            assertEquals(text, PhoneCommand(action), parsePhoneCommand(text))
        }
    }

    @Test fun mapSearchPreservesCaseAndDialerAllowsOnlyPlainPhoneNumbers() {
        assertEquals(PhoneCommand(PhoneAction.MAP, "New York & NJ"), parsePhoneCommand("map New York & NJ"))
        assertEquals(PhoneCommand(PhoneAction.MAP, "Новый Арбат 1"), parsePhoneCommand("найди на карте Новый Арбат 1"))
        assertEquals(PhoneCommand(PhoneAction.DIAL), parsePhoneCommand("телефон"))
        assertEquals(PhoneCommand(PhoneAction.DIAL, "+12025550123"),
            parsePhoneCommand("набери +1 (202) 555-0123"))
        listOf("dial *123#", "dial 1234;567", "dial +1,234", "набери +7+12", "dial 1234567890123456",
            "телефон +", "dial abc").forEach { assertNull(it, parsePhoneCommand(it)) }
    }

    @Test fun incompleteOrCompositeRequestsAreNotActions() {
        listOf("", "   ", "значок камеры", "открой", "open content://items", "open https://example.org",
            "туда и громче", "громче\nтише", "камера и таймер 1 мин", "alarm 11:00; open settings",
            "таймер на", "map " + "x".repeat(256)).forEach { assertNull(it, parsePhoneCommand(it)) }
    }
}

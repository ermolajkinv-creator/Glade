package dev.glade.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale
import kotlin.math.roundToInt

internal enum class PhoneAction(val title: Int) {
    TIMER(R.string.phone_timer),
    ALARM(R.string.phone_alarm),
    ALARMS(R.string.phone_alarms),
    SET_VOLUME(R.string.phone_volume),
    QUIETER(R.string.phone_quieter),
    LOUDER(R.string.phone_louder),
    VOLUME_PANEL(R.string.phone_volume_panel),
    SOUND(R.string.phone_sound),
    SETTINGS(R.string.phone_settings),
    DISPLAY(R.string.phone_display),
    WIFI(R.string.phone_wifi),
    BLUETOOTH(R.string.phone_bluetooth),
    BATTERY(R.string.phone_battery),
    APPLICATIONS(R.string.phone_applications),
    LOCATION(R.string.phone_location),
    CAMERA(R.string.phone_camera),
    DIAL(R.string.phone_dial),
    MAP(R.string.phone_map)
}

/** The preview and dispatch share the same parsed value. Amount is seconds for a
 * timer, minutes after midnight for an alarm and percent for media volume. */
internal data class PhoneCommand(
    val action: PhoneAction, val argument: String = "", val amount: Int = 0
) {
    val title: Int get() = action.title
}

private val spaces = Regex("""\p{Zs}+""")
private val openVerb = Regex("""^(?:open|show|launch|открой|открыть|покажи|запусти|запустить) """, RegexOption.IGNORE_CASE)
private const val SET_RU = "(?:(?:поставь|установи|поставить|установить) )?"
private val timerPattern = Regex(
    SET_RU + """таймер (?:на )?([0-9]{1,5}) ?(с|сек|секунд[ауы]?|м|мин|минут[ауы]?|ч|час|часа|часов)"""
)
private val englishTimerPattern = Regex(
    """(?:(?:set|start) (?:a )?)?timer (?:for )?([0-9]{1,5}) ?(s|secs?|seconds?|m|mins?|minutes?|h|hrs?|hours?)"""
)
private val alarmPattern = Regex(
    """(?:${SET_RU}будильник (?:на )?|(?:set (?:an )?)?alarm (?:(?:for|at) )?)""" +
        """([0-9]{1,2}):([0-9]{2})(?: ?(am|pm))?"""
)
private val volumePattern = Regex(
    """(?:(?:сделай |${SET_RU})громкость (?:медиа )?(?:на )?|(?:set )?(?:media )?volume (?:to )?)""" +
        """([0-9]{1,3})(?: ?%| процентов| процента| процент| percent)?"""
)
private val dialPattern = Regex(
    """(?:dial|call|набери|набрать|позвони|позвонить|телефон) (?:номер |по номеру )?(\+?[0-9(][0-9 ()-]*[0-9])"""
)
private val mapPattern = Regex(
    """(?:maps?|find on (?:the )?map|карта|карты|карту|найди на карте|на карте) (.+)""", RegexOption.IGNORE_CASE
)

private fun twoDigits(value: Int) = value.toString().padStart(2, '0')

/** Parse complete RU/EN requests only. Arguments never select an Android action. */
internal fun parsePhoneCommand(text: String): PhoneCommand? {
    if (text.isBlank() || text.length > 256 || text.any { it.isISOControl() }) return null
    val original = spaces.replace(text.trim(), " ").replaceFirst(openVerb, "").removeSuffix(".")
    val query = original.lowercase(Locale.ROOT)
    val action = when (query) {
        "settings", "system settings", "настройки", "настройки системы", "настройки телефона" -> PhoneAction.SETTINGS
        "wifi", "wi-fi", "wi‑fi", "wi fi", "вайфай", "вай-фай", "настройки wi-fi", "wifi settings" -> PhoneAction.WIFI
        "bluetooth", "блютуз", "блютус", "настройки bluetooth", "bluetooth settings" -> PhoneAction.BLUETOOTH
        "яркость", "экран", "дисплей", "настройки экрана", "brightness", "display", "display settings" -> PhoneAction.DISPLAY
        "звук", "звуки", "настройки звука", "sound", "sound settings" -> PhoneAction.SOUND
        "громкость", "панель громкости", "volume", "volume panel" -> PhoneAction.VOLUME_PANEL
        "потише", "тише", "сделай тише", "volume down", "quieter" -> PhoneAction.QUIETER
        "погромче", "громче", "сделай громче", "volume up", "louder" -> PhoneAction.LOUDER
        "батарея", "батарею", "аккумулятор", "расход батареи", "battery", "battery usage" -> PhoneAction.BATTERY
        "настройки приложений", "управление приложениями", "app settings", "manage apps" -> PhoneAction.APPLICATIONS
        "геолокация", "геолокацию", "местоположение", "location", "location settings" -> PhoneAction.LOCATION
        "будильники", "будильник", "alarms" -> PhoneAction.ALARMS
        "camera", "камеру", "камера" -> PhoneAction.CAMERA
        "dialer", "phone", "телефон", "звонилка", "звонилку", "набор номера" -> PhoneAction.DIAL
        "maps", "map", "карты", "карта", "карту" -> PhoneAction.MAP
        else -> null
    }
    if (action != null) return PhoneCommand(action)

    val timer = timerPattern.matchEntire(query) ?: englishTimerPattern.matchEntire(query)
    if (timer != null) {
        val scale = when (timer.groupValues[2].first()) {
            'ч', 'h' -> 3600
            'м', 'm' -> 60
            else -> 1
        }
        val seconds = timer.groupValues[1].toInt() * scale
        // AlarmClock.EXTRA_LENGTH requires a positive duration shorter than a day.
        if (seconds !in 1..86399) return null
        val duration = listOf(seconds / 3600, seconds / 60 % 60, seconds % 60)
            .joinToString(":") { twoDigits(it) }
        return PhoneCommand(PhoneAction.TIMER, duration, seconds)
    }
    alarmPattern.matchEntire(query)?.let {
        val hour = it.groupValues[1].toInt()
        val minute = it.groupValues[2].toInt()
        val period = it.groupValues[3]
        if (minute > 59 || hour > 23 || period.isNotEmpty() && hour !in 1..12) return null
        val h = when (period) {
            "am" -> hour % 12
            "pm" -> hour % 12 + 12
            else -> hour
        }
        return PhoneCommand(PhoneAction.ALARM, twoDigits(h) + ":" + twoDigits(minute), h * 60 + minute)
    }
    volumePattern.matchEntire(query)?.let {
        val amount = it.groupValues[1].toInt()
        if (amount > 100) return null
        return PhoneCommand(PhoneAction.SET_VOLUME, "$amount%", amount)
    }
    dialPattern.matchEntire(query)?.let {
        val input = it.groupValues[1]
        val digits = input.filter { c -> c in '0'..'9' }
        if (digits.length !in 2..15) return null
        return PhoneCommand(PhoneAction.DIAL, if (input.startsWith('+')) "+$digits" else digits)
    }
    mapPattern.matchEntire(original)?.let {
        val place = it.groupValues[1]
        if (place.none(Char::isLetterOrDigit)) return null
        return PhoneCommand(PhoneAction.MAP, place)
    }
    return null
}

private fun Context.changeMediaVolume(command: PhoneCommand): Boolean {
    val audio = getSystemService(AudioManager::class.java) ?: return false
    if (audio.isVolumeFixed) return false
    val stream = AudioManager.STREAM_MUSIC
    val flags = AudioManager.FLAG_SHOW_UI
    when (command.action) {
        PhoneAction.LOUDER -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, flags)
        PhoneAction.QUIETER -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, flags)
        PhoneAction.SET_VOLUME -> {
            if (command.amount !in 0..100) return false
            val minimum = if (Build.VERSION.SDK_INT >= 28) audio.getStreamMinVolume(stream) else 0
            val maximum = audio.getStreamMaxVolume(stream)
            if (maximum <= minimum) return false
            val step = minimum + ((maximum - minimum) * command.amount / 100f).roundToInt()
            audio.setStreamVolume(stream, step, flags)
        }
        else -> return false
    }
    return true
}

/** Only dispatched after confirmation. A successful dispatch opens the target
 * app or sends the volume request, it cannot guarantee completion by another app. */
internal fun Context.executePhone(command: PhoneCommand): Boolean {
    return try {
        val intent = when (command.action) {
            PhoneAction.LOUDER, PhoneAction.QUIETER, PhoneAction.SET_VOLUME -> return changeMediaVolume(command)
            PhoneAction.TIMER -> {
                if (command.amount !in 1..86399) return false
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, command.amount)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            PhoneAction.ALARM -> {
                if (command.amount !in 0..1439) return false
                Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, command.amount / 60)
                    .putExtra(AlarmClock.EXTRA_MINUTES, command.amount % 60)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            }
            PhoneAction.ALARMS -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            PhoneAction.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
            PhoneAction.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            PhoneAction.WIFI -> Intent(Settings.ACTION_WIFI_SETTINGS)
            PhoneAction.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            PhoneAction.SOUND -> Intent(Settings.ACTION_SOUND_SETTINGS)
            PhoneAction.VOLUME_PANEL -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_VOLUME)
                else Intent(Settings.ACTION_SOUND_SETTINGS)
            PhoneAction.BATTERY -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            PhoneAction.APPLICATIONS -> Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
            PhoneAction.LOCATION -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            PhoneAction.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            // Always leave the final call to the user in the system dialer.
            PhoneAction.DIAL -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", command.argument, null))
            PhoneAction.MAP -> if (command.argument.isEmpty()) {
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS)
            } else Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(command.argument)))
        }
        if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        open(intent)
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
}

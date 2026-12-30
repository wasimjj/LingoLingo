package java.time

import java.util.Locale
import java.time.format.TextStyle
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import kotlinx.datetime.Instant as KInstant
import kotlinx.datetime.LocalDate as KDate
import kotlinx.datetime.LocalDateTime as KDateTime

/** The few java.time types the shared code uses, on kotlinx-datetime. */
class LocalDate internal constructor(internal val k: KDate) : Comparable<LocalDate> {
    val dayOfWeek: DayOfWeek get() = DayOfWeek.entries[k.dayOfWeek.isoDayNumber - 1]
    fun plusDays(n: Long) = LocalDate(k.plus(n, DateTimeUnit.DAY))
    fun minusDays(n: Long) = plusDays(-n)
    fun isBefore(o: LocalDate) = k < o.k
    fun isAfter(o: LocalDate) = k > o.k
    fun toEpochDay() = k.toEpochDays().toLong()
    /** That day of the same Monday-to-Sunday week. */
    fun with(d: DayOfWeek) = plusDays((d.ordinal - dayOfWeek.ordinal).toLong())
    fun atTime(hour: Int, minute: Int) = LocalDateTime(KDateTime(k.year, k.monthNumber, k.dayOfMonth, hour, minute))
    override fun compareTo(other: LocalDate) = k.compareTo(other.k)
    override fun equals(other: Any?) = other is LocalDate && other.k == k
    override fun hashCode() = k.hashCode()
    override fun toString() = k.toString()

    companion object {
        fun now(): LocalDate = LocalDateTime.now().toLocalDate()
        fun of(y: Int, m: Int, d: Int) = LocalDate(KDate(y, m, d))
        fun ofEpochDay(n: Long) = LocalDate(KDate.fromEpochDays(n.toInt()))
        fun parse(s: String) = LocalDate(KDate.parse(s))
    }
}

class LocalDateTime internal constructor(internal val k: KDateTime) {
    val hour: Int get() = k.hour
    fun toLocalDate() = LocalDate(k.date)
    fun toInstant(offset: ZoneOffset) = Instant(k.toInstant(offset.k))
    fun atZone(zone: ZoneId) = ZonedDateTime(k.toInstant(zone.k), zone)

    companion object { fun now() = LocalDateTime(KInstant.fromEpochMilliseconds(System.currentTimeMillis()).toLocalDateTime(TimeZone.currentSystemDefault())) }
}

class ZoneOffset private constructor(internal val k: UtcOffset) { companion object { val UTC = ZoneOffset(UtcOffset.ZERO) } }

class ZoneId internal constructor(internal val k: TimeZone) {
    companion object {
        fun systemDefault() = ZoneId(TimeZone.currentSystemDefault())
        fun of(id: String) = ZoneId(TimeZone.of(id))
    }
}

class Instant internal constructor(internal val k: KInstant) : Comparable<Instant> {
    override fun compareTo(other: Instant) = k.compareTo(other.k)
    fun toEpochMilli() = k.toEpochMilliseconds()
    fun atZone(zone: ZoneId) = ZonedDateTime(k, zone)
    override fun toString() = k.toString()

    companion object {
        fun ofEpochMilli(ms: Long) = Instant(KInstant.fromEpochMilliseconds(ms))
        fun parse(s: String) = Instant(KInstant.parse(s))
    }
}

class ZonedDateTime internal constructor(private val at: KInstant, internal val zone: ZoneId) {
    val hour: Int get() = at.toLocalDateTime(zone.k).hour
    fun toLocalDate() = LocalDate(at.toLocalDateTime(zone.k).date)
    fun toInstant() = Instant(at)

    companion object {
        fun of(y: Int, m: Int, d: Int, h: Int, min: Int, s: Int, nano: Int, zone: ZoneId) = ZonedDateTime(KDateTime(y, m, d, h, min, s, nano).toInstant(zone.k), zone)
    }
}

enum class DayOfWeek {
    MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY;

    fun getDisplayName(style: TextStyle, locale: Locale): String {
        val c = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian!!)
        c.locale = locale.ns
        val names = if (style == TextStyle.NARROW) c.veryShortStandaloneWeekdaySymbols else c.shortWeekdaySymbols
        return names[(ordinal + 1) % 7] as String // Apple's weeks start on Sunday
    }
}

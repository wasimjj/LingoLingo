package java.time.format

import java.time.ZonedDateTime
import java.util.Locale
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSDateFormatterMediumStyle
import platform.Foundation.NSDateFormatterNoStyle
import platform.Foundation.NSDateFormatterShortStyle
import platform.Foundation.NSDateFormatterStyle
import platform.Foundation.dateWithTimeIntervalSince1970

enum class TextStyle { SHORT, NARROW }
enum class FormatStyle(internal val ns: NSDateFormatterStyle) { SHORT(NSDateFormatterShortStyle), MEDIUM(NSDateFormatterMediumStyle) }

class DateTimeFormatter private constructor(private val date: NSDateFormatterStyle, private val time: NSDateFormatterStyle) {
    fun format(t: ZonedDateTime): String = NSDateFormatter().run {
        dateStyle = date; timeStyle = time; locale = Locale.getDefault().ns
        stringFromDate(NSDate.dateWithTimeIntervalSince1970(t.toInstant().toEpochMilli() / 1000.0))
    }

    companion object {
        fun ofLocalizedDate(d: FormatStyle) = DateTimeFormatter(d.ns, NSDateFormatterNoStyle)
        fun ofLocalizedTime(t: FormatStyle) = DateTimeFormatter(NSDateFormatterNoStyle, t.ns)
        fun ofLocalizedDateTime(d: FormatStyle, t: FormatStyle = d) = DateTimeFormatter(d.ns, t.ns)
    }
}

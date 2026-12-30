@file:Suppress("UNUSED_PARAMETER")
package android.text.format

import android.content.Context
import java.util.Locale
import platform.Foundation.NSDate
import platform.Foundation.NSDateIntervalFormatter
import platform.Foundation.NSRelativeDateTimeFormatter
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT

object DateUtils {
    const val MINUTE_IN_MILLIS = 60_000L
    const val FORMAT_SHOW_DATE = 1
    const val FORMAT_ABBREV_MONTH = 2
    const val FORMAT_NO_YEAR = 4

    private fun date(ms: Long) = NSDate.dateWithTimeIntervalSince1970(ms / 1000.0)

    fun getRelativeTimeSpanString(at: Long, now: Long, step: Long): CharSequence = NSRelativeDateTimeFormatter().run {
        locale = Locale.getDefault().ns
        localizedStringForDate(date(at - (at - now) % step), relativeToDate = date(now))
    }

    /** "5 – 11 Jan", in the interface language. */
    fun formatDateRange(context: Context, from: Long, to: Long, flags: Int): String = NSDateIntervalFormatter().run {
        locale = Locale.getDefault().ns
        timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
        dateTemplate = "MMMd"
        stringFromDate(date(from), toDate = date(to))
    }
}

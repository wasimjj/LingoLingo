package java.time.temporal

import java.time.LocalDate
import kotlinx.datetime.daysUntil

enum class ChronoUnit { DAYS; fun between(a: LocalDate, b: LocalDate): Long = a.k.daysUntil(b.k).toLong() }

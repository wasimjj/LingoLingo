@file:Suppress("unused")
package kotlin.text

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

enum class Charsets { UTF_8 }

fun String.toByteArray(charset: Charsets = Charsets.UTF_8): ByteArray = encodeToByteArray()
fun String(bytes: ByteArray, charset: Charsets = Charsets.UTF_8): String = bytes.decodeToString()
fun String.lowercase(locale: Locale): String = lowercase()
fun Char.titlecase(locale: Locale): String = titlecase()

private val SPEC = Regex("%(?:(\\d+)\\$)?(0)?(\\d+)?(?:\\.(\\d+))?([dsfx%])")

/** The part of Java's format the app uses: %s, %d, %1$d, %02d, %.1f, %02x and %%. */
fun String.format(vararg args: Any?): String {
    var next = 0
    return SPEC.replace(this) { m ->
        val (index, zero, width, precision, kind) = m.destructured
        if (kind == "%") return@replace "%"
        val v = args[if (index.isEmpty()) next++ else index.toInt() - 1]
        val s = when (kind) {
            "f" -> fixed((v as Number).toDouble(), precision.ifEmpty { "6" }.toInt())
            "x" -> if (v is Byte) (v.toInt() and 0xff).toString(16) else (v as Number).toLong().toString(16)
            "d" -> (v as Number).toLong().toString()
            else -> v.toString()
        }
        if (width.isEmpty()) s else s.padStart(width.toInt(), if (zero.isEmpty()) ' ' else '0')
    }
}

private fun fixed(v: Double, digits: Int): String {
    val scale = 10.0.pow(digits).toLong()
    val n = (abs(v) * scale).roundToLong()
    val sign = if (v < 0 && n != 0L) "-" else ""
    return sign + n / scale + if (digits == 0) "" else "." + (n % scale).toString().padStart(digits, '0')
}

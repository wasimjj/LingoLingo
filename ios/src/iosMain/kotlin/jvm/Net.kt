package java.net

import java.io.IOException

class SocketTimeoutException : IOException("timeout")

object URLEncoder {
    fun encode(s: String, charset: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xff).toChar()
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_" -> append(c)
                c == ' ' -> append('+')
                else -> append('%').append(c.code.toString(16).uppercase().padStart(2, '0'))
            }
        }
    }
}

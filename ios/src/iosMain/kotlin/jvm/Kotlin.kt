// Names every Kotlin file on Android sees without an import. In package kotlin so the shared sources compile unchanged.
@file:Suppress("unused", "UNCHECKED_CAST")
package kotlin

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO as NativeIO
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRecursiveLock
import platform.Foundation.timeIntervalSince1970
import kotlin.math.PI
import kotlin.math.pow
import kotlin.reflect.KClass

typealias Volatile = kotlin.concurrent.Volatile

object System {
    fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()
    fun nanoTime(): Long = (NSProcessInfo.processInfo.systemUptime * 1e9).toLong()
}

object Math {
    fun toRadians(degrees: Double) = degrees / 180.0 * PI
    fun pow(a: Double, b: Double) = a.pow(b)
}

@PublishedApi internal val monitor = NSRecursiveLock()

/** shortcut: one re-entrant lock for every object, enough for the few short sections that use it. */
inline fun <R> synchronized(lock: Any, block: () -> R): R {
    monitor.lock()
    try { return block() } finally { monitor.unlock() }
}

val <T : Any> KClass<T>.java: KClass<T> get() = this
val Dispatchers.IO: CoroutineDispatcher get() = this.NativeIO

class Thread(val run: Any, val name: String)

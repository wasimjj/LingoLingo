package java.util.concurrent

import kotlinx.cinterop.ExperimentalForeignApi
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import platform.darwin.dispatch_sync

fun interface Callable<T> { fun call(): T }
class Future<T>(private val wait: () -> T) { fun get(): T = wait() }

/** One background thread at a time, in order (an iOS serial queue). */
@OptIn(ExperimentalForeignApi::class)
class ExecutorService internal constructor() {
    private val queue = dispatch_queue_create("records", null)
    fun execute(block: () -> Unit) = dispatch_async(queue) { block() }
    fun <T> submit(c: Callable<T>) = Future { var r: Result<T>? = null; dispatch_sync(queue) { r = runCatching { c.call() } }; r!!.getOrThrow() }
}


object Executors { fun newSingleThreadExecutor(factory: (Any) -> Any) = ExecutorService() }

class ConcurrentHashMap<K, V> {
    private val map = HashMap<K, V>()
    fun getOrPut(key: K, make: () -> V): V = synchronized(this) { map[key] } ?: make().let { v -> synchronized(this) { map.getOrPut(key) { v } } }
    operator fun get(key: K): V? = synchronized(this) { map[key] }
    operator fun set(key: K, value: V) { synchronized(this) { map[key] = value } }
}

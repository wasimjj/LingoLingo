package java.util.concurrent

import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_SEC
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_time

enum class TimeUnit { SECONDS }

/** For a count of one, which is all the tests use. */
class CountDownLatch(count: Int) {
    init { require(count == 1) }
    private val s = dispatch_semaphore_create(0)
    fun countDown() { dispatch_semaphore_signal(s) }
    fun await() { dispatch_semaphore_wait(s, DISPATCH_TIME_FOREVER); countDown() }
    fun await(n: Long, unit: TimeUnit): Boolean = dispatch_semaphore_wait(s, dispatch_time(DISPATCH_TIME_NOW, n * NSEC_PER_SEC.toLong())) == 0L
}

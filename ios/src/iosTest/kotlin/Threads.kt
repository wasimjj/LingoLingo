package kotlin.concurrent

import java.util.concurrent.CountDownLatch
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue

class TestThread(private val done: CountDownLatch) { fun join() = done.await() }
fun thread(block: () -> Unit): TestThread {
    val done = CountDownLatch(1)
    dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { try { block() } finally { done.countDown() } }
    return TestThread(done)
}

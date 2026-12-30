package com.multilingo.app.net

import android.content.Context
import java.io.IOException
import java.io.toByteArray
import java.io.toNSData
import java.net.SocketTimeoutException
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLErrorTimedOut
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait

/** Waits for the answer on the calling background thread, as Android's does. */
class HttpTransport(private val timeoutMs: Int = 20_000) : ApiClient.Transport {
    override fun send(method: String, url: String, body: String?, bearer: String?): Pair<Int, String> {
        val ask = NSMutableURLRequest(uRL = NSURL.URLWithString(url) ?: throw IOException("Bad address"))
        ask.setTimeoutInterval(timeoutMs / 1000.0)
        ask.setHTTPMethod(method)
        ask.setValue("application/json", forHTTPHeaderField = "Accept")
        bearer?.let { ask.setValue("Bearer $it", forHTTPHeaderField = "Authorization") }
        body?.let { ask.setValue("application/json; charset=utf-8", forHTTPHeaderField = "Content-Type"); ask.setHTTPBody(it.encodeToByteArray().toNSData()) }
        var answer: Pair<Int, String>? = null
        var error: Long? = null
        val done = dispatch_semaphore_create(0)
        NSURLSession.sharedSession.dataTaskWithRequest(ask) { data, response, e ->
            error = e?.code
            (response as? NSHTTPURLResponse)?.let { answer = it.statusCode.toInt() to (data?.toByteArray()?.decodeToString() ?: "") }
            dispatch_semaphore_signal(done)
        }.resume()
        dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        if (error == NSURLErrorTimedOut) throw SocketTimeoutException()
        if (error != null) throw IOException("Network error $error")
        return answer ?: throw IOException("No answer")
    }
}

/** Hidden, as in the store version of the Android app. */
@Suppress("UNUSED_PARAMETER")
object GoogleSignIn {
    const val available = false
    suspend fun idToken(activity: Context): ApiResult<String?> = ApiResult.Ok(null)
}

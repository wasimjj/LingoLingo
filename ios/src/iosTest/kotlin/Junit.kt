@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlin.ExperimentalStdlibApi::class)
package org.junit

import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo

typealias Test = kotlin.test.Test

/** Tests open files relative to app/. */
@Suppress("unused", "DEPRECATION")
@kotlin.native.EagerInitialization
private val folder = (NSProcessInfo.processInfo.environment["SPEAKO_APP"] as? String)?.let { NSFileManager.defaultManager.changeCurrentDirectoryPath(it) }

/** JUnit 4's order of arguments: message first. */
object Assert {
    fun assertEquals(expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual)
    fun assertEquals(message: String, expected: Any?, actual: Any?) = kotlin.test.assertEquals(expected, actual, message)
    fun assertEquals(expected: Double, actual: Double, delta: Double) = kotlin.test.assertEquals(expected, actual, delta)
    fun assertEquals(expected: Float, actual: Float, delta: Float) = kotlin.test.assertEquals(expected, actual, delta)
    fun assertEquals(message: String, expected: Float, actual: Float, delta: Float) = kotlin.test.assertEquals(expected, actual, delta, message)
    fun assertNotEquals(a: Any?, b: Any?) = kotlin.test.assertNotEquals(a, b)
    fun assertArrayEquals(a: LongArray, b: LongArray) = kotlin.test.assertContentEquals(a, b)
    fun assertArrayEquals(a: IntArray, b: IntArray) = kotlin.test.assertContentEquals(a, b)
    fun assertTrue(ok: Boolean) = kotlin.test.assertTrue(ok)
    fun assertTrue(message: String, ok: Boolean) = kotlin.test.assertTrue(ok, message)
    fun assertFalse(ok: Boolean) = kotlin.test.assertFalse(ok)
    fun assertFalse(message: String, ok: Boolean) = kotlin.test.assertFalse(ok, message)
    fun assertNull(v: Any?) = kotlin.test.assertNull(v)
    fun assertNull(message: String, v: Any?) = kotlin.test.assertNull(v, message)
    fun assertNotNull(v: Any?) { kotlin.test.assertNotNull(v) }
    fun assertNotNull(message: String, v: Any?) { kotlin.test.assertNotNull(v, message) }
}

object Assume { fun assumeTrue(ok: Boolean) { if (!ok) println("skipped: a file is missing") } }

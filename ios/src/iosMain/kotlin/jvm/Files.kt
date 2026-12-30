@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package java.io

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy

open class IOException(message: String? = null) : Exception(message)
class FileNotFoundException(message: String) : IOException(message)

class File(val path: String) : Comparable<File> {
    constructor(dir: File, name: String) : this(dir.path + "/" + name)
    val name: String get() = path.substringAfterLast('/')
    val isFile: Boolean get() = exists()
    fun listFiles(filter: (File) -> Boolean = { true }): List<File>? =
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(path, null)?.map { File(this, it as String) }?.filter(filter)
    override fun compareTo(other: File) = path.compareTo(other.path)
    fun exists() = NSFileManager.defaultManager.fileExistsAtPath(path)
    fun mkdirs() = NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null)
    fun delete() = NSFileManager.defaultManager.removeItemAtPath(path, null)
    fun inputStream() = InputStream(this)
    fun readBytes(): ByteArray = NSData.dataWithContentsOfFile(path)?.toByteArray() ?: throw FileNotFoundException(path)
    fun readText(charset: Charsets = Charsets.UTF_8) = readBytes().decodeToString()
    /** Complete or not at all: iOS writes a new file and swaps it in. */
    fun writeBytes(b: ByteArray) { if (!b.toNSData().writeToFile(path, atomically = true)) throw IOException("Cannot write $path") }
}

class InputStream internal constructor(private val file: File) {
    fun bufferedReader(charset: Charsets = Charsets.UTF_8) = Reader(file)
}
class Reader internal constructor(private val file: File) : AutoCloseable {
    fun readText() = file.readText()
    override fun close() {}
}

fun NSData.toByteArray(): ByteArray = ByteArray(length.toInt()).also { a -> if (a.isNotEmpty()) a.usePinned { memcpy(it.addressOf(0), bytes, length) } }
fun ByteArray.toNSData(): NSData = memScoped { NSData.create(bytes = allocArrayOf(this@toNSData), length = size.toULong()) }

package kotlin

import java.io.File

class TestClass { val classLoader: TestClass? get() = this; fun getResource(path: String): File? = File("src/test/resources/" + path.removePrefix("/")) }
@Suppress("UnusedReceiverParameter") val Any.javaClass: TestClass get() = TestClass()
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter") fun System.getenv(name: String): String = ""
fun <T : Comparable<T>> sortedSetOf(vararg items: T): MutableSet<T> = items.sorted().toMutableSet()
fun <K, V : Any> MutableMap<K, V>.merge(key: K, value: V, join: (V, V) -> V) { this[key] = this[key]?.let { join(it, value) } ?: value }
val File.extension: String get() = name.substringAfterLast('.', "")
fun File.walkTopDown(): Sequence<File> = sequenceOf(this) + listFiles().orEmpty().asSequence().flatMap { it.walkTopDown() }

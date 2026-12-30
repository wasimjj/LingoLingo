package kotlin.collections

fun <T : Comparable<T>> Iterable<T>.toSortedSet(): Set<T> = sorted().toSet()

fun <K, V> MutableMap<K, V>.putIfAbsent(key: K, value: V): V? = this[key] ?: run { put(key, value); null }

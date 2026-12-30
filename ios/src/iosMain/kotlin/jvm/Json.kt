package org.json

/** Android's own org.json, as far as the app uses it: same coercions, same defaults. */
class JSONException(message: String) : Exception(message)

class JSONObject() {
    private val map = LinkedHashMap<String, Any>()

    constructor(text: String) : this() { map.putAll((Parser(text).all() as? JSONObject ?: throw JSONException("Not an object")).map) }
    constructor(from: Map<*, *>) : this() { from.forEach { (k, v) -> map[k as String] = wrap(v) } }

    fun put(name: String, value: Any?): JSONObject { if (value == null) map.remove(name) else map[name] = checked(value); return this }
    fun opt(name: String): Any? = map[name]
    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")
    fun has(name: String) = name in map
    fun isNull(name: String) = map[name].let { it == null || it === NULL }
    fun remove(name: String): Any? = map.remove(name)
    fun keys(): Iterator<String> = map.keys.iterator()
    fun length() = map.size
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray(map.keys)

    fun getString(name: String) = str(get(name))
    fun getInt(name: String) = int(get(name)) ?: bad(name, "int")
    fun getLong(name: String) = long(get(name)) ?: bad(name, "long")
    fun getDouble(name: String) = double(get(name)) ?: bad(name, "double")
    fun getBoolean(name: String) = bool(get(name)) ?: bad(name, "boolean")
    fun getJSONObject(name: String) = get(name) as? JSONObject ?: bad(name, "JSONObject")
    fun getJSONArray(name: String) = get(name) as? JSONArray ?: bad(name, "JSONArray")
    fun optString(name: String, fallback: String = "") = map[name]?.let(::str) ?: fallback
    fun optString(name: String, fallback: String?): String? = map[name]?.let(::str) ?: fallback
    fun optInt(name: String, fallback: Int = 0) = int(map[name]) ?: fallback
    fun optLong(name: String, fallback: Long = 0) = long(map[name]) ?: fallback
    fun optDouble(name: String, fallback: Double = Double.NaN) = double(map[name]) ?: fallback
    fun optBoolean(name: String, fallback: Boolean = false) = bool(map[name]) ?: fallback
    fun optJSONObject(name: String) = map[name] as? JSONObject
    fun optJSONArray(name: String) = map[name] as? JSONArray

    override fun toString() = buildString { write(this@JSONObject, this) }
    internal fun entries() = map.entries

    companion object {
        @kotlin.native.HiddenFromObjC // a macro in Apple's C headers
        val NULL: Any = object { override fun toString() = "null" }
        fun quote(s: String) = buildString { quoted(s, this) }
    }
}

class JSONArray() {
    private val list = ArrayList<Any>()

    constructor(text: String) : this() { list.addAll((Parser(text).all() as? JSONArray ?: throw JSONException("Not an array")).list) }
    constructor(from: Collection<*>) : this() { from.forEach { list.add(wrap(it)) } }

    fun put(value: Any?): JSONArray { list.add(value?.let(::checked) ?: JSONObject.NULL); return this }
    fun length() = list.size
    fun opt(i: Int): Any? = list.getOrNull(i)
    fun get(i: Int): Any = list.getOrNull(i) ?: throw JSONException("Index $i out of range")
    fun isNull(i: Int) = opt(i).let { it == null || it === JSONObject.NULL }

    fun getString(i: Int) = str(get(i))
    fun getInt(i: Int) = int(get(i)) ?: bad("$i", "int")
    fun getLong(i: Int) = long(get(i)) ?: bad("$i", "long")
    fun getDouble(i: Int) = double(get(i)) ?: bad("$i", "double")
    fun getBoolean(i: Int) = bool(get(i)) ?: bad("$i", "boolean")
    fun getJSONObject(i: Int) = get(i) as? JSONObject ?: bad("$i", "JSONObject")
    fun getJSONArray(i: Int) = get(i) as? JSONArray ?: bad("$i", "JSONArray")
    fun optString(i: Int, fallback: String = "") = opt(i)?.let(::str) ?: fallback
    fun optString(i: Int, fallback: String?): String? = opt(i)?.let(::str) ?: fallback
    fun optInt(i: Int, fallback: Int = 0) = int(opt(i)) ?: fallback
    fun optLong(i: Int, fallback: Long = 0) = long(opt(i)) ?: fallback
    fun optDouble(i: Int, fallback: Double = Double.NaN) = double(opt(i)) ?: fallback
    fun optJSONObject(i: Int) = opt(i) as? JSONObject
    fun optJSONArray(i: Int) = opt(i) as? JSONArray

    override fun toString() = buildString { write(this@JSONArray, this) }
    internal fun items(): List<Any> = list
}

private fun bad(name: String, type: String): Nothing = throw JSONException("Value at $name is not a $type")
private fun checked(v: Any): Any = if (v is Double && !v.isFinite() || v is Float && !v.isFinite()) throw JSONException("Forbidden number $v") else v
private fun wrap(v: Any?): Any = when (v) { null -> JSONObject.NULL; is Map<*, *> -> JSONObject(v); is Collection<*> -> JSONArray(v); else -> v }

private fun str(v: Any): String = if (v is Number) number(v) else v.toString()
private fun int(v: Any?): Int? = when (v) { is Number -> v.toInt(); is String -> v.toDoubleOrNull()?.toInt(); else -> null }
private fun long(v: Any?): Long? = when (v) { is Number -> v.toLong(); is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong(); else -> null }
private fun double(v: Any?): Double? = when (v) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull(); else -> null }
private fun bool(v: Any?): Boolean? = when (v) { is Boolean -> v; is String -> when (v.lowercase()) { "true" -> true; "false" -> false; else -> null }; else -> null }

private fun number(n: Number): String {
    val d = n.toDouble()
    return if ((n is Double || n is Float) && d == d.toLong().toDouble()) d.toLong().toString() else n.toString()
}

private fun write(v: Any?, out: StringBuilder) {
    when (v) {
        is JSONObject -> { out.append('{'); var first = true; for ((k, x) in v.entries()) { if (!first) out.append(','); first = false; quoted(k, out); out.append(':'); write(x, out) }; out.append('}') }
        is JSONArray -> { out.append('['); v.items().forEachIndexed { i, x -> if (i > 0) out.append(','); write(x, out) }; out.append(']') }
        is Number -> out.append(number(v))
        is Boolean -> out.append(v.toString())
        null, JSONObject.NULL -> out.append("null")
        else -> quoted(v.toString(), out)
    }
}

private fun quoted(s: String, out: StringBuilder) {
    out.append('"')
    for (c in s) when (c) {
        '"', '\\' -> out.append('\\').append(c)
        '\n' -> out.append("\\n"); '\r' -> out.append("\\r"); '\t' -> out.append("\\t")
        else -> if (c < ' ') out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
    }
    out.append('"')
}

private class Parser(private val s: String) {
    private var i = 0

    fun all(): Any { val v = value(); space(); if (i < s.length) fail(); return v }

    private fun fail(): Nothing = throw JSONException("Unexpected text at $i")
    private fun space() { while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t' || s[i] == '\uFEFF')) i++ }
    private fun peek(): Char { space(); return if (i < s.length) s[i] else fail() }
    private fun take(c: Char): Boolean = (peek() == c).also { if (it) i++ }

    private fun value(): Any = when (peek()) {
        '{' -> { i++; val o = JSONObject(); if (!take('}')) do { if (peek() != '"') fail(); val k = string(); if (!take(':')) fail(); o.put(k, value()) } while (more('}')); o }
        '[' -> { i++; val a = JSONArray(); if (!take(']')) do a.put(value()) while (more(']')); a }
        '"' -> string()
        else -> word()
    }

    private fun more(end: Char): Boolean = when { take(',') -> true; take(end) -> false; else -> fail() }

    private fun word(): Any {
        val from = i
        while (i < s.length && s[i] !in ",]}: \n\r\t") i++
        return when (val w = s.substring(from, i)) {
            "true" -> true; "false" -> false; "null" -> JSONObject.NULL
            else -> w.toIntOrNull() ?: w.toLongOrNull() ?: w.toDoubleOrNull() ?: fail()
        }
    }

    private fun string(): String {
        i++
        val from = i
        while (i < s.length && s[i] != '"' && s[i] != '\\') i++
        if (i < s.length && s[i] == '"') return s.substring(from, i++) // almost every string has no escapes
        val b = StringBuilder().append(s, from, i)
        while (true) {
            if (i >= s.length) fail()
            when (val c = s[i++]) {
                '"' -> return b.toString()
                '\\' -> when (val e = if (i < s.length) s[i++] else fail()) {
                    'n' -> b.append('\n'); 't' -> b.append('\t'); 'r' -> b.append('\r'); 'b' -> b.append('\b'); 'f' -> b.append('\u000c')
                    'u' -> { if (i + 4 > s.length) fail(); b.append((s.substring(i, i + 4).toIntOrNull(16) ?: fail()).toChar()); i += 4 }
                    else -> b.append(e)
                }
                else -> b.append(c)
            }
        }
    }
}

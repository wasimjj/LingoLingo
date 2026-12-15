package com.multilingo.app.data

import android.content.Context
import com.multilingo.app.BuildConfig
import com.multilingo.app.data.records.V1Map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A course as listed in the content index, with the explanation languages that are complete. */
data class CourseInfo(val id: String, val target: String, val explainLangs: List<String>, val levels: List<Int>)

data class LoadedCourse(val packs: List<CoursePack>, val course: Course) {
    val levels: List<LevelPack> get() = packs.flatMap { it.levels }.sortedBy { it.ordinal }
    val vocab: Map<String, VocabEntry> by lazy { packs.flatMap { it.vocab.entries }.associate { it.key to it.value } }
    val sentences: Map<String, SentenceEntry> by lazy { packs.flatMap { it.sentences.entries }.associate { it.key to it.value } }
    val grammar: Map<String, GrammarEntry> by lazy { packs.flatMap { it.grammar.entries }.associate { it.key to it.value } }
    val scenarios: Map<String, ScenarioPack> by lazy { packs.flatMap { it.scenarios.entries }.associate { it.key to it.value } }
    val episodes: Map<String, EpisodePack> by lazy { packs.flatMap { it.episodes.entries }.associate { it.key to it.value } }
    val explain: String get() = packs.first().explain
    val target: String get() = packs.first().target
    val pronunciationNotes: Map<String, Any?> get() = packs.first().pronunciationNotes
}

/**
 * Content packs: the copy bundled in the APK always works offline; packs downloaded from the server
 * (newer versions, checked against their SHA-256) take precedence when present.
 */
class PackRepository(private val context: Context) {
    private val downloaded = PackFiles(File(context.filesDir, "packs").apply { mkdirs() })

    private fun readBundled(name: String): String? = runCatching {
        context.assets.open("packs/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    private fun read(name: String): String? = downloaded.read(name) ?: readBundled(name)

    fun index(): JSONObject = JSONObject(read("index.json") ?: readBundled("index.json") ?: error("No content index bundled"))

    fun registry(): LanguageRegistry = LanguageRegistry.parse(index().optJSONArray("languages") ?: JSONArray())

    fun courses(): List<CourseInfo> {
        val arr = index().optJSONArray("courses") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            val ex = c.optJSONArray("explain") ?: JSONArray()
            CourseInfo(c.getString("id"), c.getString("target"),
                // Test builds also offer languages still being translated (untranslated texts show in English).
                (0 until ex.length()).map { ex.getJSONObject(it) }.filter { it.optBoolean("complete") || BuildConfig.DEBUG }.map { it.getString("lang") },
                c.optJSONArray("levels")?.let { l -> (0 until l.length()).map { l.getInt(it) } } ?: emptyList())
        }
    }

    fun load(courseId: String, explain: String): LoadedCourse {
        val packs = index().getJSONArray("packs").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }
            .filter { it.getString("course") == courseId && it.getString("explain") == explain }
            .sortedBy { it.optInt("stage") }
            .map { PackParser.parse(read(it.getString("file")) ?: error("Missing pack ${it.getString("file")}")) }
            // Every pack passes here, bundled or downloaded, so a release build cannot hold an unapproved outcome.
            .map { OutcomeFilter.apply(it, allowDrafts = BuildConfig.DEBUG) }
        if (packs.isEmpty()) throw PackFormatException("No content for $courseId in $explain")
        return LoadedCourse(packs, PackAdapter.toCourse(packs))
    }

    fun v1Maps(): Map<String, V1Map> = listOf("es", "de", "fr").mapNotNull { id ->
        readBundled("v1-map-$id.json")?.let { id to V1Map.parse(it) }
    }.toMap()

    /** Saves a downloaded pack only if its size (when known) and SHA-256 match the index entry. */
    fun storeDownloaded(name: String, bytes: ByteArray, sha256: String, size: Long? = null): Boolean =
        downloaded.storeVerified(name, bytes, sha256, size)

    fun storeIndex(json: String): Boolean = downloaded.replace("index.json", json.toByteArray(Charsets.UTF_8))

    /** Packs whose server checksum differs from what we have. */
    fun outdated(serverIndex: JSONObject): List<JSONObject> {
        val local = index().optJSONArray("packs") ?: JSONArray()
        val have = (0 until local.length()).associate { local.getJSONObject(it).let { p -> p.getString("id") to p.optString("sha256") } }
        val remote = serverIndex.optJSONArray("packs") ?: return emptyList()
        return (0 until remote.length()).map { remote.getJSONObject(it) }.filter { have[it.getString("id")] != it.optString("sha256") }
    }
}

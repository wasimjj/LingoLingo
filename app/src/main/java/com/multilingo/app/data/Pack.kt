package com.multilingo.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * A compiled content pack (format 3): one course (learning language) for one explanation language and
 * one stage. Produced by tools/content/compile.py. Nothing here assumes a particular language pair.
 */
data class CoursePack(
    val courseId: String,
    val target: String,
    val explain: String,
    val version: Int,
    val complete: Boolean,
    val title: String?,
    val nativeName: String,
    val ttsLocale: String,
    val rtl: Boolean,
    val flag: String,
    val stage: StageInfo,
    val levels: List<LevelPack>,
    val vocab: Map<String, VocabEntry>,
    val sentences: Map<String, SentenceEntry>,
    val grammar: Map<String, GrammarEntry>,
    val scenarios: Map<String, ScenarioPack>,
    /** General pronunciation notes for speakers of [explain] (stress rules, symbol key…). */
    val pronunciationNotes: Map<String, Any?>,
    /** Small words (articles, pronouns, verb forms…) that are not taught as vocabulary, so a tap can still explain them. */
    val words: Map<String, WordEntry> = emptyMap(),
    /** The sounds of the language, taught with words of this pack (content/<course>/pron/<lang>.yaml, "sounds"). */
    val sounds: List<SoundSection> = emptyList(),
    /** Kami Newsroom: one short news story per level, with a challenge on its words. */
    val episodes: Map<String, EpisodePack> = emptyMap(),
)

/** One sound of the language: how to make it, and groups of course words ([groups] hold vocab ids) to hear and compare. */
data class SoundSection(val id: String, val review: String, val title: String, val body: String, val groups: List<Pair<String, List<String>>>)

data class StageInfo(val ordinal: Int, val title: String?, val cefr: List<String>)

data class LevelPack(
    val id: String,
    val ordinal: Int,
    val stage: Int,
    val cefr: String,
    val title: String,
    val description: String?,
    /** What the learner will be able to do, with its review state. Release builds only ever hold approved ones. */
    val outcomes: List<Outcome>,
    /** CEFR bands of the grammar the level teaches. Empty = unavailable: never replaced by the hand-written [cefr]. */
    val coverage: List<String>,
    val units: List<UnitPack>,
    val scenarios: List<String>,
    val test: LevelTest,
    /** The level's newsroom episode, if it has one. */
    val episode: String? = null,
)

data class LevelTest(val passMark: Int, val vocab: List<String>, val sentences: List<String>)

data class UnitPack(
    val id: String,
    val title: String,
    val description: String?,
    val tip: String?,
    val grammar: List<String>,
    val lessons: List<LessonPack>,
    val outcomes: List<Outcome>,
    /** Items that appear for the first time in the course in this unit. */
    val newVocab: List<String>,
    val newSentences: List<String>,
    /** Scenarios of the level that use the unit's words. */
    val situations: List<String>,
)

/** Who has checked a learning outcome. An unknown or missing state counts as an unreviewed draft. */
enum class ReviewState(val approved: Boolean) {
    DRAFT_AI(false), DRAFT_HUMAN(false), REVIEWED(true), PUBLISHED(true);

    companion object {
        fun of(code: String?): ReviewState = entries.firstOrNull { it.name.lowercase(Locale.ROOT) == code } ?: DRAFT_AI
    }
}

data class Outcome(val text: String, val review: ReviewState)

/** The rule that keeps unapproved outcomes and newsroom episodes away from learners: only builds that allow drafts may hold them. */
object OutcomeFilter {
    fun apply(pack: CoursePack, allowDrafts: Boolean): CoursePack = if (allowDrafts) pack else pack.copy(
        levels = pack.levels.map { l ->
            l.copy(outcomes = approved(l.outcomes), units = l.units.map { it.copy(outcomes = approved(it.outcomes)) },
                episode = l.episode?.takeIf { pack.episodes[it]?.review?.approved == true })
        },
        episodes = pack.episodes.filterValues { it.review.approved }, // unreviewed stories are not published either
    )

    private fun approved(all: List<Outcome>) = all.filter { it.review.approved }
}

enum class LessonKind { LEARN, PRACTICE, LISTENING, SPEAKING, REVIEW, CHECKPOINT }

data class LessonPack(val id: String, val kind: LessonKind, val title: String?, val vocab: List<String>, val sentences: List<String>)

data class VocabEntry(
    val id: String,
    val text: String,
    val pos: String,
    val gender: String?,
    val plural: String?,
    /** Feminine form of adjectives and some nouns (e.g. grand -> grande), with its IPA. */
    val feminine: String?,
    val feminineIpa: String?,
    val ipa: String?,
    val syllables: List<String>,
    val stress: Int?,
    val register: String,
    val emoji: String?,
    val related: List<String>,
    val examples: List<String>,
    val expressions: List<String>,
    val gloss: List<String>,
    val note: String?,
    val usage: String?,
    /** Pronunciation guide written for speakers of the pack's explanation language. */
    val respelling: String?,
    val stressNote: String?,
    /** "tts" = device text-to-speech (no recorded audio yet). */
    val audio: String,
    val review: String,
)

/** A glossary word: [text] as it appears in sentences, [of] the dictionary form it comes from (être for "est"). */
data class WordEntry(val id: String, val text: String, val ipa: String?, val of: String?, val gloss: List<String>, val note: String?, val review: String = "draft_ai")

data class SentenceEntry(val id: String, val text: String, val alt: List<String>, val tr: String?, val trAlt: List<String>, val note: String?,
                         val from: String? = null, val how: String? = null)

/** An interactive conversation. Character lines are in the learning language; [tr]/[hint] in the explanation language. */
data class ScenarioPack(
    val id: String,
    val category: String,
    val cefr: String,
    val unlockLevel: Int,
    val setting: String?,
    val vocab: List<String>,
    val grammar: List<String>,
    val title: String,
    val description: String?,
    val context: String?,
    val reviewNote: String?,
    /** A scene of a story mission: its goals and lines are not shown beforehand, and it is only played as written. */
    val story: Boolean,
    val characters: List<ScenarioCharacter>,
    val objectives: List<ScenarioObjective>,
    val retry: List<String>,
    val start: String,
    val turns: Map<String, ScenarioTurn>,
)

data class ScenarioCharacter(val id: String, val voice: String?, val name: String?)
data class ScenarioObjective(val id: String, val text: String?)
data class ScenarioTurn(val id: String, val by: String, val say: String, val tr: String?, val hint: String?, val end: Boolean, val replies: List<ScenarioReply>)
data class ScenarioReply(val id: String, val next: String, val objective: String?, val accept: List<String>, val keywords: List<List<String>>,
    /** Words the free part (`*`) may not start with: "Je suis serveur." does not say a name. */
    val unless: List<String> = emptyList())

/**
 * A Kami Newsroom episode (docs/NEWSROOM_PROPOSAL.md): two presenters read a short funny story made of words the level has taught
 * ([vocab]) and at most three [new] ones, then the learner answers [challenge]. Lines are in the learning language; [EpisodeLine.tr]
 * and [title] in the explanation language.
 */
data class EpisodePack(
    val id: String,
    val level: Int,
    val emoji: String?,
    val title: String,
    val headline: String,
    val headlineTr: String?,
    val cast: List<String>,
    val vocab: List<String>,
    val new: List<String>,
    val lines: List<EpisodeLine>,
    /** "high", "mid" and "low": what is said after the challenge, by score. */
    val outro: Map<String, EpisodeLine>,
    val challenge: List<ChallengeItem>,
    val review: ReviewState,
    /** Who a guest plays, in the learner's language ("The teacher"); presenters are shown by their own names. */
    val roleNames: Map<String, String> = emptyMap(),
    /** A guest who is no person (the dog) is drawn as this picture; the cast member only lends the voice. */
    val guestEmoji: Map<String, String> = emptyMap(),
)

/** [face] and [gesture] name an expression and a pose of the cast; [show] is a picture on the studio screen; [gag] is the joke's line. */
data class EpisodeLine(val id: String, val by: String, val say: String, val tr: String?, val face: String, val gesture: String,
                       val show: String?, val gag: Boolean, val beat: Float)

/** One challenge question. Which fields are set depends on [type]: meaning, write, blank, listen, order, build or truefalse. */
data class ChallengeItem(
    val type: String,
    val word: String?,
    val line: String?,
    val answer: String?,
    val truth: Boolean?,
    val options: List<String>,
    val accept: List<String>,
    val tiles: List<String>,
    val say: String?,
    val tr: String?,
    val prompt: String?,
)

data class GrammarEntry(val id: String, val cefr: String, val title: String?, val summary: String?, val body: String?, val examples: List<String>)

class PackFormatException(message: String) : Exception(message)

object PackParser {
    const val FORMAT = 3

    fun parse(json: String): CoursePack {
        val o = runCatching { JSONObject(json) }.getOrElse { throw PackFormatException("Pack is not valid JSON") }
        if (o.optInt("format") != FORMAT) throw PackFormatException("Unsupported pack format ${o.optInt("format")}")
        val meta = o.getJSONObject("pack")
        val course = o.getJSONObject("course")
        val stage = o.getJSONObject("stage")
        return CoursePack(
            courseId = course.getString("id"),
            target = course.getString("target"),
            explain = meta.getString("explain"),
            version = meta.optInt("version", 1),
            complete = meta.optBoolean("complete", false),
            title = course.str("title"),
            nativeName = course.optString("native_name", course.getString("target")),
            ttsLocale = course.optString("tts", course.getString("target")),
            rtl = course.optString("direction") == "rtl",
            flag = course.optString("flag", ""),
            stage = StageInfo(stage.getInt("ordinal"), stage.str("title"), stage.optJSONArray("cefr").strings()),
            levels = o.getJSONArray("levels").objects().map(::level),
            vocab = o.optJSONObject("vocab").entries { id, v -> vocab(id, v) },
            sentences = o.optJSONObject("sentences").entries { id, s ->
                SentenceEntry(id, s.getString("text"), s.optJSONArray("alt").strings(), s.str("tr"), s.optJSONArray("tr_alt").strings(), s.str("note"), s.str("from"), s.str("how"))
            },
            grammar = o.optJSONObject("grammar").entries { id, g ->
                GrammarEntry(id, g.optString("cefr"), g.str("title"), g.str("summary"), g.str("body"), g.optJSONArray("examples").strings())
            },
            scenarios = o.optJSONObject("scenarios").entries { id, sc -> scenario(id, sc) },
            pronunciationNotes = o.optJSONObject("pronunciation")?.optJSONObject("general")?.toMap() ?: emptyMap(),
            words = o.optJSONObject("words").entries { id, w ->
                WordEntry(id, w.getString("text"), w.str("ipa"), w.str("of"), w.optJSONArray("gloss").strings(), w.str("note"), w.optString("review", "draft_ai"))
            },
            sounds = o.optJSONObject("pronunciation")?.optJSONArray("sounds").let { a ->
                (0 until (a?.length() ?: 0)).map { i ->
                    val s = a!!.getJSONObject(i)
                    val g = s.optJSONArray("groups")
                    SoundSection(s.getString("id"), s.optString("review", "draft_ai"), s.getString("title"), s.getString("body"),
                        (0 until (g?.length() ?: 0)).map { j -> g!!.getJSONObject(j).let { it.getString("label") to it.optJSONArray("words").strings() } })
                }
            },
            episodes = o.optJSONObject("episodes").entries { id, e -> episode(id, e) },
        )
    }

    private fun level(l: JSONObject): LevelPack {
        val test = l.optJSONObject("test") ?: JSONObject()
        return LevelPack(
            id = l.getString("id"), ordinal = l.getInt("ordinal"), stage = l.getInt("stage"), cefr = l.optString("cefr"),
            title = l.str("title") ?: l.getString("id"), description = l.str("description"),
            outcomes = levelOutcomes(l),
            coverage = l.optJSONArray("coverage").strings(),
            units = l.getJSONArray("units").objects().map { u ->
                UnitPack(
                    id = u.getString("id"), title = u.str("title") ?: u.getString("id"), description = u.str("description"),
                    tip = u.str("tip"), grammar = u.optJSONArray("grammar").strings(),
                    lessons = u.getJSONArray("lessons").objects().map { k ->
                        LessonPack(
                            id = k.getString("id"),
                            kind = runCatching { LessonKind.valueOf(k.optString("kind", "learn").uppercase()) }.getOrDefault(LessonKind.LEARN),
                            title = k.str("title"), vocab = k.optJSONArray("vocab").strings(), sentences = k.optJSONArray("sentences").strings(),
                        )
                    },
                    outcomes = outcomes(u.optJSONArray("outcomes")),
                    newVocab = u.optJSONArray("new_vocab").strings(),
                    newSentences = u.optJSONArray("new_sentences").strings(),
                    situations = u.optJSONArray("situations").strings(),
                )
            },
            scenarios = l.optJSONArray("scenarios").strings(),
            test = LevelTest(test.optInt("pass_mark", 80), test.optJSONArray("vocab").strings(), test.optJSONArray("sentences").strings()),
            episode = l.str("episode"),
        )
    }

    private fun outcomes(a: JSONArray?): List<Outcome> =
        a?.objects().orEmpty().mapNotNull { o -> o.str("text")?.let { Outcome(it, ReviewState.of(o.str("review"))) } }

    /** Packs built before review states existed have plain `goals` only. Nobody approved those, so they are drafts. */
    private fun levelOutcomes(l: JSONObject): List<Outcome> =
        if (l.has("outcomes")) outcomes(l.optJSONArray("outcomes"))
        else l.optJSONArray("goals").strings().map { Outcome(it, ReviewState.DRAFT_AI) }

    private fun scenario(id: String, s: JSONObject) = ScenarioPack(
        id = id, category = s.optString("category"), cefr = s.optString("cefr"), unlockLevel = s.optInt("unlock_level", 1),
        setting = s.str("setting"), vocab = s.optJSONArray("vocab").strings(), grammar = s.optJSONArray("grammar").strings(),
        title = s.str("title") ?: id, description = s.str("description"), context = s.str("context"), reviewNote = s.str("review_note"), story = s.optBoolean("story"),
        characters = s.optJSONArray("characters")?.objects().orEmpty().map { ScenarioCharacter(it.getString("id"), it.str("voice"), it.str("name")) },
        objectives = s.optJSONArray("objectives")?.objects().orEmpty().map { ScenarioObjective(it.getString("id"), it.str("text")) },
        retry = s.optJSONArray("retry").strings(),
        start = s.getString("start"),
        turns = s.getJSONArray("turns").objects().associate { t ->
            t.getString("id") to ScenarioTurn(
                id = t.getString("id"), by = t.getString("by"), say = t.getString("say"), tr = t.str("tr"), hint = t.str("hint"),
                end = t.optBoolean("end"),
                replies = t.optJSONArray("replies")?.objects().orEmpty().map { r ->
                    ScenarioReply(
                        id = r.getString("id"), next = r.getString("next"), objective = r.str("objective"),
                        accept = r.optJSONArray("accept").strings(),
                        keywords = r.optJSONArray("keywords")?.let { g -> (0 until g.length()).map { g.optJSONArray(it).strings() } }.orEmpty(),
                        unless = r.optJSONArray("unless").strings(),
                    )
                },
            )
        },
    )

    private fun episode(id: String, e: JSONObject): EpisodePack {
        fun line(id: String, l: JSONObject) = EpisodeLine(id, l.getString("by"), l.getString("say"), l.str("tr"), l.optString("face", "neutral"),
            l.optString("gesture", "talk"), l.str("show"), l.optBoolean("gag"), l.optDouble("beat", 0.6).toFloat())
        return EpisodePack(
            id = id, level = e.getInt("level"), emoji = e.str("emoji"), title = e.str("title") ?: e.getString("headline"),
            headline = e.getString("headline"), headlineTr = e.str("headline_tr"),
            cast = e.optJSONArray("cast")?.objects().orEmpty().map { it.getString("id") },
            roleNames = e.optJSONArray("cast")?.objects().orEmpty().mapNotNull { c -> c.str("name")?.let { c.getString("id") to it } }.toMap(),
            guestEmoji = e.optJSONArray("cast")?.objects().orEmpty().mapNotNull { c -> c.str("emoji")?.let { c.getString("id") to it } }.toMap(),
            vocab = e.optJSONArray("vocab").strings(), new = e.optJSONArray("new").strings(),
            lines = e.getJSONArray("lines").objects().map { line(it.getString("id"), it) },
            outro = e.optJSONObject("outro").entries { k, o -> line(k, o) },
            challenge = e.optJSONArray("challenge")?.objects().orEmpty().map { q ->
                ChallengeItem(
                    type = q.getString("type"), word = q.str("word"), line = q.str("line"),
                    answer = q.opt("answer") as? String, truth = q.opt("answer") as? Boolean,
                    options = q.optJSONArray("options").strings(), accept = q.optJSONArray("accept").strings(), tiles = q.optJSONArray("tiles").strings(),
                    say = q.str("say"), tr = q.str("tr"), prompt = q.str("prompt"),
                )
            },
            review = ReviewState.of(e.str("review")),
        )
    }

    private fun vocab(id: String, v: JSONObject) = VocabEntry(
        id = id, text = v.getString("text"), pos = v.optString("pos"), gender = v.str("gender"), plural = v.str("plural"),
        feminine = v.str("feminine"), feminineIpa = v.str("feminine_ipa"),
        ipa = v.str("ipa"), syllables = v.optJSONArray("syllables").strings(),
        stress = if (v.has("stress") && !v.isNull("stress")) v.optInt("stress") else null,
        register = v.optString("register", "neutral").ifBlank { "neutral" }, emoji = v.str("emoji"),
        related = v.optJSONArray("related").strings(), examples = v.optJSONArray("examples").strings(),
        expressions = v.optJSONArray("expressions").strings(), gloss = v.optJSONArray("gloss").strings(),
        note = v.str("note"), usage = v.str("usage"), respelling = v.str("respelling"), stressNote = v.str("stress_note"),
        audio = v.optString("audio", "tts"), review = v.optString("review", "draft_ai"),
    )
}

/**
 * Turns one or more stage packs of the same course and explanation language into the [Course] model
 * the exercise engine already uses. Each pack lesson becomes a playable lesson; units keep their titles,
 * descriptions and tips. Exercises are therefore identical for every language pair.
 */
object PackAdapter {
    fun toCourse(packs: List<CoursePack>): Course {
        require(packs.isNotEmpty()) { "No packs" }
        val first = packs.first()
        require(packs.all { it.courseId == first.courseId && it.explain == first.explain }) { "Packs must share course and explanation language" }
        val vocab = packs.flatMap { it.vocab.entries }.associate { it.key to it.value }
        val sentences = packs.flatMap { it.sentences.entries }.associate { it.key to it.value }
        val units = packs.sortedBy { it.stage.ordinal }.flatMap { it.levels }.sortedBy { it.ordinal }.flatMap { level ->
            level.units.map { u ->
                CourseUnit(
                    id = u.id, title = u.title, description = u.description ?: "", tip = u.tip ?: "",
                    lessons = u.lessons.map { k ->
                        Lesson(
                            id = k.id,
                            kind = k.kind,
                            title = k.title ?: u.title,
                            words = k.vocab.mapNotNull { vocab[it] }.filter { it.gloss.isNotEmpty() }.map { v ->
                                Word(v.text, v.gloss.first(), v.emoji, v.gloss.drop(1), first.explain, v.id)
                            },
                            sentences = k.sentences.mapNotNull { sentences[it] }.filter { it.tr != null }.map { s ->
                                Sentence(s.text, s.tr!!, s.trAlt, s.alt, s.id, s.from?.let { f -> s.how?.let { Rewrite(f, it) } })
                            },
                        )
                    },
                )
            }
        }
        // An episode is a lesson nobody opens from the path: its words get item refs, so the existing spaced repetition schedules them.
        val episodes = packs.flatMap { it.episodes.values }.sortedBy { it.level }.map { e ->
            Lesson(e.id, e.title, (e.vocab + e.new).mapNotNull { vocab[it] }.filter { it.gloss.isNotEmpty() }.map { v ->
                Word(v.text, v.gloss.first(), v.emoji, v.gloss.drop(1), first.explain, v.id)
            }, emptyList())
        }
        return Course(
            id = first.courseId,
            title = first.title ?: first.nativeName,
            nativeTitle = first.nativeName,
            locale = first.ttsLocale,
            flag = first.flag,
            units = units,
            episodes = episodes,
        )
    }
}

// --- org.json helpers -------------------------------------------------------------------------------

private fun JSONObject.str(key: String): String? = if (has(key) && !isNull(key)) optString(key).takeIf { it.isNotEmpty() } else null

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it, null) }

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

private fun <T> JSONObject?.entries(f: (String, JSONObject) -> T): Map<String, T> {
    if (this == null) return emptyMap()
    val out = LinkedHashMap<String, T>()
    keys().forEach { k -> optJSONObject(k)?.let { out[k] = f(k, it) } }
    return out
}

private fun JSONObject.toMap(): Map<String, Any?> {
    val out = LinkedHashMap<String, Any?>()
    keys().forEach { k ->
        out[k] = when (val v = opt(k)) {
            is JSONObject -> v.toMap()
            is JSONArray -> (0 until v.length()).map { v.opt(it) }
            JSONObject.NULL -> null
            else -> v
        }
    }
    return out
}

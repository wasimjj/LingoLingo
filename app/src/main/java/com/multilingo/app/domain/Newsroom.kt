package com.multilingo.app.domain

import com.multilingo.app.data.Course
import com.multilingo.app.data.EpisodePack
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.Word
import kotlin.random.Random

/** Kami Newsroom (docs/NEWSROOM_PROPOSAL.md): an episode's challenge as exercises of the lesson engine, and how it ends. */
object Newsroom {
    /**
     * One exercise per question, in the episode's order. Every question but true/false tests one of the story's words, through the
     * item of the lesson that taught it (or of the episode, for its new words), so spaced repetition and mistakes work as in lessons.
     */
    fun challenge(ep: EpisodePack, course: Course, index: ItemIndex, random: Random): List<Exercise> {
        val lines = ep.lines.associateBy { it.id }
        fun word(id: String?): Pair<ItemRef, Word>? = id?.let(index::ref)?.let { r -> (course.resolve(r) as? Word)?.let { r to it } }
        val words = (ep.vocab + ep.new).mapNotNull(::word).map { it.second }
        val pool = ep.lines.flatMap { AnswerChecker.tokenize(it.say) }
        return ep.challenge.mapNotNull { q ->
            val w = word(q.word)
            val line = q.line?.let(lines::get)
            when (q.type) {
                "truefalse" -> q.truth?.let { Exercise.TrueFalse(q.say.orEmpty(), q.tr, it) }
                "meaning" -> w?.let { (ref, v) ->
                    val opts = (listOf(v.native) + words.map { it.native }.filter { it != v.native }.distinct().shuffled(random).take(3)).shuffled(random)
                    Exercise.SelectTranslation(ref, v.target, fromTarget = true, options = opts, correctIndex = opts.indexOf(v.native))
                }
                "write" -> w?.let { (ref, v) -> Exercise.TypeAnswer(ref, v.target, v.acceptedNative) }
                "blank" -> if (w == null || line == null || q.answer == null) null else {
                    val at = Regex("(?<!\\w)" + Regex.escape(q.answer) + "(?!\\w)").find(line.say) ?: return@mapNotNull null
                    val opts = (q.options + q.answer).shuffled(random)
                    Exercise.FillBlank(w.first, line.say.substring(0, at.range.first).trim(), line.say.substring(at.range.last + 1).trim(), line.tr.orEmpty(),
                        opts, opts.indexOf(q.answer), line.say)
                }
                "listen" -> if (w == null || line == null) null else {
                    val tokens = AnswerChecker.tokenize(line.say)
                    val lowered = tokens.map { it.lowercase() }.toSet()
                    val extra = pool.filter { it.lowercase() !in lowered }.distinctBy { it.lowercase() }.shuffled(random).take(3)
                    Exercise.ListenTap(w.first, line.say, (tokens + extra).shuffled(random), listOf(line.say))
                }
                "order" -> if (w == null || line == null) null else
                    Exercise.WordBank(w.first, line.tr.orEmpty(), buildTarget = true, bank = AnswerChecker.tokenize(line.say).shuffled(random), accepted = q.accept.ifEmpty { listOf(line.say) })
                "build" -> w?.let { Exercise.WordBank(it.first, q.prompt.orEmpty(), buildTarget = true, bank = q.tiles.shuffled(random), accepted = q.accept) }
                else -> null // a type this app does not know yet: skipped, never a crash
            }
        }
    }

    /** Which closing line the presenters say: "high" from 80 %, "mid" from 50 %, else "low". */
    fun outro(percent: Int) = when { percent >= 80 -> "high"; percent >= 50 -> "mid"; else -> "low" }

    /** Stars like a conversation's, from the share of first-try answers. */
    fun stars(percent: Int) = when { percent >= 90 -> 3; percent >= 70 -> 2; percent >= 50 -> 1; else -> 0 }
}

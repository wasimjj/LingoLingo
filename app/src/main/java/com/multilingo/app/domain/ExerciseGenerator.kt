package com.multilingo.app.domain

import com.multilingo.app.data.Course
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.Lesson
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

data class GeneratorOptions(
    /** Include listening exercises (needs working text-to-speech and the setting enabled). */
    val listening: Boolean = true,
    val maxReviewItems: Int = 10,
    /** Include speaking exercises (needs a speech recognizer on the device). */
    val speaking: Boolean = true,
    /** The most steps a lesson may take (see [LessonSteps]). */
    val maxSteps: Int = Int.MAX_VALUE,
)

/** How long a lesson is: 10 steps in level 1, one more per level, 15 at most. */
object LessonSteps {
    fun budget(level: Int) = (9 + level).coerceAtMost(15)

    /** Lessons that introduce content always ask every item once; the others only repeat, so they may take a sample. */
    fun teaches(kind: LessonKind) = kind == LessonKind.LEARN || kind == LessonKind.PRACTICE || kind == LessonKind.SPEAKING

    fun count(l: Lesson, level: Int): Int {
        val w = l.words.size
        val s = l.sentences.size
        val full = if (l.kind == LessonKind.SPEAKING) 2 * s + w else w + (if (w >= 3) 1 else 0) + 2 * s + minOf(2, w)
        return minOf(full, if (teaches(l.kind)) maxOf(budget(level), w + s) else budget(level))
    }
}

/**
 * Comparison forms of a course's texts, worked out once and shared by every generator of that course. Before this, each
 * multiple-choice question normalised every word of the course again (2 s on the main thread: the M4.0 "not responding").
 */
class CourseTexts(course: Course) {
    val allWords: List<Pair<ItemRef, Word>> = course.lessons.flatMap { l ->
        l.words.mapIndexed { i, w -> ItemRef(l.id, ItemKind.WORD, i) to w }
    }
    val words: List<Word> = allWords.map { it.second }
    val allSentences: List<Sentence> = course.lessons.flatMap { it.sentences }
    private val norm = ConcurrentHashMap<String, String>()
    private val tokens = ConcurrentHashMap<String, List<String>>()

    fun norm(s: String): String = norm.getOrPut(s) { AnswerChecker.normalize(s) }
    fun tokens(s: String): List<String> = tokens.getOrPut(s) { AnswerChecker.tokenize(s) }

    /** All words of sentences, then of vocabulary, of at least 3 letters: the pool for fill-in-the-blank. */
    val blankPool: List<String> by lazy {
        (allSentences.flatMap { tokens(it.target) } + allWords.flatMap { tokens(it.second.target) }).filter { it.length >= 3 }
    }
}

/**
 * Builds exercises from lesson data. Generation is deterministic for a given [Random] seed,
 * which keeps tests stable.
 */
class ExerciseGenerator(private val course: Course, private val random: Random = Random.Default, private val texts: CourseTexts = CourseTexts(course)) {

    private val allSentences: List<Sentence> get() = texts.allSentences

    fun forLesson(lesson: Lesson, options: GeneratorOptions = GeneratorOptions()): List<Exercise> = shorten(lesson, full(lesson, options), options.maxSteps)

    /** Keeps the order. Every item keeps one question before any item gets a second one. */
    private fun shorten(lesson: Lesson, all: List<Exercise>, max: Int): List<Exercise> {
        if (all.size <= max) return all
        val single = all.indices.filter { all[it] !is Exercise.MatchPairs }
        val first = (if (lesson.kind == LessonKind.LISTENING) single.sortedBy { all[it] !is Exercise.ListenTap } else single).distinctBy { all[it].items.single() }
        val keep = if (LessonSteps.teaches(lesson.kind)) first else {
            val (words, sentences) = first.shuffled(random).partition { all[it].items.single().kind == ItemKind.WORD }
            val s = sentences.take(maxOf(max / 2, max - words.size))
            s + words.take(max - s.size)
        }
        // Matching first: it repeats the most words in one step.
        val more = (all.indices - keep.toSet()).sortedBy { all[it] !is Exercise.MatchPairs }
        val kept = (keep + more.take(maxOf(0, max - keep.size))).toSet()
        return all.filterIndexed { i, _ -> i in kept }
    }

    /** A full lesson: introduce each word, match pairs, then sentence work in a mixed order. */
    private fun full(lesson: Lesson, options: GeneratorOptions): List<Exercise> {
        if (lesson.kind == LessonKind.SPEAKING) return forSpeaking(lesson, options)
        val intro = ArrayList<Exercise>()
        val wordRefs = lesson.words.indices.map { ItemRef(lesson.id, ItemKind.WORD, it) }
        wordRefs.forEachIndexed { i, ref ->
            val w = lesson.words[i]
            intro += if (w.emoji != null) pictureSelect(ref, w) ?: selectTranslation(ref, w, fromTarget = true)
            else selectTranslation(ref, w, fromTarget = true)
        }
        val practice = ArrayList<Exercise>()
        if (lesson.words.size >= 3) practice += matchPairs(wordRefs.zip(lesson.words).take(5))
        lesson.sentences.forEachIndexed { i, s ->
            val ref = ItemRef(lesson.id, ItemKind.SENTENCE, i)
            practice += wordBank(ref, s, buildTarget = true)
            practice += when (i % 3) {
                0 -> typeAnswer(ref, s)
                1 -> if (options.listening) listenTap(ref, s) else wordBank(ref, s, buildTarget = false)
                else -> fillBlank(ref, s) ?: typeAnswer(ref, s)
            }
        }
        // Two reverse checks on random words of this lesson.
        wordRefs.zip(lesson.words).shuffled(random).take(2).forEach { (ref, w) ->
            practice += selectTranslation(ref, w, fromTarget = false)
        }
        return intro + practice.shuffled(random)
    }

    /**
     * Speaking lessons: say each sentence (when speech recognition is available), each followed by a
     * written check of the same sentence so the lesson still teaches if speaking is skipped.
     */
    private fun forSpeaking(lesson: Lesson, options: GeneratorOptions): List<Exercise> {
        val out = ArrayList<Exercise>()
        lesson.sentences.forEachIndexed { i, s ->
            val ref = ItemRef(lesson.id, ItemKind.SENTENCE, i)
            if (options.speaking) out += Exercise.Speak(ref, s.target, s.native, s.acceptedTarget)
            out += if (options.listening && i % 2 == 0) listenTap(ref, s) else wordBank(ref, s, buildTarget = true)
        }
        lesson.words.forEachIndexed { i, w ->
            val ref = ItemRef(lesson.id, ItemKind.WORD, i)
            if (options.speaking) out += Exercise.Speak(ref, w.target, w.native, listOf(w.target))
        }
        return out
    }

    /** Exercises for specific items (mistake review or general practice). */
    fun forItems(refs: List<ItemRef>, options: GeneratorOptions = GeneratorOptions()): List<Exercise> {
        val chosen = refs.distinctBy { it.key }.shuffled(random).take(options.maxReviewItems)
        val out = ArrayList<Exercise>()
        val words = chosen.filter { it.kind == ItemKind.WORD }.mapNotNull { r -> (course.resolve(r) as? Word)?.let { r to it } }
        if (words.size >= 4) out += matchPairs(words.take(5))
        for (ref in chosen) {
            when (val item = course.resolve(ref)) {
                is Word -> out += when (random.nextInt(3)) {
                    0 -> selectTranslation(ref, item, fromTarget = false)
                    1 -> typeAnswer(ref, item)
                    else -> selectTranslation(ref, item, fromTarget = true)
                }
                is Sentence -> out += when (random.nextInt(4)) {
                    0 -> wordBank(ref, item, buildTarget = true)
                    1 -> typeAnswer(ref, item)
                    2 -> if (options.listening) listenTap(ref, item) else wordBank(ref, item, buildTarget = false)
                    else -> fillBlank(ref, item) ?: wordBank(ref, item, buildTarget = true)
                }
            }
        }
        return out.shuffled(random)
    }

    /** The questions answered wrong the first time and nothing else. Of a matching exercise only the pairs that were wrong. */
    fun forMistakes(mistakes: List<FirstMistake>): List<Exercise> {
        val same = mistakes.map { it.exercise }.filter { it !is Exercise.MatchPairs }
        val asked = same.flatMap { it.items }.toSet()
        val pairs = mistakes.flatMap { (it.answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty() }.distinct().filter { it !in asked }
        return same + pairs.mapNotNull { ref -> (course.resolve(ref) as? Word)?.let { selectTranslation(ref, it, fromTarget = true) } }
    }

    // --- Builders -------------------------------------------------------------------------------

    private fun pictureSelect(ref: ItemRef, w: Word): Exercise? {
        val distractors = texts.words
            .filter { it.emoji != null && it.emoji != w.emoji && !same(it.target, w.target) }
            .distinctBy { it.emoji }
            .shuffled(random).take(3)
        if (distractors.size < 2) return null
        val opts = (distractors + w).shuffled(random)
        return Exercise.PictureSelect(
            item = ref,
            prompt = w.native,
            options = opts.map { Exercise.PictureOption(it.emoji!!, it.target) },
            correctIndex = opts.indexOf(w),
        )
    }

    private fun selectTranslation(ref: ItemRef, w: Word, fromTarget: Boolean): Exercise {
        val target = texts.norm(w.target)
        val native = texts.norm(w.native)
        val pool = texts.words.filter { texts.norm(it.target) != target && texts.norm(it.native) != native }
        val poolSet = pool.toHashSet()
        // Prefer distractors from the same lesson, then from the rest of the course.
        val sameLesson = course.lesson(ref.lessonId)?.words.orEmpty().filter { it in poolSet }
        val distractors = (sameLesson.shuffled(random) + pool.shuffled(random))
            .distinctBy { if (fromTarget) it.native.lowercase() else it.target.lowercase() }
            .take(3)
        val opts = (distractors + w).shuffled(random)
        return Exercise.SelectTranslation(
            item = ref,
            prompt = if (fromTarget) w.target else w.native,
            fromTarget = fromTarget,
            options = opts.map { if (fromTarget) it.native else it.target },
            correctIndex = opts.indexOf(w),
        )
    }

    private fun matchPairs(words: List<Pair<ItemRef, Word>>): Exercise {
        val pairs = words.distinctBy { it.second.native.lowercase() }.distinctBy { it.second.target.lowercase() }
        val n = pairs.size
        return Exercise.MatchPairs(
            pairs = pairs.map { it.second.target to it.second.native },
            refs = pairs.map { it.first },
            leftOrder = (0 until n).shuffled(random),
            rightOrder = (0 until n).shuffled(random),
        )
    }

    private fun wordBank(ref: ItemRef, s: Sentence, buildTarget: Boolean): Exercise {
        val answer = if (buildTarget) s.target else s.native
        val tokens = AnswerChecker.tokenize(answer)
        val lowered = tokens.map { it.lowercase() }.toSet()
        val distractorSource = allSentences.filter { it != s }.flatMap { texts.tokens(if (buildTarget) it.target else it.native) }
        val distractors = distractorSource.filter { it.lowercase() !in lowered }.distinctBy { it.lowercase() }
            .shuffled(random).take(if (tokens.size <= 3) 3 else 4)
        return Exercise.WordBank(
            item = ref,
            prompt = if (buildTarget) s.native else s.target,
            buildTarget = buildTarget,
            bank = (tokens + distractors).shuffled(random),
            accepted = if (buildTarget) s.acceptedTarget else s.acceptedNative,
        )
    }

    private fun typeAnswer(ref: ItemRef, s: Sentence): Exercise = Exercise.TypeAnswer(ref, s.target, s.acceptedNative)
    private fun typeAnswer(ref: ItemRef, w: Word): Exercise = Exercise.TypeAnswer(ref, w.target, w.acceptedNative)

    private fun listenTap(ref: ItemRef, s: Sentence): Exercise {
        val tokens = AnswerChecker.tokenize(s.target)
        val lowered = tokens.map { it.lowercase() }.toSet()
        val distractors = allSentences.filter { it != s }.flatMap { texts.tokens(it.target) }
            .filter { it.lowercase() !in lowered }.distinctBy { it.lowercase() }.shuffled(random).take(3)
        return Exercise.ListenTap(ref, s.target, (tokens + distractors).shuffled(random), s.acceptedTarget)
    }

    private fun fillBlank(ref: ItemRef, s: Sentence): Exercise? {
        val raw = s.target.split(" ")
        // Blank out the longest word, skipping very short function words.
        val candidates = raw.indices.filter { AnswerChecker.tokenize(raw[it]).firstOrNull().orEmpty().length >= 3 }
        if (candidates.isEmpty()) return null
        val idx = candidates.maxBy { raw[it].length }
        val answerToken = AnswerChecker.tokenize(raw[idx]).first()
        val trailing = raw[idx].substringAfter(answerToken, "")
        val leading = raw[idx].substringBefore(answerToken, "")
        val distractors = texts.blankPool.filter { !same(it, answerToken) }.distinctBy { it.lowercase() }
            .shuffled(random).take(2)
        if (distractors.size < 2) return null
        val opts = (distractors + answerToken).shuffled(random)
        return Exercise.FillBlank(
            item = ref,
            before = (raw.take(idx).joinToString(" ") + " " + leading).trim(),
            after = (trailing + " " + raw.drop(idx + 1).joinToString(" ")).trim(),
            hint = s.native,
            options = opts,
            correctIndex = opts.indexOf(answerToken),
            fullSentence = s.target,
        )
    }

    private fun same(a: String, b: String) = texts.norm(a) == texts.norm(b)
}

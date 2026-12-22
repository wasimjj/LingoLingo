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
    /** The course level the session belongs to: crosswords grow with it. */
    val level: Int = 1,
    /** Off only in tests that compare with exercises recorded before crosswords existed. */
    val crosswords: Boolean = true,
)

/**
 * Comparison forms of a course's texts, worked out once and shared by every generator of that course. Before this, each
 * multiple-choice question normalised every word of the course again (2 s on the main thread: the M4.0 "not responding").
 */
open class CourseTexts(course: Course) {
    val allWords: List<Pair<ItemRef, Word>> = course.lessons.flatMap { l ->
        l.words.mapIndexed { i, w -> ItemRef(l.id, ItemKind.WORD, i) to w }
    }
    val words: List<Word> = allWords.map { it.second }
    val allSentences: List<Sentence> = course.lessons.flatMap { it.sentences }
    private val norm = ConcurrentHashMap<String, String>()
    private val tokens = ConcurrentHashMap<String, List<String>>()

    fun norm(s: String): String = norm.getOrPut(s) { AnswerChecker.normalize(s) }
    fun tokens(s: String): List<String> = tokens.getOrPut(s) { AnswerChecker.tokenize(s) }

    /** Everything a word may mean, for all entries with the same text. */
    private val meanings: Map<String, Set<String>> by lazy { words.groupBy({ norm(it.target) }, { w -> w.acceptedNative.map(::norm) }).mapValues { it.value.flatten().toSet() } }

    /** Two words of the course that can mean the same. Offered together, one of two right answers would be marked wrong. */
    open fun rivals(a: Word, b: Word): Boolean = meanings.getValue(norm(a.target)).let { m -> meanings.getValue(norm(b.target)).any { it in m } }

    private val byMeaning: Map<String, List<Word>> by lazy { words.flatMap { w -> w.acceptedNative.map { norm(it) to w } }.groupBy({ it.first }, { it.second }) }

    /** Every word of the course that can mean [native]. */
    fun meaning(native: String): List<Word> = byMeaning[norm(native)].orEmpty()

    private val byTile: Map<String, List<Word>> by lazy { tiles { listOf(it.target) } }
    private val byNativeTile: Map<String, List<Word>> by lazy { tiles { it.acceptedNative } }

    /** Words by the single word that is their whole text, or all of it after an article. */
    private fun tiles(texts: (Word) -> List<String>): Map<String, List<Word>> = words.flatMap { w ->
        texts(w).map { tokens(norm(it)) }.filter { it.size in 1..2 }.map { it.last() to w }
    }.groupBy({ it.first }, { it.second })

    /** The same for single words of sentences, in the learned language or in the learner's. */
    open fun rivalTiles(a: String, b: String, native: Boolean): Boolean {
        val by = if (native) byNativeTile else byTile
        val one = by[norm(a)] ?: return false
        val two = by[norm(b)] ?: return false
        return one.any { x -> two.any { y -> if (native) norm(x.target) == norm(y.target) else rivals(x, y) } }
    }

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

    /** The whole lesson, or one of its [parts]: the same questions, about the words and sentences of that part only. */
    fun forLesson(lesson: Lesson, options: GeneratorOptions = GeneratorOptions(), parts: List<LessonPart> = emptyList(), at: Int = 0): List<Exercise> {
        val part = parts.getOrNull(at) ?: LessonPart(0, lesson.words.indices.toList(), lesson.sentences.indices.toList())
        val match = if (parts.isEmpty()) part.words.take(5).takeIf { part.words.size >= 3 }.orEmpty() else LessonParts.matchWords(parts, at)
        return full(lesson, options, part, match, crossword = parts.isEmpty() || at == LessonParts.crosswordPart(parts))
    }

    /** A full lesson: introduce each word, match pairs, then sentence work in a mixed order. */
    private fun full(lesson: Lesson, options: GeneratorOptions, part: LessonPart, match: List<Int>, crossword: Boolean): List<Exercise> {
        if (lesson.kind == LessonKind.SPEAKING) return forSpeaking(lesson, options, part)
        val intro = ArrayList<Exercise>()
        val wordRefs = part.words.map { ItemRef(lesson.id, ItemKind.WORD, it) }
        wordRefs.forEach { ref ->
            val w = lesson.words[ref.index]
            intro += if (w.emoji != null) pictureSelect(ref, w) ?: selectTranslation(ref, w, fromTarget = true)
            else selectTranslation(ref, w, fromTarget = true)
        }
        val practice = ArrayList<Exercise>()
        // Lessons that go back over known words (checkpoints, reviews) ask them as a crossword instead of pairs, in one part only.
        if (match.isNotEmpty()) {
            val pairs = match.map { ItemRef(lesson.id, ItemKind.WORD, it) to lesson.words[it] }
            val known = options.crosswords && crossword && (lesson.kind == LessonKind.CHECKPOINT || lesson.kind == LessonKind.REVIEW)
            ((if (known) crossword(pairs + wordRefs.map { it to lesson.words[it.index] } + earlier(lesson), options.level) else null) ?: matchPairs(pairs))?.let { practice += it }
        }
        // Lessons that teach ask two questions per sentence. Listening, review and checkpoint lessons go over every sentence the unit
        // taught so far, so one question each: two made a sentence come up 6 to 8 times in a unit (tools/content/repetition.py).
        val revisit = !LessonParts.teaches(lesson.kind)
        part.sentences.forEach { i ->
            val s = lesson.sentences[i]
            val ref = ItemRef(lesson.id, ItemKind.SENTENCE, i)
            val listen = { if (options.listening) listenTap(ref, s) else wordBank(ref, s, buildTarget = false) }
            practice += when {
                !revisit -> wordBank(ref, s, buildTarget = true)
                lesson.kind == LessonKind.LISTENING && i % 3 != 2 -> listen()
                s.rewrite != null -> rewrite(ref, s)
                else -> when (i % 4) {
                    0 -> wordBank(ref, s, buildTarget = true)
                    1 -> listen()
                    2 -> fillBlank(ref, s) ?: typeAnswer(ref, s)
                    else -> typeAnswer(ref, s)
                }
            }
            if (!revisit) practice += if (s.rewrite != null) rewrite(ref, s) else when (i % 3) {
                0 -> typeAnswer(ref, s)
                1 -> listen()
                else -> fillBlank(ref, s) ?: typeAnswer(ref, s)
            }
        }
        // Two reverse checks on random words of this lesson.
        wordRefs.map { it to lesson.words[it.index] }.shuffled(random).take(2).forEach { (ref, w) ->
            practice += selectTranslation(ref, w, fromTarget = false)
        }
        return intro + practice.shuffled(random)
    }

    /**
     * Speaking lessons: say each sentence (when speech recognition is available), each followed by a
     * written check of the same sentence so the lesson still teaches if speaking is skipped.
     */
    private fun forSpeaking(lesson: Lesson, options: GeneratorOptions, part: LessonPart): List<Exercise> {
        val out = ArrayList<Exercise>()
        part.sentences.forEach { i ->
            val s = lesson.sentences[i]
            val ref = ItemRef(lesson.id, ItemKind.SENTENCE, i)
            if (options.speaking) out += Exercise.Speak(ref, s.target, s.native, s.acceptedTarget)
            out += if (options.listening && i % 2 == 0) listenTap(ref, s) else wordBank(ref, s, buildTarget = true)
        }
        part.words.forEach { i ->
            val w = lesson.words[i]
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
        if (words.size >= 4) ((if (options.crosswords && random.nextBoolean()) crossword(words, options.level) else null) ?: matchPairs(words.take(5)))?.let { out += it }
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
        val same = mistakes.map { it.exercise }.filter { !it.perItem }
        val asked = same.flatMap { it.items }.toSet()
        val pairs = mistakes.flatMap { (it.answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty() }.distinct().filter { it !in asked }
        return same + pairs.mapNotNull { ref -> (course.resolve(ref) as? Word)?.let { selectTranslation(ref, it, fromTarget = true) } }
    }

    // --- Builders -------------------------------------------------------------------------------

    private fun pictureSelect(ref: ItemRef, w: Word): Exercise? {
        val distractors = texts.words
            .filter { it.emoji != null && it.emoji != w.emoji && !same(it.target, w.target) }
            .distinctBy { it.emoji }
            .shuffled(random).filterNot { texts.rivals(it, w) }.take(3)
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
            .filterNot { texts.rivals(it, w) }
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

    /** Words of the lessons before [lesson]: met already, so fair for a crossword. */
    private fun earlier(lesson: Lesson): List<Pair<ItemRef, Word>> {
        val before = course.lessons.takeWhile { it.id != lesson.id }.map { it.id }.toSet()
        return texts.allWords.filter { it.first.lessonId in before }.shuffled(random)
    }

    /**
     * A crossword of [Crosswords.size] words for [level], the first of [words] preferred. Only single words (an article is
     * allowed) whose meanings differ, so every clue has one answer. Null when they do not fit together.
     */
    private fun crossword(words: List<Pair<ItemRef, Word>>, level: Int): Exercise? {
        val n = Crosswords.size(level)
        val pool = words.distinctBy { it.first.key }.mapNotNull { (ref, w) -> Crosswords.term(w.target)?.let { Triple(ref, w, it) } }
            .distinctBy { Crosswords.letters(it.third.first) }
            .fold(emptyList<Triple<ItemRef, Word, Pair<String, String?>>>()) { kept, t -> if (kept.any { texts.rivals(it.second, t.second) || same(it.second.native, t.second.native) }) kept else kept + t }
            .take(12)
        val spots = Crosswords.layout(pool.map { Crosswords.letters(it.third.first)!! }, n, random) ?: return null
        val entries = pool.zip(spots).mapNotNull { (t, s) ->
            val letters = Crosswords.letters(t.third.first)!!
            s?.let { CrossEntry(t.first, t.third.first, letters, t.second.native, t.third.second, s.row, s.col, s.across,
                Crosswords.telling(letters, texts.meaning(t.second.native).mapNotNull { o -> Crosswords.term(o.target)?.let { Crosswords.letters(it.first) } })) }
        }
        // Numbered as in a printed crossword: top to bottom, then left to right.
        return Exercise.Crossword(entries.sortedWith(compareBy({ it.row }, { it.col }, { !it.across })))
    }

    /** Null when fewer than two pairs are left once words with the same meaning are dropped (hello, hi, good morning). */
    private fun matchPairs(words: List<Pair<ItemRef, Word>>): Exercise? {
        val pairs = words.distinctBy { it.second.native.lowercase() }.distinctBy { it.second.target.lowercase() }
            .fold(emptyList<Pair<ItemRef, Word>>()) { kept, p -> if (kept.any { texts.rivals(it.second, p.second) }) kept else kept + p }
        val n = pairs.size
        if (n < 2) return null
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
            .shuffled(random).filterNot { d -> tokens.any { texts.rivalTiles(it, d, native = !buildTarget) } }.take(if (tokens.size <= 3) 3 else 4)
        return Exercise.WordBank(
            item = ref,
            prompt = if (buildTarget) s.native else s.target,
            buildTarget = buildTarget,
            bank = (tokens + distractors).shuffled(random),
            accepted = if (buildTarget) s.acceptedTarget else s.acceptedNative,
        )
    }

    /** "Say it another way": the sentence's other form is shown, and the learner builds the sentence itself from tiles. */
    private fun rewrite(ref: ItemRef, s: Sentence): Exercise =
        (wordBank(ref, s, buildTarget = true) as Exercise.WordBank).copy(prompt = s.rewrite!!.from, rewrite = s.rewrite.how)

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
            .shuffled(random).filterNot { texts.rivalTiles(it, answerToken, native = false) }.take(2)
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

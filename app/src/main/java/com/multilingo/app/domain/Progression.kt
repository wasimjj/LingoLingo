package com.multilingo.app.domain

import com.multilingo.app.data.Course
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LevelPack
import kotlin.random.Random

/** What the learner has done in one course. Storage-agnostic: built from database rows. */
data class CourseState(
    val completedLessons: Set<String> = emptySet(),
    val passedLevelTests: Set<Int> = emptySet(),
    /** Placement: levels below this are open (not completed). 1 = start from the beginning. */
    val startLevel: Int = 1,
    /** Lessons opened by passing a [LessonTests] test: the ones before them in their level are open too. */
    val openedLessons: Set<String> = emptySet(),
)

enum class NodeState { LOCKED, AVAILABLE, COMPLETED }

sealed interface NextStep {
    data class Lesson(val levelOrdinal: Int, val lessonId: String) : NextStep
    data class LevelTest(val levelOrdinal: Int) : NextStep
    data object CourseComplete : NextStep
}

/**
 * Unlock rules for level → unit → lesson courses:
 * - Lessons unlock one after another inside a level.
 * - The first lesson of a level needs the previous level's test passed (or placement past it).
 * - A short test on what comes before a lesson opens it, and the learner goes on from there.
 * - A level test can be taken at any time and retried freely. Passing it moves the learner to the next level, whatever they skipped.
 * - Levels before the learner's level (placement, or a passed test) are fully open, so skipped lessons can still be done.
 */
class Progression(private val levels: List<LevelPack>) {
    private val ordered = levels.sortedBy { it.ordinal }
    /** Lesson id → its level and the lessons of that level, built once: Home asks for every lesson of a 40-level course. */
    private val place: Map<String, Pair<LevelPack, List<String>>> = buildMap {
        for (lv in ordered) { val ids = lv.units.flatMap { u -> u.lessons.map { it.id } }; ids.forEach { putIfAbsent(it, lv to ids) } }
    }

    /** Where the course goes on: the placement level, or the level after the highest passed test. */
    private fun start(s: CourseState) = maxOf(s.startLevel, (s.passedLevelTests.maxOrNull() ?: 0) + 1)

    fun levelUnlocked(level: Int, s: CourseState): Boolean =
        level <= start(s) || ordered.none { it.ordinal == level - 1 }

    /** A conversation opens with its level; one the learner has already played stays open if its level moves later. */
    fun scenarioOpen(unlockLevel: Int, played: Boolean, s: CourseState): Boolean = played || levelUnlocked(unlockLevel, s)

    fun lessonState(lessonId: String, s: CourseState): NodeState {
        if (lessonId in s.completedLessons) return NodeState.COMPLETED
        val (level, lessons) = place[lessonId] ?: return NodeState.LOCKED
        if (!levelUnlocked(level.ordinal, s)) return NodeState.LOCKED
        if (level.ordinal < start(s)) return NodeState.AVAILABLE
        val i = lessons.indexOf(lessonId)
        return if (i == 0 || lessons[i - 1] in s.completedLessons || lessons.drop(i).any { it in s.openedLessons }) NodeState.AVAILABLE else NodeState.LOCKED
    }

    fun levelTestState(level: Int, s: CourseState): NodeState = if (level in s.passedLevelTests) NodeState.COMPLETED else NodeState.AVAILABLE

    fun levelCompleted(level: Int, s: CourseState) = level in s.passedLevelTests

    fun next(s: CourseState): NextStep {
        for (lv in ordered.filter { it.ordinal >= start(s) }) {
            val lessons = lv.units.flatMap { it.lessons }
            lessons.drop(lessons.indexOfLast { it.id in s.openedLessons }.coerceAtLeast(0)).firstOrNull { it.id !in s.completedLessons }?.let { return NextStep.Lesson(lv.ordinal, it.id) }
            return NextStep.LevelTest(lv.ordinal) // not passed: a passed level is before the start
        }
        return NextStep.CourseComplete
    }

    /** Fraction of the whole course done, counted like a level: every lesson and every level test is one step. */
    fun courseProgress(s: CourseState): Float {
        val lessons = ordered.flatMap { l -> l.units.flatMap { it.lessons } }
        val steps = lessons.size + ordered.size
        val done = lessons.count { it.id in s.completedLessons } + ordered.count { it.ordinal in s.passedLevelTests }
        return if (steps == 0) 0f else done.toFloat() / steps
    }

    /** Fraction of a level done: lessons plus the level test counted as one step. */
    fun levelProgress(level: Int, s: CourseState): Float {
        val lv = ordered.firstOrNull { it.ordinal == level } ?: return 0f
        val lessons = lv.units.flatMap { it.lessons }
        val done = lessons.count { it.id in s.completedLessons } + if (level in s.passedLevelTests) 1 else 0
        return done.toFloat() / (lessons.size + 1)
    }
}

/**
 * Maps content ids (fr.v.bonjour, fr.s.salut-ca-va) to [ItemRef]s of the adapted [Course], so
 * level tests, spaced repetition and mistakes can refer to items by stable id.
 */
class ItemIndex(course: Course) {
    private val byId: Map<String, ItemRef>
    private val idByRef: Map<ItemRef, String>

    init {
        val m = LinkedHashMap<String, ItemRef>()
        for (lesson in course.lessons + course.episodes) { // episodes last: a word a lesson teaches keeps that lesson's ref
            lesson.words.forEachIndexed { i, w -> w.id?.let { m.putIfAbsent(it, ItemRef(lesson.id, ItemKind.WORD, i)) } }
            lesson.sentences.forEachIndexed { i, s -> s.id?.let { m.putIfAbsent(it, ItemRef(lesson.id, ItemKind.SENTENCE, i)) } }
        }
        byId = m
        idByRef = HashMap<ItemRef, String>().also { r ->
            for (lesson in course.lessons + course.episodes) { // episodes last: a word a lesson teaches keeps that lesson's ref
                lesson.words.forEachIndexed { i, w -> w.id?.let { r[ItemRef(lesson.id, ItemKind.WORD, i)] = it } }
                lesson.sentences.forEachIndexed { i, s -> s.id?.let { r[ItemRef(lesson.id, ItemKind.SENTENCE, i)] = it } }
            }
        }
    }

    fun ref(id: String): ItemRef? = byId[id]
    fun id(ref: ItemRef): String? = idByRef[ref]
    val ids: Set<String> get() = byId.keys
}

/** Builds a level test: a balanced sample of the level's words and sentences. */
object LevelTests {
    const val MAX_ITEMS = 20

    fun items(level: LevelPack, index: ItemIndex, random: Random, max: Int = MAX_ITEMS): List<ItemRef> =
        sample(level.test.vocab, level.test.sentences, index, random, max)

    internal fun sample(vocab: List<String>, sentenceIds: List<String>, index: ItemIndex, random: Random, max: Int): List<ItemRef> {
        val words = vocab.mapNotNull(index::ref).shuffled(random)
        val sentences = sentenceIds.mapNotNull(index::ref).shuffled(random)
        val half = max / 2
        val s = sentences.take(maxOf(half, max - words.size))
        val w = words.take(max - s.size)
        return (w + s).shuffled(random)
    }

    /** Pass = first-try accuracy at or above the level's pass mark. */
    fun passed(level: LevelPack, accuracyPercent: Int) = accuracyPercent >= level.test.passMark
}

/** The short test that opens a lesson further on in a level: the words and sentences of the lessons before it that aren't done yet. */
object LessonTests {
    const val PASS_MARK = 80

    fun items(level: LevelPack, lessonId: String, s: CourseState, index: ItemIndex, random: Random): List<ItemRef> {
        val before = level.units.flatMap { it.lessons }.takeWhile { it.id != lessonId }.filter { it.id !in s.completedLessons }
        return LevelTests.sample(before.flatMap { it.vocab }.distinct(), before.flatMap { it.sentences }.distinct(), index, random, LevelTests.MAX_ITEMS)
    }
}

/** XP rewards in one place (docs/GAME_DESIGN.md §6). */
object Rewards {
    const val LESSON = 10
    const val CHECKPOINT = 15
    const val PERFECT_BONUS = 5
    const val LEVEL_TEST = 50
    const val REVIEW = 5
    const val SCENARIO_IMPROVED = 10
    const val SCENARIO_REPLAY = 5

    /**
     * Scenario XP: full award (15 + 5 per star) the first time, a bonus for beating your best,
     * a small amount for replays. Prevents farming by repeating an easy conversation.
     */
    fun scenarioXp(previousBest: Int?, percent: Int, stars: Int): Int = when {
        previousBest == null -> 15 + stars * 5
        percent > previousBest -> SCENARIO_IMPROVED
        else -> SCENARIO_REPLAY
    }
}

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
 * - A level test unlocks when every lesson of the level is completed, and can be retried freely.
 * - Levels before the placement level are fully open, so placed learners can still review them.
 */
class Progression(private val levels: List<LevelPack>) {
    private val ordered = levels.sortedBy { it.ordinal }
    /** Lesson id → its level and the lessons of that level, built once: Home asks for every lesson of a 40-level course. */
    private val place: Map<String, Pair<LevelPack, List<String>>> = buildMap {
        for (lv in ordered) { val ids = lv.units.flatMap { u -> u.lessons.map { it.id } }; ids.forEach { putIfAbsent(it, lv to ids) } }
    }

    fun levelUnlocked(level: Int, s: CourseState): Boolean =
        level <= s.startLevel || (level - 1) in s.passedLevelTests || ordered.none { it.ordinal == level - 1 }

    /** A conversation opens with its level; one the learner has already played stays open if its level moves later. */
    fun scenarioOpen(unlockLevel: Int, played: Boolean, s: CourseState): Boolean = played || levelUnlocked(unlockLevel, s)

    fun lessonState(lessonId: String, s: CourseState): NodeState {
        if (lessonId in s.completedLessons) return NodeState.COMPLETED
        val (level, lessons) = place[lessonId] ?: return NodeState.LOCKED
        if (!levelUnlocked(level.ordinal, s)) return NodeState.LOCKED
        if (level.ordinal < s.startLevel) return NodeState.AVAILABLE
        val i = lessons.indexOf(lessonId)
        return if (i == 0 || lessons[i - 1] in s.completedLessons) NodeState.AVAILABLE else NodeState.LOCKED
    }

    fun levelTestState(level: Int, s: CourseState): NodeState {
        if (level in s.passedLevelTests) return NodeState.COMPLETED
        val lv = ordered.firstOrNull { it.ordinal == level } ?: return NodeState.LOCKED
        if (!levelUnlocked(level, s)) return NodeState.LOCKED
        val all = lv.units.flatMap { it.lessons }.all { it.id in s.completedLessons }
        // Placed learners may test out of a level they skipped.
        return if (all || level < s.startLevel) NodeState.AVAILABLE else NodeState.LOCKED
    }

    fun levelCompleted(level: Int, s: CourseState) = level in s.passedLevelTests

    fun next(s: CourseState): NextStep {
        for (lv in ordered.filter { it.ordinal >= s.startLevel }) {
            lv.units.flatMap { it.lessons }.firstOrNull { it.id !in s.completedLessons }?.let { return NextStep.Lesson(lv.ordinal, it.id) }
            if (lv.ordinal !in s.passedLevelTests) return NextStep.LevelTest(lv.ordinal)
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

    fun items(level: LevelPack, index: ItemIndex, random: Random, max: Int = MAX_ITEMS): List<ItemRef> {
        val words = level.test.vocab.mapNotNull(index::ref).shuffled(random)
        val sentences = level.test.sentences.mapNotNull(index::ref).shuffled(random)
        val half = max / 2
        val s = sentences.take(maxOf(half, max - words.size))
        val w = words.take(max - s.size)
        return (w + s).shuffled(random)
    }

    /** Pass = first-try accuracy at or above the level's pass mark. */
    fun passed(level: LevelPack, accuracyPercent: Int) = accuracyPercent >= level.test.passMark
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

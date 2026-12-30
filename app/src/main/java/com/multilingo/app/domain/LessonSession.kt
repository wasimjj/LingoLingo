package com.multilingo.app.domain

import com.multilingo.app.data.ItemRef

enum class SessionKind { LESSON, MISTAKES, PRACTICE }

/** A question answered wrong the first time, with what the learner answered. */
data class FirstMistake(val exercise: Exercise, val answer: UserAnswer)

data class SessionResult(
    val kind: SessionKind,
    val courseId: String,
    val lessonId: String?,
    val xp: Int,
    /** 0..100, share of exercises answered correctly on the first try. */
    val accuracy: Int,
    val durationMillis: Long,
    val bestCombo: Int,
    val missed: Set<ItemRef>,
    val mastered: Set<ItemRef>,
    /** Exactly the questions that cost accuracy. Later tries never add or remove one. */
    val mistakes: List<FirstMistake> = emptyList(),
    val firstTryCorrect: Int = 0,
    val firstTryTotal: Int = 0,
    /** Practice time: each gap between answers counts at most [GoalPlan.MAX_GAP_MS]. */
    val activeMillis: Long = durationMillis,
) {
    /** How many questions mistake practice asks (see ExerciseGenerator.forMistakes). */
    val questionsToPractise: Int get() = mistakes.filter { !it.exercise.perItem }.let { same ->
        val asked = same.flatMap { it.exercise.items }.toSet()
        same.size + mistakes.flatMap { (it.answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty() }.distinct().count { it !in asked }
    }
}

/**
 * The lesson state machine: a queue of exercises. A wrong answer sends the exercise back to the end of
 * the queue, up to [MAX_RETRIES] times. Progress counts only exercises that are finished.
 */
class LessonSession(
    val kind: SessionKind,
    val courseId: String,
    val lessonId: String?,
    exercises: List<Exercise>,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    companion object {
        const val MAX_RETRIES = 2
        const val LESSON_XP = 10
        const val PRACTICE_XP = 5
        const val PERFECT_BONUS = 5
    }

    private data class Entry(val exercise: Exercise, val attempt: Int, val firstSeen: Boolean)

    private val queue = ArrayDeque(exercises.map { Entry(it, 0, true) })
    /** Questions asked, not counting repeats, and the content they cover. */
    val size = exercises.size
    /** The kinds of exercise asked, in order. */
    val kinds: List<Instruction> = exercises.map { it.instruction }.distinct()
    val items: Set<ItemRef> = exercises.flatMap { it.items }.toSet()
    private val startedAt = clock()
    private var lastAt = startedAt
    private var active = 0L
    private fun tick() { val now = clock(); active += minOf(now - lastAt, GoalPlan.MAX_GAP_MS).coerceAtLeast(0); lastAt = now }
    private var finishedCount = 0
    private var firstTryCorrect = 0
    private var firstTryTotal = 0
    private val missed = LinkedHashSet<ItemRef>()
    private val firstMistakes = ArrayList<FirstMistake>()
    private val seenCorrect = LinkedHashSet<ItemRef>()

    /** Increments every time a new exercise is shown; use it as a UI key. */
    var turn: Int = 0
        private set
    var combo: Int = 0
        private set
    var bestCombo: Int = 0
        private set
    var lastGrade: Grade? = null
        private set

    val current: Exercise? get() = queue.firstOrNull()?.exercise
    val isRetry: Boolean get() = queue.firstOrNull()?.firstSeen == false
    val isFinished: Boolean get() = queue.isEmpty()
    val awaitingContinue: Boolean get() = lastGrade != null
    /** Never rises: a wrong answer moves to the end instead of adding a step. */
    val stepsLeft: Int get() = queue.size
    val progress: Float get() {
        val total = finishedCount + queue.size
        return if (total == 0) 1f else finishedCount.toFloat() / total
    }

    fun submit(answer: UserAnswer): Grade {
        check(lastGrade == null) { "Call advance() before submitting again" }
        val entry = queue.first()
        if (answer is UserAnswer.Skip) {
            return Grade(true, "", GradeNote.SKIPPED).also { lastGrade = it }
        }
        val grade = Grader.grade(entry.exercise, answer)
        tick()
        if (entry.firstSeen) {
            firstTryTotal++
            if (grade.correct) firstTryCorrect++ else firstMistakes += FirstMistake(entry.exercise, answer)
        }
        if (entry.exercise.perItem) {
            val bad = (answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty()
            missed += bad
            seenCorrect += entry.exercise.items.filter { it !in bad }
        } else if (grade.correct) {
            seenCorrect += entry.exercise.items
        } else {
            missed += entry.exercise.items
        }
        if (grade.correct) {
            combo++
            bestCombo = maxOf(bestCombo, combo)
        } else {
            combo = 0
        }
        lastGrade = grade
        return grade
    }

    /** Moves past the graded exercise. A wrong answer may put it back at the end of the queue. */
    fun advance() {
        val grade = checkNotNull(lastGrade) { "Nothing to advance from" }
        val entry = queue.removeFirst()
        val retry = !grade.correct && entry.exercise.requeueOnMistake && entry.attempt < MAX_RETRIES
        if (retry) queue.addLast(Entry(entry.exercise, entry.attempt + 1, false)) else finishedCount++
        lastGrade = null
        turn++
    }

    fun result(): SessionResult {
        val accuracy = if (firstTryTotal == 0) 100 else (firstTryCorrect * 100) / firstTryTotal
        val base = if (kind == SessionKind.LESSON) LESSON_XP else PRACTICE_XP
        val bonus = if (accuracy == 100 && firstTryTotal > 0) PERFECT_BONUS else 0
        // Shown as the lesson's time: wall-clock time would count a part left open in the background for hours.
        val activeMillis = active + minOf(clock() - lastAt, GoalPlan.MAX_GAP_MS).coerceAtLeast(0)
        return SessionResult(
            kind = kind,
            courseId = courseId,
            lessonId = lessonId,
            xp = base + bonus,
            accuracy = accuracy,
            durationMillis = activeMillis,
            activeMillis = activeMillis,
            bestCombo = bestCombo,
            missed = missed.toSet(),
            mastered = (seenCorrect - missed).toSet(),
            mistakes = firstMistakes.toList(),
            firstTryCorrect = firstTryCorrect,
            firstTryTotal = firstTryTotal,
        )
    }
}

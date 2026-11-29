package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.CoursePosition
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.InOrder
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LessonSteps
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.UserAnswer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** M4.3 fixes: lesson length, progress that only moves forward, mistake practice that changes nothing. */
class SublevelTest {
    private val packs = listOf("fr", "es", "de").map { PackParser.parse(File("../content-packs/build/$it-en-s01.json").readText()) }
    private val day = LocalDate.of(2026, 11, 29)
    private fun wrong(e: Exercise): UserAnswer = when (e) {
        is Exercise.PictureSelect -> UserAnswer.Choice((e.correctIndex + 1) % e.options.size)
        is Exercise.SelectTranslation -> UserAnswer.Choice((e.correctIndex + 1) % e.options.size)
        is Exercise.FillBlank -> UserAnswer.Choice((e.correctIndex + 1) % e.options.size)
        is Exercise.MatchPairs -> UserAnswer.MatchResult(setOf(e.refs.first()))
        is Exercise.WordBank, is Exercise.ListenTap -> UserAnswer.Tokens(listOf("zzz"))
        else -> UserAnswer.Text("zzz")
    }

    /** Answers wrong the first time where [missIf] says so, right afterwards. */
    private fun play(s: LessonSession, missIf: (Int) -> Boolean) {
        var bar = 0f
        var left = s.stepsLeft
        var n = 0
        while (!s.isFinished) {
            val e = s.current!!
            val miss = !s.isRetry && missIf(n++)
            s.submit(if (miss) wrong(e) else ExerciseChecks.correctAnswer(e)); s.advance()
            assertTrue("bar moved back", s.progress >= bar); bar = s.progress
            assertTrue("steps left grew", s.stepsLeft <= left); left = s.stepsLeft
        }
        assertEquals(1f, bar)
    }

    @Test fun lessonsAreShortAndNothingTaughtIsLost() {
        for (p in packs) {
            val course = PackAdapter.toCourse(listOf(p))
            for (lv in p.levels) for (u in lv.units) {
                val taught = HashSet<String>()
                for (k in u.lessons) {
                    val l = course.lesson(k.id)!!
                    repeat(5) { seed ->
                        val ex = ExerciseGenerator(course, Random(seed)).forLesson(l, GeneratorOptions(maxSteps = LessonSteps.budget(lv.ordinal)))
                        assertEquals(k.id, LessonSteps.count(l, lv.ordinal), ex.size)
                        assertTrue("${k.id}: ${ex.size}", ex.size <= 15)
                        ex.forEach { ExerciseChecks.assertAcceptsOwnAnswer(k.id, it) }
                        val covered = ex.flatMap { it.items }.toSet()
                        if (l.words.size >= 3 && l.kind != LessonKind.SPEAKING && ex.size > l.words.size + l.sentences.size) assertEquals("${k.id}: matching", 1, ex.count { it is Exercise.MatchPairs })
                        if (LessonSteps.teaches(k.kind)) {
                            assertEquals(k.id, l.words.size + l.sentences.size, covered.size)
                            taught += k.vocab + k.sentences
                        } else assertEquals("${k.id}: an item twice before another once", minOf(ex.size, l.words.size + l.sentences.size),
                            ex.filter { it !is Exercise.MatchPairs }.flatMap { it.items }.toSet().size)
                    }
                }
                assertTrue(u.id, taught.containsAll(u.newVocab + u.newSentences))
            }
        }
    }

    @Test fun lengthGrowsWithTheLevel() = assertEquals(listOf(10, 11, 12, 13, 14, 15, 15), (1..7).map(LessonSteps::budget))

    /** Every lesson and test of the course in order, each lesson also repeated badly, with a "restart" and a second device. */
    @Test fun progressNeverMovesBack() {
        val levels = packs[0].levels
        val prog = Progression(levels)
        val store = InMemoryRecordStore()
        val repo = ProgressRepo(store, clock = { 1L }, today = { day })
        var seen = listOf(0f)
        fun look() {
            val s = ProgressRepo(store, today = { day }).courseState("fr") // a new reader of the same storage, as after a restart
            val m = CourseMap.of(levels, prog, s)
            for (l in m.levels) {
                val done = l.units.sumOf { it.done } + if (l.testPassed) 1 else 0
                assertEquals(done.toFloat() / (l.lessons + 1), l.progress)
                for (u in l.units) assertEquals(u.unit.lessons.count { it.id in s.completedLessons }, u.done)
            }
            assertEquals((m.lessonsDone + m.levelsDone).toFloat() / (m.lessons + m.levels.size), CoursePosition.of(levels, prog, s)!!.courseProgress)
            val now = listOf(prog.courseProgress(s)) + m.levels.flatMap { l -> listOf(l.progress) + l.units.map { it.share } }
            if (seen.size == now.size) now.zip(seen).forEach { (a, b) -> assertTrue("moved back", a >= b) }
            seen = now
        }
        var steps = 0
        while (true) {
            look()
            val before = seen.first()
            when (val n = prog.next(repo.courseState("fr"))) {
                is NextStep.Lesson -> {
                    repo.completeLesson("fr", n.lessonId, 90); look()
                    assertTrue(seen.first() > before)
                    val after = seen
                    repo.completeLesson("fr", n.lessonId, 10); look()
                    assertEquals("a repeated lesson changed progress", after, seen)
                    assertEquals(90, repo.lessonBest("fr", n.lessonId))
                }
                is NextStep.LevelTest -> repo.passLevelTest("fr", n.levelOrdinal, 85)
                NextStep.CourseComplete -> break
            }
            steps++
        }
        assertEquals(93, steps)
        assertEquals(1f, seen.first())
    }

    @Test fun anOlderReadingNeverReplacesANewerOne() = runBlocking {
        val order = InOrder()
        var stored = 1
        var shown = 0
        val slow = launch { order.run({ stored.also { delay(80) } }) { shown = it } }
        delay(10)
        stored = 2
        val fast = launch { order.run({ stored }) { assertTrue(it >= shown); shown = it } }
        slow.join(); fast.join()
        assertEquals(2, shown)
    }

    @Test fun eightyPercentStaysEightyAfterMistakePractice() {
        val course = PackAdapter.toCourse(listOf(packs[0]))
        val gen = ExerciseGenerator(course, Random(3))
        val s = LessonSession(SessionKind.LESSON, "fr", "fr.l01.u1.k1", gen.forLesson(course.lesson("fr.l01.u1.k1")!!, GeneratorOptions(maxSteps = 10)))
        assertEquals(10, s.size)
        val asked = ArrayList<Exercise>()
        val plain = { n: Int -> n == 1 || n == 3 }
        play(s) { n -> asked += s.current!!; plain(n) }
        val first = s.result()
        assertEquals(80, first.accuracy)
        assertEquals(listOf(asked[1], asked[3]), first.mistakes.map { it.exercise })

        val store = InMemoryRecordStore()
        val repo = ProgressRepo(store, clock = { 1L }, today = { day })
        repo.enroll("fr", "en", 1); repo.completeLesson("fr", "fr.l01.u1.k1", first.accuracy); repo.addXp("fr", 10, "Lesson")
        repo.recordMistake("fr", "fr.v.bonjour", "vocabulary")
        val records = store.everything()
        val snapshot = ProgressSnapshot.of(repo, "fr", day)

        val practice = LessonSession(SessionKind.MISTAKES, "fr", null, gen.forMistakes(first.mistakes))
        assertEquals(first.mistakes.size, practice.size)
        assertEquals(first.questionsToPractise, practice.size)
        assertEquals(first.mistakes.flatMap { it.exercise.items }.toSet(), practice.items)
        play(practice) { false }
        assertEquals(100, practice.result().accuracy)
        repo.addMistakePractice(practice.size, practice.size)

        assertEquals(80, first.accuracy)
        assertEquals(80, s.result().accuracy)
        assertEquals(first.mistakes, s.result().mistakes)
        assertEquals(records, store.everything().filter { it.key != "mistake_practice" })
        assertEquals(snapshot, ProgressSnapshot.of(repo, "fr", day))
        assertEquals(2, repo.pref("mistake_practice")!!.getInt("questions"))
    }

    @Test fun onlyTheWrongPairsOfAMatchAreAskedAgain() {
        val course = PackAdapter.toCourse(listOf(packs[0]))
        val gen = ExerciseGenerator(course, Random(1))
        val match = gen.forLesson(course.lesson("fr.l01.u1.k1")!!).filterIsInstance<Exercise.MatchPairs>().single()
        val s = LessonSession(SessionKind.LESSON, "fr", "x", listOf(match))
        s.submit(UserAnswer.MatchResult(setOf(match.refs[2]))); s.advance()
        val r = s.result()
        val again = gen.forMistakes(r.mistakes)
        assertEquals(listOf(match.refs[2]), again.flatMap { it.items })
        assertEquals(1, r.questionsToPractise)
        assertTrue(match.refs.all { it.kind == ItemKind.WORD })
    }

    @Test fun noMistakesNoPractice() {
        val course = PackAdapter.toCourse(listOf(packs[0]))
        val s = LessonSession(SessionKind.LESSON, "fr", "x", ExerciseGenerator(course, Random(1)).forLesson(course.lesson("fr.l01.u1.k1")!!))
        play(s) { false }
        assertTrue(s.result().mistakes.isEmpty())
        assertEquals(0, s.result().questionsToPractise)
    }
}

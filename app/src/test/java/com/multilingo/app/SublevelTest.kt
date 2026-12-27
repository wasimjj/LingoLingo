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
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.InOrder
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.perItem
import com.multilingo.app.domain.PartScore
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.UserAnswer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** M4.3 fixes: lesson length, progress that only moves forward, mistake practice that changes nothing. */
class SublevelTest {
    private val packs = listOf("fr-en-s01", "es-en-s01", "de-en-s01", "fr-en-s02").map { PackParser.parse(File("../content-packs/build/$it.json").readText()) }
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

    /** Every lesson of every course: the parts ask exactly what the whole lesson asks, and every kind of exercise is still there. */
    @Test fun partsKeepEveryQuestionAndEveryKindOfExercise() {
        for (p in packs) {
            val course = PackAdapter.toCourse(listOf(p))
            val texts = CourseTexts(course)
            for (lv in p.levels) for (u in lv.units) for (k in u.lessons) {
                val l = course.lesson(k.id)!!
                val parts = LessonParts.of(l, lv.ordinal)
                assertEquals(parts, LessonParts.of(l, lv.ordinal))
                assertEquals(k.id, l.words.indices.toList(), parts.flatMap { it.words }.sorted())
                assertEquals(k.id, l.sentences.indices.toList(), parts.flatMap { it.sentences }.sorted())
                val whole = ExerciseGenerator(course, Random(1), texts).forLesson(l)
                val split = parts.indices.map { ExerciseGenerator(course, Random(1), texts).forLesson(l, GeneratorOptions(), parts, it) }
                split.forEachIndexed { i, ex ->
                    assertEquals("${k.id} part $i", LessonParts.count(l, parts, i), ex.size)
                    assertTrue("${k.id} part $i: ${ex.size}", ex.size in 1..18)
                    if (LessonParts.teaches(k.kind)) assertTrue(k.id, parts[i].items(l.id).size <= LessonParts.items(lv.ordinal))
                    ex.forEach { ExerciseChecks.assertAcceptsOwnAnswer(k.id, it) }
                }
                val all = split.flatten()
                // Only one part may hold the crossword; the others ask their pairs instead.
                assertTrue(k.id, all.map { it::class }.toSet().containsAll(whole.map { it::class }.toSet()))
                assertTrue(k.id, (all.map { it::class }.toSet() - whole.map { it::class }.toSet()).all { it == Exercise.MatchPairs::class })
                assertTrue("${k.id}: matching", l.words.size < 3 || l.kind == LessonKind.SPEAKING || all.any { it.perItem })
                fun perItem(e: List<Exercise>) = e.filter { !it.perItem && !(it is Exercise.SelectTranslation && !it.fromTarget) }
                    .map { it.items.single() to it::class }.groupingBy { it }.eachCount()
                assertEquals("${k.id}: a question was lost", perItem(whole), perItem(all))
                assertTrue(all.size >= whole.size)
            }
        }
    }

    @Test fun partsGrowWithTheLevel() {
        assertEquals(listOf(6, 7, 8, 9, 10, 15, 15), listOf(1, 2, 3, 4, 5, 10, 20).map(LessonParts::items))
        val course = PackAdapter.toCourse(listOf(packs[0]))
        assertEquals(2, LessonParts.of(course.lesson("fr.l01.u1.k1")!!, 1).size)
        assertEquals(3, LessonParts.of(course.lesson("fr.l01.u1.k3")!!, 1).size)
        assertEquals("a short lesson stays whole", 1, LessonParts.of(course.lesson("fr.l01.u2.k4")!!, 1).size)
    }

    private fun repo(store: InMemoryRecordStore = InMemoryRecordStore()) = ProgressRepo(store, clock = { 1L }, today = { day })
    private val id = "fr.l01.u1.k1"
    private fun part(r: ProgressRepo, i: Int, of: Int = 2, right: Int = 5, total: Int = 5) = r.finishLessonPart("fr", id, of, i, PartScore(right, total, 1000), false, "Lesson", xpFor = { 25 + it }, mult = 2)

    @Test fun xpComesOnceWithTheLastPart() {
        val store = InMemoryRecordStore()
        assertNull(part(repo(store), 0))
        assertEquals(0, repo(store).totalXp())
        assertTrue("no activity, no completion yet", repo(store).xpByDay().isEmpty() && repo(store).courseState("fr").completedLessons.isEmpty())
        assertEquals(mapOf((id to 2) to setOf(0)), repo(store).openParts("fr")) // a new reader, as after the app was closed
        assertNull("the same part again", part(repo(store), 0, right = 0))
        val done = part(repo(store), 1)!!
        // 25 + one per exercise (10 answered over both parts), doubled by a running 2× boost; the first completion keeps its accuracy.
        assertEquals(listOf(100, 70, 70, 2000), listOf(done.accuracy, done.xp, repo(store).totalXp(), done.millis.toInt()))
        assertEquals(listOf(100), repo(store).firstCompletions())
        assertEquals(setOf(id), repo(store).courseState("fr").completedLessons)
        assertTrue(repo(store).openParts("fr").isEmpty())
        // The same lesson again: no XP, best accuracy kept, the streak still counts the day.
        part(repo(store), 0, right = 0); assertEquals(0, part(repo(store), 1, right = 0)!!.xp)
        assertEquals(70, repo(store).totalXp())
        assertEquals(100, repo(store).lessonBest("fr", id))
        assertEquals(1, repo(store).stats().lessonsCompleted)
    }

    @Test fun accuracyIsTheFirstAnswersOfAllParts() {
        val r = repo()
        part(r, 0, right = 3); part(r, 0, right = 5)
        val done = part(r, 1, right = 5)!!
        assertEquals(80, done.accuracy); assertEquals(70, done.xp); assertEquals(80, r.lessonBest("fr", id))
    }

    @Test fun aLessonFinishedBeforePartsExistedStaysFinished() {
        val store = InMemoryRecordStore()
        repo(store).completeLesson("fr", id, 90); repo(store).addXp("fr", 10, "Lesson")
        assertTrue(repo(store).openParts("fr").isEmpty())
        part(repo(store), 0)
        assertTrue("begun again, still complete", id in repo(store).courseState("fr").completedLessons)
        assertEquals(0, part(repo(store), 1)!!.xp)
        assertEquals(10, repo(store).totalXp())
    }

    @Test fun partsOfAnOlderCutDoNotCount() {
        val r = repo()
        part(r, 0, of = 3)
        assertTrue(r.parts("fr", id, 2).isEmpty())
    }

    @Test fun aDayWithOnlyARepeatKeepsTheStreak() {
        var d = day
        val r = ProgressRepo(InMemoryRecordStore(), clock = { 1L }, today = { d })
        part(r, 0); part(r, 1)
        d = d.plusDays(1); part(r, 0); part(r, 1)
        assertEquals(2, r.streak().current)
    }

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
        val s = LessonSession(SessionKind.LESSON, "fr", "fr.l01.u1.k1", gen.forLesson(course.lesson("fr.l01.u1.k1")!!).take(10))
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

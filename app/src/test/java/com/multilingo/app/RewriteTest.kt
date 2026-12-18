package com.multilingo.app

import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.Instruction
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** "Say it another way": every sentence with another form is asked that way in its lessons, and its own answer is right. */
class RewriteTest {
    private val course = PackAdapter.toCourse(listOf(PackParser.parse(File("../content-packs/build/fr-en-s04.json").readText())))

    @Test fun everyRewriteSentenceIsAskedAnotherWay() {
        val withRewrite = course.lessons.flatMap { it.sentences }.filter { it.rewrite != null }.map { it.target }.toSet()
        assertEquals(15, withRewrite.size) // 5 each in Levels 34 (reported), 35 (passive) and 39 (formal)
        val asked = HashSet<String>()
        for (lesson in course.lessons) {
            for (ex in ExerciseGenerator(course, Random(7)).forLesson(lesson).filterIsInstance<Exercise.WordBank>().filter { it.rewrite != null }) {
                val s = lesson.sentences[ex.item.index]
                assertEquals(s.rewrite!!.from, ex.prompt)
                assertEquals(s.rewrite.how, ex.rewrite)
                assertEquals(Instruction.REWRITE, ex.instruction)
                assertTrue(ex.targetPrompt && ex.buildTarget)
                assertTrue("tiles for ${s.target}", ex.bank.containsAll(AnswerChecker.tokenize(s.target)))
                assertTrue(Grader.grade(ex, UserAnswer.Tokens(AnswerChecker.tokenize(s.target))).correct)
                assertTrue(!Grader.grade(ex, UserAnswer.Tokens(AnswerChecker.tokenize(s.rewrite.from))).correct) // copying the prompt is wrong
                asked += s.target
            }
        }
        assertEquals(withRewrite, asked)
    }
}

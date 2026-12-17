package com.multilingo.app

import com.multilingo.app.data.OutcomeFilter
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.ReviewState
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.ItemIndex
import com.multilingo.app.domain.Newsroom
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Kami Newsroom: the Level 9 episode reaches the app, and its challenge runs on the lesson engine. */
class NewsroomTest {
    private val packs = File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s[0-9]+[.]json")) }!!.sorted().map { PackParser.parse(it.readText()) }
    private val course = PackAdapter.toCourse(packs)
    private val index = ItemIndex(course)
    private val ep = packs.flatMap { it.episodes.values }.single { it.id == "fr.nw.l09" }

    @Test fun theEpisodeIsParsedWithItsLevel() {
        assertEquals("fr.nw.l09", packs.flatMap { it.levels }.single { it.ordinal == 9 }.episode)
        assertEquals(listOf("anchor", "reporter", "man"), ep.cast) // presenters first, then the guest (the man in the lift)
        assertEquals("The man", ep.roleNames["man"])
        assertEquals(setOf("high", "mid", "low"), ep.outro.keys)
        assertTrue(ep.lines.single { it.gag }.show != null)
        assertEquals(ReviewState.DRAFT_AI, ep.review)
    }

    @Test fun releaseBuildsDropUnreviewedEpisodes() {
        val p = OutcomeFilter.apply(packs.single { "fr.nw.l09" in it.episodes }, allowDrafts = false)
        assertTrue(p.episodes.isEmpty())
        assertEquals(null, p.levels.single { it.ordinal == 9 }.episode)
    }

    /** Taught words keep the item of the lesson that taught them; new words get the episode's, so spaced repetition can schedule them. */
    @Test fun everyStoryWordHasAnItem() {
        assertEquals("fr.nw.l09", index.ref("fr.v.le-bouton")?.lessonId)
        assertTrue(index.ref("fr.v.l-ascenseur")!!.lessonId.startsWith("fr.l09"))
        (ep.vocab + ep.new).forEach { assertNotNull(it, index.ref(it)) }
    }

    @Test fun everyQuestionBecomesAnExerciseThatCanBeAnsweredRight() {
        val ex = Newsroom.challenge(ep, course, index, Random(1))
        assertEquals(ep.challenge.size, ex.size)
        ex.forEach { ExerciseChecks.assertAcceptsOwnAnswer(ep.id, it) }
        val tf = ex.filterIsInstance<Exercise.TrueFalse>()
        assertEquals(listOf(false, true), tf.map { it.truth })
        assertFalse(Grader.grade(tf.first(), UserAnswer.Choice(0)).correct)
        assertTrue(tf.all { it.items.isEmpty() && !it.requeueOnMistake })
    }

    /** Every episode, not only Level 9: no question is lost, and each accepts its own answer from the tiles it offers. */
    @Test fun everyEpisodesChallengeWorks() {
        for (e in packs.flatMap { it.episodes.values }) {
            val ex = Newsroom.challenge(e, course, index, Random(2))
            assertEquals(e.id, e.challenge.size, ex.size)
            ex.forEach { ExerciseChecks.assertAcceptsOwnAnswer(e.id, it) }
        }
    }

    /** Presenters are data in two places (the episode's lines and character-roles.json): a presenter who says a name must be the one cast. */
    @Test fun everyEpisodeHasItsPresentersCast() {
        val roles = com.multilingo.app.domain.CastRoles.parse(File("src/main/assets/character-roles.json").readText())
        for (e in packs.flatMap { it.episodes.values }) {
            e.cast.forEach { assertNotNull("${e.id}/$it", roles.castFor(e.id, it)) }
            // Only presenters: a guest says their own name ("Je m'appelle Sam") and may be played by anyone.
            for (l in e.lines.filter { "«" !in it.say && it.by in e.cast.take(2) }) Regex("Je m'appelle (\\w+)").find(l.say)?.let { assertEquals("${e.id}/${l.id}", it.groupValues[1].lowercase(), roles.castFor(e.id, l.by)) }
        }
    }

    @Test fun theClosingLineFollowsTheScore() {
        assertEquals(listOf("high", "mid", "low"), listOf(100, 60, 20).map(Newsroom::outro))
    }
}

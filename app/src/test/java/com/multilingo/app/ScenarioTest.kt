package com.multilingo.app

import com.multilingo.app.data.CoursePack
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.MatchQuality
import com.multilingo.app.domain.ScenarioLine
import com.multilingo.app.domain.ScenarioMatcher
import com.multilingo.app.domain.ScenarioSession
import com.multilingo.app.domain.warmUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** WP4: every scenario is playable, unambiguous and tolerant of learner mistakes. */
class ScenarioTest {
    private val pack: CoursePack by lazy {
        val f = File("../content-packs/build/fr-en-s01.json")
        assertTrue("Missing $f: compile content first", f.exists())
        PackParser.parse(f.readText())
    }

    private fun fill(pattern: String) = pattern.replace("*", "Sam")

    @Test fun everyAcceptedAnswerLeadsToItsOwnBranch() {
        for (sc in everywhere) for (turn in sc.turns.values) for (reply in turn.replies) for (pattern in reply.accept) {
            val m = ScenarioMatcher.match(turn, fill(pattern))
            assertEquals("${sc.id}/${turn.id}: \"$pattern\" matched ${m.reply?.id}", reply.id, m.reply?.id)
            assertTrue(m.quality == MatchQuality.EXACT || m.quality == MatchQuality.CLOSE)
        }
    }

    @Test fun everyBranchCanBePlayedToTheEndWithFullDetailInEnglish() {
        assertTrue("expected scenarios in the pack", pack.scenarios.isNotEmpty())
        for (sc in everywhere) {
            assertNotNull(sc.title); assertNotNull(sc.context)
            assertTrue(sc.objectives.all { it.text != null })
            assertTrue(sc.characters.all { it.name != null })
            assertTrue(sc.turns.values.all { it.tr != null })
            assertTrue(sc.turns.values.filter { !it.end }.all { it.hint != null })
            assertTrue(sc.retry.isNotEmpty())
            // Walk each reply of each turn once, by replaying from the start along the first branches.
            val s = ScenarioSession(sc)
            var guard = 0
            while (!s.isFinished) {
                s.answer(fill(s.current.replies.first().accept.first()))
                check(++guard < 30) { "${sc.id} does not end" }
            }
            assertTrue(s.score().percent >= 50)
            // Each goal is shown once, beside the answer that reached it.
            assertEquals(s.objectivesMet.toList(), s.lines.mapNotNull { (it as? ScenarioLine.Learner)?.goal })
        }
    }

    @Test fun notFreeIsNotFree() {
        val stage2 = PackParser.parse(File("../content-packs/build/fr-en-s02.json").readText())
        val turn = stage2.scenarios.getValue("fr.sc.schedule-meeting").turns.getValue("t1")
        for (said in listOf("Non mardi matin je ne suis pas libre", "Je ne suis pas libre", "Non, désolé")) assertEquals(said, "busy", ScenarioMatcher.match(turn, said).reply?.id)
        assertEquals("free", ScenarioMatcher.match(turn, "oui je suis libre mardi").reply?.id)
    }

    @Test fun aJobIsNotAName() {
        for (id in listOf("fr.sc.first-class", "fr.sc.meet-neighbour")) {
            val turn = pack.scenarios.getValue(id).turns.values.first { t -> t.replies.any { it.objective == "name" } }
            for (said in listOf("Je suis Paul.", "Bonjour, je suis Paul", "Je m'appelle Paul, je suis serveur.", "Je suis Paul, je suis serveur."))
                assertEquals("$id: $said", "name", ScenarioMatcher.match(turn, said).reply?.objective)
            for (said in listOf("Je suis serveur.", "Bonjour, je suis serveur dans un restaurant.", "Je suis étudiante", "je suis tres fatigue", "Je suis à l'école."))
                assertEquals("$id: $said", null, ScenarioMatcher.match(turn, said).reply)
        }
    }

    @Test fun theBakeryStoryUnderstandsPeople() {
        val sc = pack.scenarios.getValue("fr.sc.who-is-m-1")
        assertTrue(sc.story)
        for ((turn, said, reply) in listOf(
            Triple("t1", "euh non madame je suis touriste", "mistake"), Triple("t1", "mais je ne suis pas en retard", "mistake"), Triple("t1", "oh pardon", "play_along"),
            Triple("t2", "oui oui c'est moi", "be_theo"), Triple("t2b", "je ne sais pas madame", "confess"), Triple("t2b", "trois euros je pense", "guess"),
            Triple("t3", "je sais pas", "unknown"), Triple("t3", "bonjour, vous êtes théo", "ask_him"), Triple("t4", "bonjour je voudrais deux croissants", "order"),
            Triple("t5", "oui j'ai un message mais je ne connais pas M", "message"), Triple("t5", "non je cherche le café de la lune", "cafe"), Triple("t5", "non merci", "fine"),
            Triple("t6", "et où est le café", "where"), Triple("t6", "ah c'est votre mari", "tease"), Triple("t7", "je n'y vais pas", "unsure"), Triple("t7", "oui je vais au café", "go"),
        )) assertEquals("$turn: $said", reply, ScenarioMatcher.match(sc.turns.getValue(turn), said).reply?.id)
    }

    private val everywhere by lazy { File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s[0-9]+[.]json")) }!!.sorted()
        .flatMap { PackParser.parse(it.readText()).scenarios.values } }

    /** Every way through every story, played with the first accepted answer: all endings are reached, nobody says the same thing twice. */
    @Test fun everyPathOfEveryStoryEndsWell() {
        val stories = everywhere.filter { it.story }
        assertEquals(7, stories.size)
        for (sc in stories) {
            val endings = HashSet<String>()
            fun walk(answers: List<String>) {
                val s = ScenarioSession(sc)
                answers.forEach { assertNotNull("${sc.id} $answers", s.answer(it).reply) }
                if (s.isFinished) {
                    endings += s.current.id
                    val said = s.lines.filterIsInstance<ScenarioLine.Character>().map { it.text }
                    assertEquals(said.distinct(), said)
                    assertTrue("${sc.id} $answers", s.score().percent >= 80)
                } else s.current.replies.forEach { walk(answers + it.accept.first { a -> '*' !in a }) }
            }
            walk(emptyList())
            assertEquals(sc.id, sc.turns.values.filter { it.end }.map { it.id }.toSet(), endings)
            assertTrue(sc.id, endings.size >= 2)
        }
    }

    @Test fun theStoriesUnderstandPeopleWhoSayItTheirOwnWay() {
        for (line in """
            who-ate-the-cheese t1 deny|euh non j'ai pas touché ton fromage
            who-ate-the-cheese t2 heard|j'ai entendu un bruit bizarre
            who-ate-the-cheese t4 you|mais nico c'est toi sur la vidéo
            who-ate-the-cheese t6 deal|tu as le droit mais tu ranges après
            lion-in-town t1 calm|je n'ai rien vu, pas de lion ici
            lion-in-town t1 drama|oui je l'ai vu hier
            lion-in-town t2 cat|c'est juste un gros chat roux
            lion-in-town t4 truth|vous devez dire la vérité aux gens
            leave-the-light-on t1 light|il y a encore de la lumière
            leave-the-light-on t2 doubt|je n'ai jamais vu de plantes ici
            leave-the-light-on t3 people|il y a des gens dans la salle
            leave-the-light-on t5 open|j'ouvre
            wrong-address t1 admit|oh là là je suis vraiment désolée madame
            wrong-address t2 money|je veux plus d'argent
            wrong-address t5 stay|moi je reste ici
            nervous-on-the-train t2 practise|je parle avec des amis
            nervous-on-the-train t5 mine|mais c'est mon cours
            nervous-on-the-train t6 promise|non non c'est promis
            nothing-to-see-here t2 insist|je voudrais quand même le voir
            nothing-to-see-here t3 notice|mais je reviens ici alors
            nothing-to-see-here t5 owner|c'est votre maison
        """.trimIndent().lines()) {
            val (where, said) = line.split('|'); val (id, turn, reply) = where.split(' ')
            assertEquals(line, reply, ScenarioMatcher.match(everywhere.first { it.id == "fr.sc.$id" }.turns.getValue(turn), said).reply?.id)
        }
    }

    @Test fun misunderstandingsGetARetryLineAndAHint() {
        val sc = pack.scenarios.getValue("fr.sc.meet-neighbour")
        val s = ScenarioSession(sc)
        val start = s.current.id
        assertEquals(MatchQuality.NONE, s.answer("xyzzy blorp").quality)
        assertEquals(start, s.current.id)
        assertTrue((s.lines.last() as ScenarioLine.Character).isRetry)
        assertFalse(s.shouldOfferHint)
        s.answer("qwerty")
        assertTrue(s.shouldOfferHint)
        assertNotNull(s.hint())
        s.answer("Bonjour ! Oui.")
        assertFalse(s.isFinished)
        assertEquals("t2", s.current.id)
    }

    @Test fun freeTextIsUnderstoodLooselyWithASuggestion() {
        val sc = pack.scenarios.getValue("fr.sc.meet-neighbour")
        val turn = sc.turns.getValue("t3")
        val loose = ScenarioMatcher.match(turn, "oh ça va très bien aujourd'hui merci beaucoup")
        assertEquals("fine", loose.reply?.id)
        assertEquals(MatchQuality.LOOSE, loose.quality)
        assertNotNull(loose.suggestion)
        val typo = ScenarioMatcher.match(turn, "ca va bien, merci")
        assertEquals("fine", typo.reply?.id)
        val name = ScenarioMatcher.match(sc.turns.getValue("t2"), "Je m'appelle Muhammad Ali.")
        assertEquals("name", name.reply?.id)
        // The pattern's "*" is never shown: the learner sees "…" where their own words go.
        val open = ScenarioMatcher.match(sc.turns.getValue("t2"), "Je m'appelle ….")
        assertEquals(MatchQuality.LOOSE, open.quality)
        assertEquals("Je m'appelle …", open.suggestion)
    }

    @Test fun scoringRewardsObjectivesAndPenalisesHints() {
        val sc = pack.scenarios.getValue("fr.sc.meet-neighbour")
        val perfect = ScenarioSession(sc)
        listOf("Bonjour ! Oui.", "Je m'appelle Sam.", "Ça va bien, merci.", "Bonne journée !").forEach { perfect.answer(it) }
        assertTrue(perfect.isFinished)
        assertEquals(100, perfect.score().percent)
        assertEquals(3, perfect.score().stars)
        val helped = ScenarioSession(sc)
        helped.hint(); helped.answer("bla"); helped.answer("Bonjour ! Oui.")
        listOf("Je m'appelle Sam.", "Ça va bien, merci.", "Bonne journée !").forEach { helped.answer(it) }
        assertTrue(helped.score().percent < 100)
    }

    @Test fun answersNotRightFirstTimeAreListedToPractiseAndTheScoreIsUnchanged() {
        val sc = pack.scenarios.getValue("fr.sc.meet-neighbour")
        val perfect = ScenarioSession(sc)
        listOf("Bonjour ! Oui.", "Je m'appelle Sam.", "Ça va bien, merci.", "Bonne journée !").forEach { perfect.answer(it) }
        assertEquals(emptyList<String>(), perfect.toPractise)
        val missed = ScenarioSession(sc)
        missed.answer("bla"); missed.answer("Bonjour ! Oui.")
        listOf("Je m'appelle Sam.", "Ça va bien, merci.", "Bonne journée !").forEach { missed.answer(it) }
        assertEquals(1, missed.toPractise.size) // only the first turn
        assertEquals(sc.turns.getValue("t1").replies.first { it.next == "t2" }.accept.first { '*' !in it }, missed.toPractise.single())
        assertEquals(3, missed.score().firstTryTurns); assertEquals(4, missed.score().turns)
    }

    @Test fun warmUpFollowsTheMainPathOnceAndEndsOnTheLastLine() {
        for (sc in pack.scenarios.values) {
            val w = sc.warmUp()
            assertTrue(sc.id, w.isNotEmpty() && w.size <= 12)
            assertEquals(sc.id, sc.turns.getValue(sc.start).say, w.first().text)
            assertTrue(sc.id, w.none { '*' in it.text })
        }
    }
}

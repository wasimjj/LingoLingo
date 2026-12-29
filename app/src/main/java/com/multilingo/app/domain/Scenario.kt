package com.multilingo.app.domain

import com.multilingo.app.data.ScenarioPack
import com.multilingo.app.data.ScenarioReply
import com.multilingo.app.data.ScenarioTurn

/** How well a free-text answer matched an expected reply. */
enum class MatchQuality { EXACT, CLOSE, LOOSE, NONE }

data class ReplyMatch(val reply: ScenarioReply?, val quality: MatchQuality, val suggestion: String?, val note: GradeNote?)

/**
 * Matches what the learner typed or said against a turn's expected replies. Language-neutral:
 * uses [AnswerChecker] normalization (case, punctuation, accents, small typos), `*` wildcards for
 * names, and keyword groups as a last resort for answers phrased differently.
 */
object ScenarioMatcher {
    fun match(turn: ScenarioTurn, input: String): ReplyMatch {
        val said = AnswerChecker.normalize(input)
        if (said.isBlank()) return ReplyMatch(null, MatchQuality.NONE, null, null)
        var best: ReplyMatch? = null
        for (reply in turn.replies) {
            for (pattern in reply.accept) {
                if ('*' in pattern) {
                    if (free(pattern, reply.unless, said)) return ReplyMatch(reply, MatchQuality.EXACT, null, null)
                    continue
                }
                val g = AnswerChecker.check(input, listOf(pattern))
                if (g.correct) {
                    val q = if (g.note == null) MatchQuality.EXACT else MatchQuality.CLOSE
                    val m = ReplyMatch(reply, q, if (q == MatchQuality.CLOSE) pattern else null, g.note)
                    if (q == MatchQuality.EXACT) return m
                    if (best == null) best = m
                }
            }
        }
        best?.let { return it }
        // "d'argent" is also "argent".
        val tokens = AnswerChecker.tokenize(said).map { AnswerChecker.stripDiacritics(it) }.flatMap { listOf(it, it.substringAfter('\'')) }.toSet()
        for (reply in turn.replies) {
            if (reply.keywords.isNotEmpty() && reply.keywords.all { group -> group.any { kw -> keywordIn(kw, tokens, said) } }) {
                return ReplyMatch(reply, MatchQuality.LOOSE, reply.accept.firstOrNull { '*' !in it } ?: reply.accept.first(), null)
            }
        }
        return ReplyMatch(null, MatchQuality.NONE, null, null)
    }

    private fun keywordIn(keyword: String, tokens: Set<String>, said: String): Boolean {
        val k = AnswerChecker.stripDiacritics(AnswerChecker.normalize(keyword))
        return if (' ' in k) AnswerChecker.stripDiacritics(said).contains(k) else k in tokens
    }

    /** [said] fits [pattern], and no free part starts with one of the [unless] words. */
    private fun free(pattern: String, unless: List<String>, said: String): Boolean {
        val m = wildcard(pattern).matchEntire(said) ?: return false
        val not = unless.map(AnswerChecker::stripDiacritics)
        return m.groupValues.drop(1).none { AnswerChecker.stripDiacritics(it).split(' ', '\'', ',').first() in not }
    }

    private fun wildcard(pattern: String): Regex {
        val parts = AnswerChecker.normalize(pattern.replace("*", " WILDCARDX ")).split("wildcardx")
        val body = parts.joinToString("\\s*(.+?)\\s*") { Regex.escape(it.trim()) }
        return Regex("^\\s*$body\\s*$")
    }
}

/** One line in the conversation log. */
sealed interface ScenarioLine {
    data class Character(val characterId: String, val text: String, val translation: String?, val isRetry: Boolean = false) : ScenarioLine
    data class Learner(val text: String, val quality: MatchQuality, val suggestion: String?, val note: GradeNote?,
                       /** The goal this answer reached, if it was open until now. For display. */
                       val goal: String? = null) : ScenarioLine
}

data class ScenarioScore(val percent: Int, val stars: Int, val objectivesMet: Int, val objectivesTotal: Int, val hintsUsed: Int, val firstTryTurns: Int, val turns: Int)

/**
 * Deterministic, offline conversation engine. Character lines are scripted content: never presented
 * as AI-generated. (The AI-voiced mode in the tutor feature is a separate, labelled path.)
 */
/** One line of the optional warm-up: who says it (null: the learner) and the words. */
data class WarmLine(val by: String?, val text: String, val translation: String?)

/**
 * The conversation's main path, to hear before playing it: each character line and the first answer that moves it on.
 * Display only; at most [max] lines, and a dialogue that loops is followed once.
 */
fun ScenarioPack.warmUp(max: Int = 12): List<WarmLine> {
    val out = ArrayList<WarmLine>()
    val seen = HashSet<String>()
    var turn = turns[start]
    while (turn != null && seen.add(turn.id) && out.size < max) {
        out += WarmLine(turn.by, turn.say, turn.tr)
        val reply = turn.replies.firstOrNull() ?: break
        // An answer with a free part ("Je m'appelle *.") is shown with "…" for the learner's own words.
        (reply.accept.firstOrNull { '*' !in it } ?: reply.accept.firstOrNull()?.replace("*", "…")?.replace("….", "…"))?.let { out += WarmLine(null, it, null) }
        turn = turns[reply.next]
    }
    return out.take(max)
}

/** A scenario's goals in the order its dialogue reaches them (packs list them alphabetically). Display only. */
fun ScenarioPack.goalsInOrder(): List<com.multilingo.app.data.ScenarioObjective> {
    val order = LinkedHashSet<String>()
    val seen = HashSet<String>()
    val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty()) {
        val turn = queue.removeFirst().takeIf(seen::add)?.let(turns::get) ?: continue
        turn.replies.forEach { r -> r.objective?.let(order::add); queue.addLast(r.next) }
    }
    return objectives.sortedBy { o -> order.indexOf(o.id).takeIf { it >= 0 } ?: Int.MAX_VALUE }
}

class ScenarioSession(val scenario: ScenarioPack) {
    private val log = ArrayList<ScenarioLine>()
    private val met = LinkedHashSet<String>()
    private var failuresHere = 0
    private var hints = 0
    private var firstTry = 0
    private var answeredTurns = 0
    private var retryIndex = 0
    private val practise = LinkedHashSet<String>()
    var current: ScenarioTurn = scenario.turns.getValue(scenario.start)
        private set

    val lines: List<ScenarioLine> get() = log
    /** Answers that needed another try or were only loosely understood, as the course writes them: to practise. Not part of the score. */
    val toPractise: List<String> get() = practise.toList()
    val isFinished: Boolean get() = current.end
    val objectivesMet: Set<String> get() = met
    /** After two misunderstandings in a row, the UI should offer the hint. */
    val shouldOfferHint: Boolean get() = failuresHere >= 2

    init { say(current) }

    /** Suggested replies in the learning language (one per branch), for tap-to-answer at lower levels. */
    fun suggestions(): List<String> = current.replies.map { r -> r.accept.firstOrNull { '*' !in it } ?: r.accept.first().replace("*", "…") }

    fun hint(): String? {
        if (isFinished) return null
        hints++
        return current.hint
    }

    fun answer(text: String): ReplyMatch {
        check(!isFinished) { "Scenario finished" }
        val m = ScenarioMatcher.match(current, text)
        log += ScenarioLine.Learner(text, m.quality, m.suggestion, m.note, m.reply?.objective?.takeIf { it !in met })
        val reply = m.reply
        if (reply == null) {
            failuresHere++
            val retryLine = scenario.retry.getOrNull(retryIndex++ % maxOf(1, scenario.retry.size))
            if (retryLine != null) log += ScenarioLine.Character(current.by, retryLine, null, isRetry = true)
            return m
        }
        if (failuresHere > 0 || m.quality == MatchQuality.LOOSE) practise += reply.accept.firstOrNull { '*' !in it } ?: m.suggestion ?: text
        if (failuresHere == 0) firstTry++
        answeredTurns++
        failuresHere = 0
        reply.objective?.let { met += it }
        current = scenario.turns.getValue(reply.next)
        say(current)
        return m
    }

    private fun say(turn: ScenarioTurn) {
        log += ScenarioLine.Character(turn.by, turn.say, turn.tr)
    }

    /** 70% objectives, 30% first-try understanding, minus 5 points per hint. */
    fun score(): ScenarioScore {
        val total = scenario.objectives.size
        val obj = if (total == 0) 1.0 else met.size.toDouble() / total
        val ft = if (answeredTurns == 0) 0.0 else firstTry.toDouble() / answeredTurns
        val percent = (obj * 70 + ft * 30 - hints * 5).toInt().coerceIn(0, 100)
        val stars = when { percent >= 90 -> 3; percent >= 70 -> 2; percent >= 50 -> 1; else -> 0 }
        return ScenarioScore(percent, stars, met.size, total, hints, firstTry, answeredTurns)
    }
}

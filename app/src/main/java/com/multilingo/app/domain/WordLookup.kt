package com.multilingo.app.domain

import com.multilingo.app.data.VocabEntry
import com.multilingo.app.data.WordEntry
import java.util.Locale

/** What a tapped learning-language word means; display only. [of]: the dictionary form, for a glossary word that is a form of another (être for "est"). */
data class WordInfo(val text: String, val ipa: String?, val gloss: List<String>, val note: String?, val draft: Boolean, val of: String? = null)

/** A tappable stretch of a sentence: [start] until [end] (exclusive), as the learner sees it. */
data class WordSpan(val start: Int, val end: Int, val info: WordInfo)

/**
 * Finds the course's words in a learning-language text: taught vocabulary first (longest phrase wins, so
 * "s'il vous plaît" is one tap), then the small-words glossary. A word found in neither stays plain text.
 */
class WordLookup(vocab: Collection<VocabEntry>, words: Collection<WordEntry>) {
    private val forms = HashMap<String, WordInfo>()
    private val longest: Int

    init {
        for (v in vocab) {
            val info = WordInfo(v.text, v.ipa, v.gloss, v.note, v.review.startsWith("draft"))
            add(v.text, info, v.pos)
            // A plural is shown as itself, "a form of" the taught word: no singular IPA or note (œil → yeux).
            v.plural?.let { add(it, WordInfo(it, null, v.gloss, null, info.draft, v.text), v.pos) }
            v.feminine?.let { add(it, WordInfo(it, v.feminineIpa, v.gloss, v.note, info.draft), v.pos) }
        }
        for (w in words) forms.putIfAbsent(key(w.text), WordInfo(w.text, w.ipa, w.gloss, w.note, w.review.startsWith("draft"), w.of))
        longest = forms.keys.maxOfOrNull { it.count { c -> c == ' ' } + 1 } ?: 1
    }

    private fun add(form: String, info: WordInfo, pos: String) {
        forms.putIfAbsent(key(form), info)
        // "le prénom" / "a friend" is taught with its article; sentences also say "mon prénom" / "my friend".
        if (pos == "noun") articles.find(key(form))?.let { forms.putIfAbsent(key(form).substring(it.range.last + 1), info) }
    }

    fun spans(text: String): List<WordSpan> {
        val tokens = token.findAll(text).toList()
        val out = ArrayList<WordSpan>()
        var i = 0
        while (i < tokens.size) {
            val n = (minOf(longest, tokens.size - i) downTo 1).firstOrNull { n ->
                forms.containsKey(tokens.subList(i, i + n).joinToString(" ") { key(it.value) })
            }
            if (n != null) {
                val info = forms.getValue(tokens.subList(i, i + n).joinToString(" ") { key(it.value) })
                out += WordSpan(tokens[i].range.first, tokens[i + n - 1].range.last + 1, info)
                i += n
            } else {
                out += parts(tokens[i])
                i++
            }
        }
        return out
    }

    /** "l'école", "allez-vous": the pieces on either side of an apostrophe or hyphen. */
    private fun parts(t: MatchResult): List<WordSpan> = piece.findAll(t.value).mapNotNull { p ->
        forms[key(p.value)]?.let { WordSpan(t.range.first + p.range.first, t.range.first + p.range.last + 1, it) }
    }.toList()

    private companion object {
        val token = Regex("[\\p{L}\\p{M}\\d]+(?:['’\\-][\\p{L}\\p{M}\\d]+)*['’]?")
        val piece = Regex("[\\p{L}\\p{M}\\d]+['’]?")
        val articles = Regex("^(?:le |la |les |un |une |des |l'|a |an |the )")
        fun key(s: String) = s.lowercase(Locale.ROOT).replace('’', '\'').trimEnd('.') // "Mr." is taught with its dot; sentence tokens have none
    }
}

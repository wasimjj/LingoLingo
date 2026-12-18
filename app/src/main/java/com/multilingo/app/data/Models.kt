package com.multilingo.app.data

/**
 * A vocabulary item. [target] is in the language being learned; [native] is its translation in the
 * learner's explanation language [nativeLang] (any language, not only English).
 * [id] is the stable content id (e.g. "fr.v.bonjour") when the item comes from a content pack.
 */
data class Word(
    val target: String,
    val native: String,
    val emoji: String? = null,
    val nativeAlternatives: List<String> = emptyList(),
    val nativeLang: String = "en",
    val id: String? = null,
) {
    val acceptedNative: List<String> get() = withArticleVariants(listOf(native) + nativeAlternatives, LanguageRules.articles(nativeLang))
}

/** A full sentence, used for word-bank, typing, listening and fill-in-the-blank exercises. */
data class Sentence(
    val target: String,
    val native: String,
    val nativeAlternatives: List<String> = emptyList(),
    val targetAlternatives: List<String> = emptyList(),
    val id: String? = null,
    /** "Say it another way": the same idea in another form, which the learner turns into this sentence. */
    val rewrite: Rewrite? = null,
) {
    val acceptedNative: List<String> get() = listOf(native) + nativeAlternatives
    val acceptedTarget: List<String> get() = listOf(target) + targetAlternatives
}

/** [from] in the learned language; [how] is a code: passive, reported or formal. */
data class Rewrite(val from: String, val how: String)

data class Lesson(
    val id: String,
    val title: String,
    val words: List<Word>,
    val sentences: List<Sentence>,
    val kind: LessonKind = LessonKind.LEARN,
)

data class CourseUnit(
    val id: String,
    val title: String,
    val description: String,
    val tip: String,
    val lessons: List<Lesson>,
)

data class Course(
    val id: String,
    val title: String,
    val nativeTitle: String,
    /** BCP-47 tag used for text-to-speech, e.g. "es-ES". */
    val locale: String,
    val flag: String,
    val units: List<CourseUnit>,
    /** Newsroom episodes as lessons that are not on the path (see PackAdapter). */
    val episodes: List<Lesson> = emptyList(),
) {
    val lessons: List<Lesson> by lazy { units.flatMap { it.lessons } }

    fun lesson(id: String): Lesson? = lessons.firstOrNull { it.id == id } ?: episodes.firstOrNull { it.id == id }
    fun lessonIndex(id: String): Int = lessons.indexOfFirst { it.id == id }
    fun unitIndexOf(lessonId: String): Int = units.indexOfFirst { u -> u.lessons.any { it.id == lessonId } }

    fun resolve(ref: ItemRef): Any? {
        val lesson = lesson(ref.lessonId) ?: return null
        return when (ref.kind) {
            ItemKind.WORD -> lesson.words.getOrNull(ref.index)
            ItemKind.SENTENCE -> lesson.sentences.getOrNull(ref.index)
        }
    }
}

enum class ItemKind(val code: String) { WORD("w"), SENTENCE("s") }

/** Stable reference to one learnable item. Used to track mistakes independently of generated exercises. */
data class ItemRef(val lessonId: String, val kind: ItemKind, val index: Int) {
    val key: String get() = "$lessonId|${kind.code}|$index"

    companion object {
        fun parse(key: String): ItemRef? {
            val parts = key.split("|")
            if (parts.size != 3) return null
            val kind = ItemKind.entries.firstOrNull { it.code == parts[1] } ?: return null
            val index = parts[2].toIntOrNull() ?: return null
            return ItemRef(parts[0], kind, index)
        }
    }
}

/** "the apple" also accepts "apple" when the answer language has optional leading articles. */
private fun withArticleVariants(answers: List<String>, articles: List<String>): List<String> {
    val out = LinkedHashSet<String>()
    for (a in answers) {
        out += a
        val lower = a.lowercase()
        articles.firstOrNull { lower.startsWith(it) }?.let { out += a.substring(it.length) }
    }
    return out.toList()
}

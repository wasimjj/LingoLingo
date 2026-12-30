package com.multilingo.app.ui
import com.multilingo.app.i18n.UiText
import com.multilingo.app.R

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multilingo.app.MultiLingoApp
import com.multilingo.app.audio.CharacterVoices
import com.multilingo.app.audio.ClipPlayer
import com.multilingo.app.audio.Cue
import com.multilingo.app.audio.SoundEffects
import com.multilingo.app.audio.Speaker
import com.multilingo.app.audio.SpeechStatus
import com.multilingo.app.audio.VoiceSource
import com.multilingo.app.data.CourseInfo
import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.data.LanguageRegistry
import com.multilingo.app.data.Lesson
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.LoadedCourse
import com.multilingo.app.data.ScenarioPack
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.data.UserProfile
import com.multilingo.app.data.records.LegacyMigration
import com.multilingo.app.data.records.LessonDone
import com.multilingo.app.data.records.RecordSyncResult
import com.multilingo.app.domain.WordInfo
import com.multilingo.app.domain.Offers
import com.multilingo.app.domain.Offer
import com.multilingo.app.domain.Achievement
import com.multilingo.app.domain.PerfectRun
import com.multilingo.app.domain.Xp
import com.multilingo.app.domain.Sparks
import com.multilingo.app.domain.TimeGoal
import com.multilingo.app.domain.GoalPlan
import com.multilingo.app.domain.Board
import com.multilingo.app.domain.BoardRow
import com.multilingo.app.domain.BoardSeen
import com.multilingo.app.domain.Boosts
import com.multilingo.app.domain.BoostState
import com.multilingo.app.domain.Boost
import com.multilingo.app.domain.WordLookup
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.CastRoles
import com.multilingo.app.domain.CoursePosition
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.DailyGoal
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.InOrder
import com.multilingo.app.domain.ItemIndex
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LessonPart
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.PartScore
import com.multilingo.app.domain.JumpAdvice
import com.multilingo.app.domain.LessonTests
import com.multilingo.app.domain.LevelTests
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.Rewards
import com.multilingo.app.domain.Newsroom
import com.multilingo.app.domain.ScenarioSession
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.StreakState
import com.multilingo.app.domain.Survey
import com.multilingo.app.domain.Placement
import com.multilingo.app.domain.Instruction
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.net.ApiResult
import com.multilingo.app.net.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import kotlin.random.Random

sealed interface LoadState {
    data object Loading : LoadState
    data class Error(val message: UiText) : LoadState
    data object Ready : LoadState
}

/** Account and sync state shown in Profile → Account & sync. */
data class AccountUi(
    val configured: Boolean,
    /** False when accounts are on Firebase: then there is no tutor and no leaderboard. */
    val ownServer: Boolean,
    val email: String? = null,
    val busy: Boolean = false,
    val message: UiText? = null,
    val lastSyncedAt: Long = 0L,
    val server: ServerStatus? = null,
    /** Set when a background sync fails, so problems are visible instead of silent. */
    val syncError: UiText? = null,
)

/** What the current lesson session is for, so finishing it writes the right records. */
sealed interface Activity {
    /** Stored with the XP event. Written out, because a release build renames classes. Never change a value: records keep it. */
    val source: String

    data class Lesson(val level: Int, val lessonId: String, val kind: LessonKind, val part: LessonPart, val parts: Int) : Activity { override val source get() = "Lesson" }
    data class LevelTest(val level: Int) : Activity { override val source get() = "LevelTest" }
    /** A short test on the lessons before [lessonId]; passing it opens that lesson. */
    data class LessonTest(val level: Int, val lessonId: String) : Activity { override val source get() = "LessonTest" }
    data object DailyReview : Activity { override val source get() = "DailyReview" }
    data object Mistakes : Activity { override val source get() = "Mistakes" }

    /** The wrong questions of the session just finished, once more. Earns and changes nothing (see ProgressRepo.addMistakePractice). */
    data object MistakePractice : Activity { override val source get() = "MistakePractice" }

    /** A timed bonus run over finished units ([level] = a bonus theme bought with Sparks; null = everything finished). */
    data class Bonus(val level: Int?) : Activity { override val source get() = "Bonus" }

    /** A Kami Newsroom challenge. Earns like a conversation (Rewards.scenarioXp): full once, then only for a better score or a small replay amount. */
    data class Episode(val episodeId: String, val level: Int) : Activity { override val source get() = "Episode" }

    companion object { const val SCENARIO = "scenario" }
}

data class ResultSummary(
    val result: SessionResult,
    val streak: Int,
    val streakExtended: Boolean,
    val freezeEarned: Boolean,
    val freezesUsed: Int,
    val goalJustReached: Boolean,
    val courseCompleted: Boolean,
    val xp: Int = result.xp,
    /** Lesson title from the course content; null for tests and reviews. */
    val title: String? = null,
    /** Set for level tests: the level number (the UI writes "Level n test"). A test that opens a lesson has only [levelTestPassed]. */
    val testLevel: Int? = null,
    val levelTestPassed: Boolean? = null,
    val passMark: Int? = null,
    val achievements: List<String> = emptyList(),
    /** The level this session belongs to, and progress before and after it. Null for reviews. */
    val level: Int? = null,
    val before: CourseState = CourseState(),
    val after: CourseState = CourseState(),
    val todayXp: Int = 0,
    val goalXp: Int = 0,
    /** Set after optional mistake practice: right first time, of how many. [result] stays what it was. */
    val practised: Pair<Int, Int>? = null,
    /** Lesson parts: the one just finished (from 1) and how many there are. */
    val lessonId: String? = null,
    val part: Int = 1,
    val parts: Int = 1,
    // Track C. All derived from what was saved; nothing here can be bought.
    val sparks: Int = 0,
    /** The boost XP was multiplied by (1 = none). */
    val mult: Int = 1,
    /** Perfect first completions in a row after this lesson (null: not a first completion). */
    val perfect: Int? = null,
    val perfectDone: Boolean = false,
    /** Boosts earned by this session ("goal", "perfect"), and whether the newest one waits behind a running one. */
    val boostsEarned: List<String> = emptyList(),
    val boostWaits: Boolean = false,
    val goalMinutes: Int = 0,
    val minutesToday: Int = 0,
    val goalSparks: Int = 0,
    /** Bonus runs: answers right; null for other sessions. */
    val bonusCorrect: Int? = null,
    val bonusRewarded: Boolean = true,
    /** Set after a newsroom challenge, so its screen can say the closing line that fits the score. */
    val episodeId: String? = null,
) {
    /** More parts to come: the lesson is not complete and nothing is earned yet. */
    val partial: Boolean get() = part < parts
}

/** Slow playback: about two thirds of normal speed, at the same pitch. */
internal const val SLOW = 0.65f

/** Fastest default for lessons and Kami News, at Level 20: still a little slower than normal (the owner found 1.0 too fast). */
internal const val TOP_SPEED = 0.85f

/** Lesson audio speeds up with the course: [SLOW] at Level 1, [TOP_SPEED] at Level 20. The speaker plays this; "Slower" plays [slower] of it. */
internal fun narrationSpeed(level: Int) = SLOW + (TOP_SPEED - SLOW) * (level - 1).coerceIn(0, 19) / 19f

/** "Slower": always clearly slower than the speaker at this level, never below half speed. */
internal fun slower(speed: Float) = (speed * 0.75f).coerceAtLeast(0.5f)

/** One message in the tutor chat. */
data class ChatLine(
    val fromLearner: Boolean,
    val text: String,
    val corrections: List<Correction> = emptyList(),
    val newWords: List<Pair<String, String>> = emptyList(),
    val model: String? = null,
    val error: Boolean = false,
    /** App-generated message (errors); shown instead of [text] and never sent to the AI. */
    val notice: UiText? = null,
)

data class Correction(val said: String, val better: String, val why: String?, val verified: Boolean)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c = (app as MultiLingoApp).container
    val speaker = Speaker(app)
    private val clips = ClipPlayer(app)
    var voices by mutableStateOf(CharacterVoices())
        private set
    private val sfx = SoundEffects(app)
    private val today: LocalDate get() = LocalDate.now()

    var loadState by mutableStateOf<LoadState>(LoadState.Loading)
        private set
    var registry by mutableStateOf(LanguageRegistry(emptyList()))
        private set
    var courses by mutableStateOf<List<CourseInfo>>(emptyList())
        private set
    var active by mutableStateOf<LoadedCourse?>(null)
        private set
    /** Settings, language roles and name. Persisted as "pref" records so they sync. */
    var profile by mutableStateOf(UserProfile())
        private set
    /** What the screens show about progress. Recomputed off the main thread after every change (see [refresh]). */
    var progress by mutableStateOf(ProgressSnapshot())
        private set
    /** True while a lesson, test or review is being prepared; further taps are ignored. */
    var starting by mutableStateOf(false)
        private set
    var account by mutableStateOf(AccountUi(c.api.isConfigured, c.api.ownServer, c.api.session?.email, lastSyncedAt = c.tokens.lastSyncedAt))
        private set

    val activeLocale: String get() = active?.packs?.first()?.ttsLocale ?: "en-US"
    val onboarded: Boolean get() = profile.onboarded && active != null

    // --- loading ------------------------------------------------------------------------------------

    init { load() }

    private val changes = Channel<Unit>(Channel.CONFLATED)

    init {
        viewModelScope.launch { for (c in changes) reload() }
    }

    /** Asks for a new [progress]. Many requests in a row cost one recomputation. */
    fun refresh() { changes.trySend(Unit) }

    private val inOrder = InOrder()

    /** The only way progress reaches the screens, apart from opening a course: always what is stored, never an older reading. */
    private suspend fun reload() = inOrder.run({
        val course = active?.course?.id
        withContext(Dispatchers.Default) { ProgressSnapshot.of(c.repo, course, today) }
    }) { progress = it }

    fun load() {
        loadState = LoadState.Loading
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    c.records.load()
                    val cast = runCatching { getApplication<Application>().assets.open("character-roles.json").bufferedReader().use { it.readText() } }.getOrDefault("")
                    val parsed = CastRoles.parse(cast)
                    withContext(Dispatchers.Main) { roles = parsed }
                    val reg = c.packs.registry()
                    val list = c.packs.courses()
                    // One-time move of M1 progress (SharedPreferences document) into records.
                    LegacyMigration.migrate(c.profiles.load(), c.packs.v1Maps(), c.repo, c.records, System.currentTimeMillis())
                    Triple(reg, list, readProfile())
                }
            }
            outcome.fold(
                onSuccess = { (reg, list, p) ->
                    registry = reg
                    courses = list
                    profile = p
                    val courseId = c.repo.pref("profile")?.optString("active_course").orEmpty()
                    if (p.onboarded && courseId.isNotBlank()) openCourse(courseId) else loadState = LoadState.Ready
                    if (c.api.session != null) syncNow(quiet = true)
                },
                onFailure = { loadState = LoadState.Error(it.message?.let(UiText::Raw) ?: UiText.res(R.string.error_bundled_lessons)) },
            )
        }
    }

    private fun readProfile(): UserProfile {
        val legacy = c.profiles.load()
        val p = c.repo.pref("profile")
        val s = c.repo.pref("settings")
        val l = c.repo.pref("langs")
        val d = legacy.settings
        val settings = if (s == null) d else Settings(
            dailyGoalXp = s.optInt("goal", d.dailyGoalXp), sound = s.optBoolean("sound", d.sound), haptics = s.optBoolean("haptics", d.haptics),
            listeningExercises = s.optBoolean("listening", d.listeningExercises), autoPlayAudio = s.optBoolean("autoplay", d.autoPlayAudio),
            speechRate = s.optDouble("rate", d.speechRate.toDouble()).toFloat(),
            theme = runCatching { ThemeMode.valueOf(s.optString("theme")) }.getOrDefault(d.theme),
            textScale = s.optDouble("textScale", d.textScale.toDouble()).toFloat(), highContrast = s.optBoolean("contrast", d.highContrast),
            reduceMotion = s.optBoolean("reduceMotion", d.reduceMotion),
        )
        val langs = if (l == null) legacy.languages else LanguagePrefs(
            l.optString("native", "en"), l.optString("ui", "en"),
            l.optString("translation", "").ifBlank { null }, l.optString("pronunciation", "").ifBlank { null },
        )
        return UserProfile(onboarded = p?.optBoolean("onboarded") ?: legacy.onboarded, name = p?.optString("name") ?: legacy.name,
            settings = settings, languages = langs, why = c.repo.pref("why")?.optString("id").orEmpty(),
            shareUsage = c.repo.pref("share_usage")?.optBoolean("on")).also { c.analytics.allow(it.shareUsage == true, c.repo.pref("share_usage")?.optBoolean("crash") == true) }
    }

    private fun writeProfile() {
        val p = profile
        val s = p.settings
        c.repo.setPref("settings", JSONObject().put("goal", s.dailyGoalXp).put("sound", s.sound).put("haptics", s.haptics)
            .put("listening", s.listeningExercises).put("autoplay", s.autoPlayAudio).put("rate", s.speechRate.toDouble())
            .put("theme", s.theme.name).put("textScale", s.textScale.toDouble()).put("contrast", s.highContrast).put("reduceMotion", s.reduceMotion))
        c.repo.setPref("langs", JSONObject().put("native", p.languages.native).put("ui", p.languages.ui)
            .put("translation", p.languages.translation ?: "").put("pronunciation", p.languages.pronunciation ?: ""))
        c.repo.setPref("profile", JSONObject().put("name", p.name).put("onboarded", p.onboarded).put("active_course", active?.course?.id ?: ""))
    }

    /** Opens a course in the best available explanation language for this learner. */
    fun openCourse(courseId: String) {
        val info = courses.firstOrNull { it.id == courseId } ?: run { loadState = LoadState.Error(UiText.res(R.string.error_course_missing, courseId)); return }
        val explain = profile.languages.explainLangFor(info.explainLangs, info.target)
            ?: run { loadState = LoadState.Error(UiText.res(R.string.error_course_languages)); return }
        viewModelScope.launch {
            inOrder.run({
                withContext(Dispatchers.IO) {
                    runCatching {
                        val pack = c.packs.load(courseId, explain)
                        val v = CharacterVoices.load(getApplication(), info.target)
                        withContext(Dispatchers.Main) { voices = v }
                        Triple(pack, Prepared(pack), ProgressSnapshot.of(c.repo, courseId, today))
                    }
                }
            }) { loaded -> loaded.fold(
                onSuccess = { (pack, ready, snap) ->
                    prepared = ready
                    partsCache.clear()
                    progress = snap
                    active = pack
                    speaker.setLanguage(pack.packs.first().ttsLocale)
                    loadState = LoadState.Ready
                },
                onFailure = { loadState = LoadState.Error(it.message?.let(UiText::Raw) ?: UiText.res(R.string.error_open_course)) },
            ) }
        }
    }

    // --- onboarding and settings --------------------------------------------------------------------

    /** The questions that find the starting level; null while they are being prepared. */
    var placement by mutableStateOf<Placement?>(null)
        private set
    private var placementJob: Job? = null
    fun preparePlacement(courseId: String, nativeLang: String) {
        placement = null
        placementJob?.cancel()
        placementJob = viewModelScope.launch {
            val info = courses.first { it.id == courseId }
            val explain = profile.languages.copy(native = nativeLang).explainLangFor(info.explainLangs, info.target) ?: "en"
            placement = withContext(Dispatchers.IO) {
                // Without questions the learner simply chooses a level from the list.
                runCatching { c.packs.load(courseId, explain).let { Placement.of(it.levels, it.course, Random(System.nanoTime())) } }.getOrElse { Placement(info.levels, emptyMap()) }
            }
        }
    }
    /** Returns the suggested level once it is found. */
    fun answerPlacement(right: Boolean): Int? = placement?.answer(right)?.let { placement = it; if (it.question == null) it.start else null }

    fun completeOnboarding(courseId: String, nativeLang: String, startLevel: Int, goalMinutes: Int, name: String, why: String = "") {
        val info = courses.first { it.id == courseId }
        val langs = profile.languages.copy(native = nativeLang)
        val explain = langs.explainLangFor(info.explainLangs, info.target) ?: "en"
        profile = profile.copy(onboarded = true, name = name.trim().take(40), languages = langs)
        c.repo.saveGoalPlan(GoalPlan().choose(goalMinutes.coerceIn(GoalPlan.CUSTOM_MIN, GoalPlan.CUSTOM_MAX), today))
        c.repo.enroll(courseId, explain, startLevel)
        if (why.isNotBlank()) setWhy(why)
        c.repo.setPref("profile", JSONObject().put("name", profile.name).put("onboarded", true).put("active_course", courseId))
        writeProfileLater(courseId)
        openCourse(courseId)
    }

    private fun writeProfileLater(courseId: String) {
        viewModelScope.launch {
            writeProfile()
            c.repo.setPref("profile", JSONObject().put("name", profile.name).put("onboarded", true).put("active_course", courseId))
        }
    }

    fun switchCourse(courseId: String) {
        if (c.repo.enrollments().none { it.courseId == courseId }) {
            val info = courses.first { it.id == courseId }
            c.repo.enroll(courseId, profile.languages.explainLangFor(info.explainLangs, info.target) ?: "en", 1)
        }
        c.repo.setPref("profile", JSONObject().put("name", profile.name).put("onboarded", true).put("active_course", courseId))
        openCourse(courseId)
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        profile = profile.copy(settings = transform(profile.settings))
        writeProfile()
    }

    fun updateLanguages(transform: (LanguagePrefs) -> LanguagePrefs) {
        val before = profile.languages
        val after = transform(before)
        profile = profile.copy(languages = after)
        writeProfile()
        // The interface language only changes the app's own text (MainActivity applies it). Course data,
        // progress and the learning language stay as they are; reopen the course only when a role that
        // can change the explanation language changed.
        val explainBefore = active?.let { before.explainLangFor(courses.firstOrNull { c -> c.id == it.course.id }?.explainLangs.orEmpty(), it.target) }
        val explainAfter = active?.let { after.explainLangFor(courses.firstOrNull { c -> c.id == it.course.id }?.explainLangs.orEmpty(), it.target) }
        if (before.copy(ui = after.ui) != after || explainBefore != explainAfter) active?.course?.id?.let { openCourse(it) }
    }

    fun setName(name: String) {
        profile = profile.copy(name = name.take(40))
        writeProfile()
    }

    /** A record of its own, so it syncs without touching the rest of the profile. */
    fun setWhy(id: String) {
        profile = profile.copy(why = id)
        c.repo.setPref("why", JSONObject().put("id", id))
    }

    /** Whether to show the question about usage statistics, and its switch in Settings. */
    val usageAvailable get() = c.analytics.available

    fun setShareUsage(on: Boolean) {
        profile = profile.copy(shareUsage = on)
        c.repo.setPref("share_usage", JSONObject().put("on", on).put("crash", on))
        c.analytics.allow(on)
    }

    private fun usage(event: Pair<String, Map<String, Any>>) = c.analytics.send(event.first, event.second)

    fun resetProgress() {
        if (c.api.session != null) signOut()
        c.repo.clearAll()
        c.profiles.clear()
        profile = UserProfile()
        c.analytics.allow(false)
        active = null
        session = null
        refresh()
    }

    // --- derived progress ---------------------------------------------------------------------------

    /** Derived from the course once, when it is opened, on a background thread. */
    private class Prepared(course: LoadedCourse) {
        val progression = Progression(course.levels)
        val index = ItemIndex(course.course)
        val words = WordLookup(course.vocab.values, course.packs.flatMap { it.words.values })
        /** Words each lesson teaches for the first time in the course, for its XP. */
        val newWords: Map<String, Int> = HashMap<String, Int>().also { m ->
            val seen = HashSet<String>()
            course.levels.forEach { l -> l.units.forEach { u -> u.lessons.forEach { k -> m[k.id] = k.vocab.count(seen::add) } } }
        }
        val texts = CourseTexts(course.course).also { t -> t.words.forEach { t.norm(it.target); t.norm(it.native) }; t.blankPool }
        init { course.vocab; course.sentences; course.grammar; course.scenarios } // lazy maps
    }
    private var prepared: Prepared? = null

    val progression: Progression? get() = active?.let { prepared?.progression }
    /** Finds the course's words in a learning-language text, for tap-to-see-meaning. */
    val words: WordLookup? get() = active?.let { prepared?.words }
    /** The word whose meaning sheet is open. */
    var word by mutableStateOf<WordInfo?>(null)

    /** Opens the meaning of one answer tile; a tile with no known meaning still shows its sound. */
    fun showWord(text: String) {
        word = words?.spans(text)?.singleOrNull()?.takeIf { it.start == 0 && it.end == text.length }?.info
            ?: WordInfo(text, null, emptyList(), null, draft = false)
        if (!holdTipSeen) dismissHoldTip()
    }

    /** "Press and hold a tile" has been shown and understood. */
    var holdTipSeen by mutableStateOf(c.profiles.tipSeen("hold"))
        private set
    fun dismissHoldTip() { holdTipSeen = true; c.profiles.markTip("hold") }
    fun courseState(): CourseState = progress.courseState
    /** Who plays whom in the conversations (assets/character-roles.json). */
    var roles by mutableStateOf(CastRoles())
        private set
    val goal: DailyGoal get() = progress.let { DailyGoal(profile.settings.dailyGoalXp, it.todayXp, it.todayActivities, it.todayLessons, it.todayItems) }
    val position: CoursePosition? get() = active?.let { a -> progression?.let { CoursePosition.of(a.levels, it, progress.courseState) } }
    private var jumpTick by mutableIntStateOf(0)
    private fun jumpTip(at: Int) = "jump|${active?.course?.id}|$at"

    /** The level this learner seems to be at, when that is further on. Offered once at each level, never forced. */
    fun jumpSuggestion(): Int? = jumpTick.let {
        val a = active ?: return null
        val at = position?.takeIf { it.lesson != null }?.levelNumber ?: return null
        if (c.profiles.tipSeen(jumpTip(at))) return null
        val s = progress.courseState
        val strong = a.levels.count { l -> (progress.testBests[l.ordinal] ?: 0) >= JumpAdvice.GREAT && l.units.any { u -> u.lessons.any { it.id !in s.completedLessons } } }
        JumpAdvice.level(at, a.levels.maxOf { it.ordinal }, progress.firsts, strong)
    }
    fun jumpAnswered() { position?.let { c.profiles.markTip(jumpTip(it.levelNumber)) }; jumpTick++ }

    private var surveyTick by mutableIntStateOf(0)
    private fun surveyTip(level: Int) = "survey|${active?.course?.id}|$level"
    /** The level to ask about now ([Survey]). Only with statistics on: without them the answers would go nowhere. */
    fun surveyLevel(): Int? = surveyTick.let {
        val a = active ?: return null
        val level = a.levels.firstOrNull { it.ordinal == position?.levelNumber } ?: return null
        if (!usageAvailable || profile.shareUsage != true) return null
        level.ordinal.takeIf { Survey.due(level.units.first().lessons.map { l -> l.id }, progress.courseState.completedLessons,
            c.profiles.tipSeen(surveyTip(it)), a.levels.count { l -> c.profiles.tipSeen(surveyTip(l.ordinal)) }) }
    }
    fun surveyAnswer(level: Int, question: String, answer: Int) = usage("survey_answer" to mapOf("level" to level, "question" to question, "answer" to answer))
    /** The kind of exercise to rate on the result screen. One at a time, and each kind only once, whether it is answered or not. */
    var rating by mutableStateOf<Instruction?>(null)
        private set
    private fun nextRating(s: LessonSession): Instruction? {
        if (!usageAvailable || profile.shareUsage != true) return null
        return s.kinds.firstOrNull { !c.profiles.tipSeen("rate|${it.name}") }?.also { c.profiles.markTip("rate|${it.name}") }
    }
    /** [answer]: 1 (very bad) to 5 (very good). */
    fun rate(answer: Int) {
        rating?.let { k -> usage("survey_answer" to buildMap { put("question", "kind_" + k.name.lowercase()); put("answer", answer); lastResult?.level?.let { put("level", it) } }) }
        rating = null
    }
    fun surveyDone(level: Int) { c.profiles.markTip(surveyTip(level)); surveyTick++ }

    /** What the path screens last showed, to mention a unit or level finished since. Memory only. */
    val seen = HashMap<String, CourseState>()
    fun nextStep(): NextStep? = progression?.next(courseState())

    /** The next lesson to do, when it is in the same unit as [lessonId]: lessons flow on until the unit ends. */
    fun nextInUnit(lessonId: String): Lesson? {
        val next = nextStep() as? NextStep.Lesson ?: return null
        val a = active ?: return null
        val unit = a.levels.flatMap { it.units }.firstOrNull { u -> u.lessons.any { it.id == lessonId } } ?: return null
        if (next.lessonId == lessonId || unit.lessons.none { it.id == next.lessonId }) return null
        return a.course.lessons.firstOrNull { it.id == next.lessonId }
    }
    // --- Track C: daily goal in minutes, boosts, Sparks, bonus runs -----------------------------------------

    /** Now, never earlier than any time this device or the server has shown: a clock turned back cannot stretch a boost. */
    fun steadyNow(save: Boolean = false): Long =
        Boosts.steadyNow(System.currentTimeMillis(), c.profiles.highestClock(), c.recordSync.serverTime).also { if (save) c.profiles.seeClock(it) }
    val goalPlan: GoalPlan get() = progress.goalPlan
    val timeGoal: TimeGoal get() = TimeGoal(progress.goalPlan.on(today), progress.timeToday)
    fun chooseGoal(minutes: Int) { c.repo.saveGoalPlan(progress.goalPlan.choose(minutes.coerceIn(GoalPlan.CUSTOM_MIN, GoalPlan.CUSTOM_MAX), today)); refresh() }
    val sparks: Int get() = progress.sparks
    val perfectRun: Int get() = progress.perfect
    fun boostState(now: Long = steadyNow()): BoostState = Boosts.at(progress.boosts, now)

    fun canBuyFreeze() = streakState.freezes < StreakCalculator.MAX_FREEZES && sparks >= Sparks.FREEZE
    fun buyFreeze(): Boolean = (canBuyFreeze() && c.repo.spendSparks(Sparks.FREEZE, "freeze")).also { if (it) { refresh(); unlocks += Unlock.Freeze(c.repo.streak().freezes) } }
    fun ownsTheme(level: Int) = level in progress.themes
    fun buyTheme(level: Int): Boolean = active?.let { a -> !ownsTheme(level) && c.repo.spendSparks(Sparks.THEME, "theme|${a.course.id}|$level") }.also { if (it == true) {
        refresh()
        unlocks += Unlock.Theme(level, active?.levels?.firstOrNull { l -> l.ordinal == level }?.title.orEmpty())
    } } == true

    /** Shown one at a time over the current screen (see UnlockDialog). Everything in it is already saved: showing it, or not, changes nothing. */
    val unlocks = mutableStateListOf<Unlock>()
    fun unlockSeen() { unlocks.removeFirstOrNull() }
    /** The boosts with these [keys] as stored; the newest one [waits] if another is running. */
    private fun boosters(keys: List<String>, waits: Boolean): List<Unlock.Booster> = c.repo.boosts().filter { it.id in keys }
        .map { Unlock.Booster(it.mult, it.minutes, it.source, waits && it.id == keys.last()) }
    fun boostersOf(s: ResultSummary): List<Unlock.Booster> = if (s.boostsEarned.isEmpty()) emptyList() else boosters(s.boostsEarned, s.boostWaits)

    /** Unlocked since the list of achievements was last opened on this phone. */
    fun newAchievements(): ArrayList<String> = unlockedAchievements().filterTo(ArrayList()) { c.profiles.tipSeen("new|$it") && !c.profiles.tipSeen("viewed|$it") }
    fun achievementsViewed(ids: List<String>) = ids.forEach { c.profiles.markTip("viewed|$it") }

    /** What a lesson's first completion pays at least: the exercise bonus is only known at the end. */
    fun lessonXpAtLeast(l: com.multilingo.app.data.LessonPack, level: Int): Int =
        Xp.lesson(prepared?.newWords?.get(l.id) ?: 0, 0, level, l.kind == LessonKind.SPEAKING, l.kind == LessonKind.CHECKPOINT)

    // Boost offers by notification (this phone only).
    var offersOn by mutableStateOf(c.profiles.offersOn)
        private set
    /** Asked once, at a helpful moment (after reaching the goal); also a switch in Settings. */
    val offersAsked: Boolean get() = c.profiles.tipSeen("offers")
    fun setOffers(on: Boolean) {
        c.profiles.offersOn = on; offersOn = on; c.profiles.markTip("offers")
        com.multilingo.app.notify.OfferWorker.schedule(getApplication(), on || remindersOn)
        offersTick++
    }
    /** Streak reminders by notification (this phone only). Asked once, when today's lesson is done; also a switch in Settings. */
    var remindersOn by mutableStateOf(c.profiles.remindersOn)
        private set
    var remindersAsked by mutableStateOf(c.profiles.tipSeen("reminders"))
        private set
    fun setReminders(on: Boolean) {
        c.profiles.remindersOn = on; remindersOn = on; c.profiles.markTip("reminders"); remindersAsked = true
        com.multilingo.app.notify.OfferWorker.schedule(getApplication(), on || offersOn)
    }
    private var offersTick by mutableIntStateOf(0)
    fun pendingOffer(now: Long = System.currentTimeMillis()): Offer? = offersTick.let { Offers.pending(c.profiles.offers(), now) }
    /** QA menu only: a real boost that starts now, to watch it arrive, run and end. */
    fun qaBoost(mult: Int, minutes: Int) {
        val now = steadyNow(save = true)
        val key = "qa|$now"
        if (c.repo.addBoost(key, mult, minutes, "offer", now)) { refresh(); unlocks += boosters(listOf(key), Boosts.at(c.repo.boosts(), now).waiting.any { it.boost.id == key }) }
    }
    /** The boost starts now, the moment it is claimed. */
    fun claimOffer() {
        val o = pendingOffer() ?: return
        val now = steadyNow(save = true)
        val key = "offer|${o.at}"
        if (c.repo.addBoost(key, o.mult, o.minutes, "offer", now)) unlocks += boosters(listOf(key), Boosts.at(c.repo.boosts(), now).waiting.any { it.boost.id == key })
        c.profiles.saveOffers(c.profiles.offers().map { if (it.at == o.at) it.copy(claimed = true) else it })
        offersTick++
        refresh()
    }

    val bonusRunsToday: Int get() = progress.bonusRunsToday
    /** Runs are free to start; rewards stop after [Sparks.BONUS_RUNS_PER_DAY] runs a day, so free runs cannot be farmed. */
    val bonusSeconds: Int get() = if ((position?.levelNumber ?: 1) <= 2) 90 else 120
    /** Levels with at least one finished unit: what a bonus run can ask about. */
    fun bonusLevels(): List<Int> = active?.levels.orEmpty().filter { l -> l.units.any { u -> u.lessons.isNotEmpty() && u.lessons.all { it.id in courseState().completedLessons } } }.map { it.ordinal }

    /** Starts a bonus run. */
    fun startBonus(level: Int?, onReady: (Boolean) -> Unit) {
        if (level != null && !ownsTheme(level)) return onReady(false)
        start(onReady) { a, index, gen, o ->
            val st = c.repo.courseState(a.course.id)
            val units = a.levels.filter { level == null || it.ordinal == level }.flatMap { it.units }
                .filter { u -> u.lessons.isNotEmpty() && u.lessons.all { it.id in st.completedLessons } }
            val ids = units.flatMap { u -> u.lessons.flatMap { it.vocab + it.sentences } }.distinct()
            val due = Srs.dueQueue(c.repo.srsCards(a.course.id).filter { it.itemId in ids }, today).map { it.itemId }
            val refs = (due + ids.shuffled().filter { it !in due }).take(30).mapNotNull { index.ref(it) }
            if (refs.isEmpty()) null else Plan(Activity.Bonus(level), SessionKind.PRACTICE, null, gen.forItems(refs, o.copy(maxReviewItems = refs.size)))
        }
    }
    /** [seconds] more in a bonus run that already has [added] extra seconds; false if over the limit or not affordable. */
    fun buyBonusTime(seconds: Int, added: Int): Boolean {
        val price = Sparks.extraTime(added).firstOrNull { it.first == seconds }?.second ?: return false
        return c.repo.spendSparks(price, "bonus_time").also { if (it) refresh() }
    }
    /** [minutes] more for the running boost, paid with Sparks. */
    fun extendBoost(minutes: Int): Boolean {
        val running = boostState().takeIf { Boosts.canExtend(it, steadyNow(), minutes) }?.active ?: return false
        val price = Sparks.EXTEND.first { it.first == minutes }.second
        if (!c.repo.spendSparks(price, "boost_ext")) return false
        c.repo.extendBoost(running.boost.id, minutes)
        refresh()
        return true
    }
    /** Time is up: the run ends with the answers given so far. */
    fun endBonus() { val s = session ?: return; if (activity is Activity.Bonus) finish(s) }

    val todayXp: Int get() = progress.todayXp
    val totalXp: Int get() = progress.totalXp
    val streakState: StreakState get() = progress.streak
    val displayedStreak: Int get() = StreakCalculator.displayed(streakState, today)
    val practicedToday: Boolean get() = StreakCalculator.practicedToday(streakState, today)
    fun xpByDay(): Map<LocalDate, Int> = progress.xpByDay
    fun mistakes() = progress.mistakes
    fun dueCount(): Int = progress.dueCount
    fun stats() = progress.stats
    fun unlockedAchievements(): Set<String> = progress.achievements
    fun scenarioRecords() = progress.scenarios
    fun srsCard(itemId: String) = progress.cards[itemId]
    fun lessonBest(lessonId: String) = progress.lessonBest[lessonId]

    // --- lesson sessions ----------------------------------------------------------------------------

    var session by mutableStateOf<LessonSession?>(null)
        private set
    var sessionTick by mutableIntStateOf(0)
        private set
    var activity by mutableStateOf<Activity?>(null)
        private set
    /** The try on which every word of the speaking exercise on screen was heard, when that was after the graded first try; else 0. Display only. */
    var speakSaidOnTry by mutableStateOf(0)
    var lastResult by mutableStateOf<ResultSummary?>(null)
        private set


    private fun options() = GeneratorOptions(
        listening = profile.settings.listeningExercises && (voices.narrates || (speaker.status != SpeechStatus.UNAVAILABLE && speaker.status != SpeechStatus.LANGUAGE_MISSING)),
        level = position?.levelNumber ?: 1,
    )

    private class Plan(val act: Activity, val kind: SessionKind, val lessonId: String?, val exercises: List<com.multilingo.app.domain.Exercise>)

    /**
     * Prepares a session on a background thread, then reports on the main thread whether it started. While one is being
     * prepared (or is already open) further taps do nothing, so a double tap can never start two.
     */
    private fun start(onReady: (Boolean) -> Unit, plan: (LoadedCourse, ItemIndex, ExerciseGenerator, GeneratorOptions) -> Plan?) {
        val a = active ?: return onReady(false)
        val p = prepared ?: return onReady(false)
        if (starting || session?.isFinished == false) return
        starting = true
        val o = options()
        startJob = viewModelScope.launch {
            val s = try {
                withContext(Dispatchers.Default) {
                    plan(a, p.index, ExerciseGenerator(a.course, Random(System.nanoTime()), p.texts), o)
                        ?.let { it to LessonSession(it.kind, a.course.id, it.lessonId, it.exercises) }
                }?.takeIf { !it.second.isFinished && active === a }
            } finally { starting = false }
            if (s != null) {
                if (s.first.act != Activity.MistakePractice) { lastResult = null; rankUp = null } // practice returns to the result
                activity = s.first.act
                session = s.second
                sessionTick++
            }
            onReady(s != null)
        }
    }

    private var startJob: Job? = null

    /**
     * The learner moved to another screen: a session still being prepared must not open over it, and an abandoned one must
     * not stop the next from starting. A finished session is left alone, because it is being saved.
     */
    fun screenChanged(inSession: Boolean) {
        if (inSession) return
        stopAudio()
        startJob?.cancel()
        if (session?.isFinished == false) quitSession()
    }

    fun startLesson(lessonId: String, onReady: (Boolean) -> Unit) = start(onReady) { a, _, gen, o ->
        a.course.lesson(lessonId)?.let { lesson ->
            val level = a.levels.first { lv -> lv.units.any { u -> u.lessons.any { it.id == lessonId } } }.ordinal
            val parts = LessonParts.of(lesson, level)
            val done = c.repo.parts(a.course.id, lessonId, parts.size)
            val at = parts.indices.firstOrNull { it !in done } ?: parts.lastIndex
            Plan(Activity.Lesson(level, lessonId, lesson.kind, parts[at], parts.size), SessionKind.LESSON, lessonId, gen.forLesson(lesson, o.copy(level = level), parts, at))
        }
    }

    /** QA menu only: marks lessons and level tests done without playing them. */
    fun qaComplete(lessons: List<String>, tests: List<Int>) {
        if (!com.multilingo.app.BuildConfig.QA) return
        val course = active?.course?.id ?: return
        viewModelScope.launch {
            withContext(NonCancellable + Dispatchers.Default) { c.records.batch { c.repo.markDone(course, lessons, tests) } }
            refresh()
        }
    }

    fun startLevelTest(level: Int, onReady: (Boolean) -> Unit) = start(onReady) { a, index, gen, o ->
        a.levels.firstOrNull { it.ordinal == level }?.let { lv ->
            val items = LevelTests.items(lv, index, Random(System.nanoTime()))
            Plan(Activity.LevelTest(level), SessionKind.PRACTICE, null, gen.forItems(items, o.copy(maxReviewItems = items.size)))
        }
    }

    /** Opens a lesson further on in a level that is open, if the learner knows what comes before it. */
    fun startLessonTest(level: Int, lessonId: String, onReady: (Boolean) -> Unit) = start(onReady) { a, index, gen, o ->
        a.levels.firstOrNull { it.ordinal == level }?.let { lv ->
            val items = LessonTests.items(lv, lessonId, c.repo.courseState(a.course.id), index, Random(System.nanoTime()))
            if (items.isEmpty()) null else Plan(Activity.LessonTest(level, lessonId), SessionKind.PRACTICE, null, gen.forItems(items, o.copy(maxReviewItems = items.size)))
        }
    }

    fun startDailyReview(onReady: (Boolean) -> Unit) = start(onReady) { a, index, gen, o ->
        val due = Srs.dueQueue(c.repo.srsCards(a.course.id), today, limit = 15).mapNotNull { index.ref(it.itemId) }
        if (due.isEmpty()) null else Plan(Activity.DailyReview, SessionKind.PRACTICE, null, gen.forItems(due, o.copy(maxReviewItems = due.size)))
    }

    fun startMistakesReview(onReady: (Boolean) -> Unit) = start(onReady) { a, index, gen, o ->
        val refs = c.repo.mistakes(a.course.id).take(12).mapNotNull { index.ref(it.itemId) }
        if (refs.isEmpty()) null else Plan(Activity.Mistakes, SessionKind.MISTAKES, null, gen.forItems(refs, o.copy(maxReviewItems = refs.size)))
    }

    /** The challenge of a newsroom episode. Optional: it never stands between the learner and the next lesson. */
    fun startEpisode(id: String, onReady: (Boolean) -> Unit) = start(onReady) { a, index, _, _ ->
        a.episodes[id]?.let { ep -> Plan(Activity.Episode(ep.id, ep.level), SessionKind.PRACTICE, null, Newsroom.challenge(ep, a.course, index, Random(System.nanoTime()))) }
    }

    /** Best challenge score of an episode, or null if never finished. Stored with conversation bests, under the episode's id. */
    fun episodeBest(id: String): Int? = progress.scenarios[id]?.best

    /** Asks the wrong questions of the session just finished once more. */
    fun startMistakePractice() = start({}) { _, _, gen, _ ->
        lastResult?.result?.mistakes?.let { Plan(Activity.MistakePractice, SessionKind.MISTAKES, null, gen.forMistakes(it)) }
    }

    fun submit(answer: UserAnswer): Grade? {
        val s = session ?: return null
        if (s.awaitingContinue || s.isFinished) return null
        val g = s.submit(answer)
        if (answer !is UserAnswer.Skip) cue(if (g.correct) Cue.CORRECT else Cue.WRONG)
        if (answer is UserAnswer.Text && s.current is com.multilingo.app.domain.Exercise.Speak && activity != Activity.MistakePractice) c.repo.bumpCounter("speaking", "count")
        sessionTick++
        return g
    }

    /** Returns true when the session just finished (show the result). */
    fun continueSession(): Boolean {
        val s = session ?: return false
        if (!s.awaitingContinue) return false
        s.advance()
        sessionTick++
        if (s.isFinished) { finish(s); return true }
        return false
    }

    fun quitSession() {
        val s = session; val act = activity
        if (s != null && act != null && !s.isFinished) s.result().let { usage(usageEvent(act, it.accuracy, it.activeMillis / 1000, answered = it.firstTryTotal)) }
        session = null
        activity = null
    }

    /**
     * French being learned, words and sentences alike, in lessons, vocabulary and settings: slower by default (same pitch),
     * less so as the learner's level rises ([narrationSpeed]); [normal] plays it at the usual speed, [slow] at [slower] than the level's speed. Not conversations or the tutor (see [say]).
     */
    fun speak(text: String, normal: Boolean = false, slow: Boolean = false) =
        play(voices.narration(text), text, if (normal) 1f else if (slow) slower(levelSpeed) else levelSpeed)

    private val levelSpeed get() = narrationSpeed(position?.levelNumber ?: 1)

    /** A Kami News line, in its presenter's voice, at the lesson speed of the learner's level, or [slow] ([slower]). */
    fun speakNews(episodeId: String, personId: String, text: String, slow: Boolean = false) =
        play(voices.source(roles.castFor(episodeId, personId), text), text, if (slow) slower(levelSpeed) else levelSpeed)

    /** False only if neither a recording nor the phone can say it. */
    fun canSay(text: String) = speaker.canSpeak || voices.narration(text) is VoiceSource.Clip

    /** Replies of the AI tutor and of AI conversations: the phone's voice, apart from the characters. */
    fun speakTutor(text: String) = say(voices.tutor, text)

    /** A line of a scripted conversation, in the voice of the cast member who plays that person. */
    fun speakLine(scenarioId: String, personId: String, text: String) = say(roles.castFor(scenarioId, personId), text)

    /** One thing sounds at a time: whatever was playing stops first. Without a recording, or if it fails, the phone says it. */
    fun say(character: String?, text: String, slow: Boolean = false) = play(voices.source(character, text), text, if (slow) SLOW else 1f)

    private fun play(s: VoiceSource, text: String, speed: Float) {
        val rate = profile.settings.speechRate * speed
        when (s) {
            is VoiceSource.Clip -> {
                speaker.stop()
                clips.play(s.asset, rate) { speaker.speak(text, rate) }
            }
            VoiceSource.Device -> {
                clips.stop()
                speaker.speak(text, rate)
            }
        }
    }

    /** A short sound, if the learner has sounds on. */
    fun cue(c: Cue) { if (profile.settings.sound) sfx.play(c) }

    fun stopAudio() {
        clips.stop()
        speaker.stop()
    }

    private fun finish(s: LessonSession) {
        val a = active ?: return
        val act = activity ?: return
        val index = prepared?.index ?: return
        val r = s.result()
        val goal = profile.settings.dailyGoalXp
        cue(Cue.finished(r.accuracy))
        if (act == Activity.MistakePractice) {
            val right = s.size - r.mistakes.size
            c.repo.addMistakePractice(s.size, right)
            lastResult = lastResult?.copy(practised = right to s.size)
            session = null
            return
        }
        viewModelScope.launch {
            // Saving must complete even if the screen is closed meanwhile, and the result appears only once it is on disk.
            val summary = withContext(NonCancellable + Dispatchers.Default) {
                val done = c.records.batch { record(a, act, index, r, goal) }
                c.records.flush()
                done
            }
            reload()
            if (session === s) {
                rating = nextRating(s)
                lastResult = summary
                session = null
            }
            if (c.api.session != null) syncNow(quiet = true)
        }
    }

    /** Parts of a lesson and which of them are done (all, once the lesson is completed and not begun again). */
    fun lessonParts(lessonId: String, level: Int): Pair<List<LessonPart>, Set<Int>> {
        val parts = active?.course?.lesson(lessonId)?.let { l -> partsCache.getOrPut(lessonId) { LessonParts.of(l, level) } }.orEmpty()
        return parts to progress.openParts[lessonId to parts.size].orEmpty()
    }
    private val partsCache = HashMap<String, List<LessonPart>>()

    /** Writes everything a finished session changes. Runs off the main thread, as one unit. */
    private fun record(a: LoadedCourse, act: Activity, index: ItemIndex, r: SessionResult, goal: Int): ResultSummary {
        val course = a.course.id
        val streakBefore = c.repo.streak()
        val xpBefore = c.repo.xpOn(today)
        val stateBefore = c.repo.courseState(course)
        val now = steadyNow(save = true)
        val mult = Boosts.at(c.repo.boosts(), now).multiplier
        val millisBefore = c.repo.timeOn(today)
        val bonusRunsBefore = c.repo.runsOn(today, act.source)
        c.repo.addTime(r.activeMillis, act.source)

        // Mistakes and spaced repetition, by stable content id.
        val missed = r.missed.mapNotNull(index::id).toSet()
        val mastered = r.mastered.mapNotNull(index::id).toSet()
        for (id in missed) {
            val times = c.repo.recordMistake(course, id, if (id.contains(".s.")) "sentences" else "vocabulary")
            if (times > 1) usage("missed_again" to mapOf("content_id" to id, "times" to times))
        }
        for (id in mastered - missed) c.repo.clearMistake(course, id)
        // A matching exercise may repeat words of earlier parts; those were scheduled then, and are not scheduled twice in one lesson.
        val own = (act as? Activity.Lesson)?.let { l -> l.part.items(l.lessonId).mapNotNull(index::id).toSet() }
        for (id in missed + mastered) {
            if (own != null && id !in own) continue
            val card = c.repo.srsCard(course, id) ?: Srs.newCard(id, today)
            c.repo.saveSrs(course, Srs.review(card, Srs.recallFor(id !in missed, id in mastered), today))
        }

        var title: String? = null
        var testLevel: Int? = null
        var passed: Boolean? = null
        var passMark: Int? = null
        var lessonDone: LessonDone? = null
        var firstPass = false
        var boosted = false
        val newWords = prepared?.newWords.orEmpty()
        val xp = when (act) {
            is Activity.Lesson -> {
                title = a.course.lesson(act.lessonId)?.title
                lessonDone = c.repo.finishLessonPart(course, act.lessonId, act.parts, act.part.index, PartScore(r.firstTryCorrect, r.firstTryTotal, r.durationMillis),
                    act.kind == LessonKind.CHECKPOINT, act.source,
                    xpFor = { ex -> Xp.lesson(newWords[act.lessonId] ?: 0, ex, act.level, act.kind == LessonKind.SPEAKING, act.kind == LessonKind.CHECKPOINT) }, mult = mult)
                boosted = lessonDone?.first == true
                lessonDone?.xp ?: 0
            }
            is Activity.LevelTest -> {
                val lv = a.levels.first { it.ordinal == act.level }
                passMark = lv.test.passMark
                passed = LevelTests.passed(lv, r.accuracy)
                testLevel = act.level
                // XP for the first pass only: retaking a passed test used to pay again.
                firstPass = passed && act.level !in stateBefore.passedLevelTests
                if (passed) c.repo.passLevelTest(course, act.level, r.accuracy)
                boosted = firstPass
                if (firstPass) Xp.LEVEL_TEST * mult else 0
            }
            is Activity.LessonTest -> {
                title = a.course.lesson(act.lessonId)?.title
                passMark = LessonTests.PASS_MARK
                passed = r.accuracy >= LessonTests.PASS_MARK
                if (passed) c.repo.openLesson(course, act.lessonId)
                0
            }
            is Activity.Episode -> {
                val previous = c.repo.scenarios(course)[act.episodeId]?.best
                val stars = Newsroom.stars(r.accuracy)
                c.repo.saveScenario(course, act.episodeId, r.accuracy, stars)
                title = a.episodes[act.episodeId]?.title
                // As for conversations: first and improved results are boosted; replays are not.
                boosted = previous == null || r.accuracy > previous
                Rewards.scenarioXp(previous, r.accuracy, stars) * (if (boosted) mult else 1)
            }
            Activity.DailyReview, Activity.Mistakes -> Xp.REVIEW
            is Activity.Bonus -> (if (bonusRunsBefore < Sparks.BONUS_RUNS_PER_DAY) Xp.bonus(r.firstTryCorrect) * mult else 0).also { boosted = it > 0 }
            Activity.MistakePractice -> error("practice records nothing")
        }
        usage(usageEvent(act, r.accuracy, r.activeMillis / 1000, passed, complete = lessonDone != null))
        if (act !is Activity.Lesson) c.repo.addXp(course, xp, act.source, base = if (boosted) xp / mult else xp, mult = if (boosted) mult else 1) // a lesson awards its own, once
        val streakAfter = c.repo.streak()
        // A lesson part that is not the last earns no Sparks: achievements reached meanwhile unlock, and pay, with the whole lesson.
        val newAch = if (act is Activity.Lesson && lessonDone == null) emptyList() else Achievements.newlyUnlocked(c.repo.stats(), c.repo.achievements())
        newAch.forEach { c.repo.unlockAchievement(it.id); c.profiles.markTip("new|${it.id}") }
        val stateAfter = c.repo.courseState(course)
        val prog = Progression(a.levels)
        val courseDone = prog.next(stateAfter) == NextStep.CourseComplete && prog.next(stateBefore) != NextStep.CourseComplete
        val earned = reward(c.repo, a.course.id, a.levels, today, act, now, millisBefore, stateBefore, stateAfter, lessonDone, firstPass, newAch, streakAfter.current,
            bonus = if (act is Activity.Bonus && bonusRunsBefore < Sparks.BONUS_RUNS_PER_DAY) r.firstTryCorrect else null)
        return ResultSummary(
            result = r.copy(xp = xp, accuracy = lessonDone?.accuracy ?: r.accuracy, durationMillis = lessonDone?.millis ?: r.durationMillis), streak = streakAfter.current,
            streakExtended = streakAfter.lastActive == today && streakBefore.lastActive != today,
            freezeEarned = streakAfter.freezes > streakBefore.freezes,
            freezesUsed = if (streakAfter.lastActive == today && streakBefore.lastActive != today) maxOf(0, streakBefore.freezes - streakAfter.freezes) else 0,
            goalJustReached = earned.goalReached, courseCompleted = courseDone, xp = xp, title = title, testLevel = testLevel,
            levelTestPassed = passed, passMark = passMark, achievements = newAch.map { it.id },
            level = when (act) { is Activity.Lesson -> act.level; is Activity.LevelTest -> act.level; is Activity.LessonTest -> act.level; is Activity.Episode -> act.level; else -> null },
            before = stateBefore, after = stateAfter, todayXp = xpBefore + xp, goalXp = goal,
            lessonId = (act as? Activity.Lesson)?.lessonId, parts = (act as? Activity.Lesson)?.parts ?: 1,
            part = (act as? Activity.Lesson)?.let { if (lessonDone != null) it.parts else it.part.index + 1 } ?: 1,
            sparks = earned.sparks, mult = if (boosted) mult else 1, perfect = earned.perfect, perfectDone = earned.perfectDone,
            boostsEarned = earned.boosts, boostWaits = earned.waits, goalMinutes = earned.goalMinutes, minutesToday = earned.minutes,
            goalSparks = earned.goalSparks, bonusCorrect = if (act is Activity.Bonus) r.firstTryCorrect else null,
            bonusRewarded = act !is Activity.Bonus || bonusRunsBefore < Sparks.BONUS_RUNS_PER_DAY,
            episodeId = (act as? Activity.Episode)?.episodeId,
        )
    }

    // --- scenarios ----------------------------------------------------------------------------------

    var scenario by mutableStateOf<ScenarioSession?>(null)
        private set
    var scenarioTick by mutableIntStateOf(0)
        private set
    /** AI-voiced mode: lines from the AI character (labelled), objectives judged from content. */
    val aiScenarioLines = mutableStateListOf<ChatLine>()
    var aiScenarioMet by mutableStateOf<Set<String>>(emptySet())
        private set
    var aiBusy by mutableStateOf(false)
        private set

    /** The QA app opens every story, so that the owner can judge it without reaching its level. */
    fun scenarioUnlocked(sc: ScenarioPack): Boolean = (com.multilingo.app.BuildConfig.QA && sc.story) || progression?.scenarioOpen(sc.unlockLevel, sc.id in progress.scenarios, courseState()) ?: false

    /** Practice time in a conversation: each gap between replies counts at most a minute. */
    private var scenarioLast = 0L
    private var scenarioMillis = 0L
    private fun scenarioTickTime() {
        val t = System.currentTimeMillis()
        scenarioMillis += minOf(t - scenarioLast, GoalPlan.MAX_GAP_MS).coerceAtLeast(0)
        scenarioLast = t
    }

    fun startScenario(id: String) {
        val sc = active?.scenarios?.get(id)?.takeIf(::scenarioUnlocked) ?: return
        scenarioLast = System.currentTimeMillis(); scenarioMillis = 0L
        scenario = ScenarioSession(sc)
        aiScenarioLines.clear()
        aiScenarioMet = emptySet()
        scenarioTick++
    }

    fun answerScenario(text: String) {
        val s = scenario ?: return
        if (s.isFinished || text.isBlank()) return
        scenarioTickTime()
        s.answer(text)
        scenarioTick++
        if (s.isFinished) saveScenario(s.score().percent, s.score().stars)
    }

    fun scenarioHint(): String? = scenario?.hint().also { scenarioTick++ }

    private fun saveScenario(percent: Int, stars: Int) {
        val a = active ?: return
        val sc = scenario?.scenario ?: return
        viewModelScope.launch {
            val won = withContext(NonCancellable + Dispatchers.Default) {
                val won = c.records.batch {
                    val previous = c.repo.scenarios(a.course.id)[sc.id]?.best
                    val now = steadyNow(save = true)
                    val millisBefore = c.repo.timeOn(today)
                    val before = c.repo.courseState(a.course.id)
                    val millis = scenarioMillis.also { scenarioMillis = 0L }
                    c.repo.addTime(millis, Activity.SCENARIO)
                    usage("session_done" to mapOf("activity" to Activity.SCENARIO, "content_id" to sc.id, "level" to sc.unlockLevel, "score" to percent, "seconds" to millis / 1000))
                    c.repo.saveScenario(a.course.id, sc.id, percent, stars)
                    // First and improved results are boosted; replays are not.
                    val base = Rewards.scenarioXp(previous, percent, stars)
                    val mult = if (previous == null || percent > previous) Boosts.at(c.repo.boosts(), now).multiplier else 1
                    c.repo.addXp(a.course.id, base * mult, Activity.SCENARIO, base = base, mult = mult)
                    val newAch = Achievements.newlyUnlocked(c.repo.stats(), c.repo.achievements())
                    newAch.forEach { c.repo.unlockAchievement(it.id); c.profiles.markTip("new|${it.id}") }
                    val earned = reward(c.repo, a.course.id, a.levels, today, null, now, millisBefore, before, before, null, false, newAch, c.repo.streak().current, null)
                    (if (earned.boosts.isEmpty()) emptyList() else boosters(earned.boosts, earned.waits)) + newAch.sortedByDescending { it.tier }.map { Unlock.Badge(it.id) }
                }
                c.records.flush()
                won
            }
            refresh()
            unlocks += won
            if (c.api.session != null) syncNow(quiet = true)
        }
    }

    fun sendAiScenario(text: String) {
        val a = active ?: return
        val sc = scenario?.scenario ?: return
        if (text.isBlank() || aiBusy) return
        aiScenarioLines += ChatLine(true, text)
        scenarioTickTime()
        aiBusy = true
        val history = JSONArray()
        aiScenarioLines.filter { !it.error }.forEach { history.put(JSONObject().put("role", if (it.fromLearner) "user" else "assistant").put("content", it.text)) }
        val body = JSONObject().put("course_id", a.course.id).put("explain_lang", a.explain).put("scenario_id", sc.id)
            .put("cefr", sc.cefr.take(2).let { if (it == "Pr") "A1" else it }).put("messages", history)
        viewModelScope.launch {
            when (val r = c.api.postJson("/v1/ai/scenario/turn", body)) {
                is ApiResult.Ok -> {
                    val d = r.value
                    aiScenarioLines += ChatLine(false, d.optString("reply"), model = d.optString("model"))
                    d.optString("hint").takeIf { it.isNotBlank() && it != "null" }?.let { aiScenarioLines += ChatLine(false, "💡 $it") }
                    aiScenarioMet = d.optJSONArray("objectives_met")?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() } ?: aiScenarioMet
                }
                is ApiResult.Failure -> aiScenarioLines += ChatLine(false, "", error = true, notice = r.message)
                is ApiResult.Offline -> aiScenarioLines += ChatLine(false, "", error = true, notice = r.message)
            }
            aiBusy = false
        }
    }

    fun finishAiScenario() {
        val total = scenario?.scenario?.objectives?.size ?: return
        val percent = if (total == 0) 0 else aiScenarioMet.size * 100 / total
        if (aiScenarioMet.isEmpty()) return // nothing achieved: no record, no XP
        saveScenario(percent, when { percent >= 90 -> 3; percent >= 70 -> 2; percent >= 50 -> 1; else -> 0 })
    }

    // --- AI tutor -----------------------------------------------------------------------------------

    var tutorMode by mutableStateOf("learning")
    private val tutorChats = HashMap<String, SnapshotStateList<ChatLine>>()
    /** The chat of the chosen mode: each mode has its own, so nobody answers for someone else. */
    val tutorLines: SnapshotStateList<ChatLine> get() = tutorChats.getOrPut(tutorMode) { mutableStateListOf() }
    /** The cast member's name in the chosen mode (the tutor screen sets it), so the AI keeps that name. */
    var tutorPersona: String? = null

    /** [spoken]: said in a call, so the tutor answers briefly, in a way that reads well aloud. */
    fun sendTutor(text: String, lessonId: String? = null, spoken: Boolean = false) {
        val a = active ?: return
        if (text.isBlank() || aiBusy) return
        val lines = tutorLines // the reply goes to this chat, even if the learner changes the mode meanwhile
        if (lines.isEmpty()) c.repo.bumpCounter("tutor", "conversations")
        lines += ChatLine(true, text)
        aiBusy = true
        val history = JSONArray()
        lines.filter { !it.error }.takeLast(20).forEach { history.put(JSONObject().put("role", if (it.fromLearner) "user" else "assistant").put("content", it.text)) }
        val level = progression?.next(courseState()).let { s -> (s as? NextStep.Lesson)?.levelOrdinal ?: 1 }
        val cefr = a.levels.firstOrNull { it.ordinal == level }?.cefr?.take(2)?.let { if (it == "Pr") "A1" else it } ?: "A1"
        val body = JSONObject().put("course_id", a.course.id).put("native_lang", profile.languages.native.takeIf { it != a.target } ?: "en")
            .put("explain_lang", a.explain).put("ui_lang", profile.languages.ui).put("cefr", cefr).put("mode", tutorMode)
            .put("mistake_ids", JSONArray(c.repo.mistakes(a.course.id).take(10).map { it.itemId })).put("messages", history).put("spoken", spoken)
        tutorPersona?.let { body.put("persona", it) }
        (lessonId ?: (nextStep() as? NextStep.Lesson)?.lessonId)?.let { body.put("lesson_id", it) }
        viewModelScope.launch {
            when (val r = c.api.postJson("/v1/ai/tutor/chat", body)) {
                is ApiResult.Ok -> {
                    val d = r.value
                    val corr = d.optJSONArray("corrections")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
                        .map { Correction(it.optString("said"), it.optString("better"), it.optString("why").takeIf { w -> w.isNotBlank() && w != "null" }, it.optBoolean("verified")) }
                    val words = d.optJSONArray("new_words")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
                        .map { it.optString("text") to it.optString("meaning") }
                    lines += ChatLine(false, d.optString("reply"), corr, words, d.optString("model"))
                }
                is ApiResult.Failure -> lines += ChatLine(false, "", error = true, notice = if (r.status == 401) UiText.res(R.string.tutor_sign_in_needed) else r.message)
                is ApiResult.Offline -> lines += ChatLine(false, "", error = true, notice = r.message)
            }
            aiBusy = false
        }
    }

    fun clearTutor() = tutorLines.clear()

    // --- account and sync ---------------------------------------------------------------------------

    fun refreshServerStatus() {
        if (!c.api.ownServer) return
        viewModelScope.launch { account = account.copy(server = c.api.status()) }
    }

    fun signIn(email: String, password: String, createName: String?, nativeLang: String = profile.languages.native) = signInWith {
        if (createName != null) c.api.register(email.trim(), password, createName.trim(), nativeLang) else c.api.login(email.trim(), password)
    }

    fun signInWithGoogle(activity: android.content.Context) = signInWith {
        when (val proof = com.multilingo.app.net.GoogleSignIn.idToken(activity)) {
            is ApiResult.Ok -> proof.value?.let { c.api.google(it, profile.languages.native) }
            is ApiResult.Failure -> proof
            is ApiResult.Offline -> proof
        }
    }

    /** [ask] returns null when the learner changed their mind. */
    private fun signInWith(ask: suspend () -> ApiResult<com.multilingo.app.net.Session>?) {
        if (account.busy) return
        account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            account = when (val r = ask()) {
                null -> account.copy(busy = false)
                is ApiResult.Ok -> {
                    withContext(Dispatchers.IO) { c.records.offerAll() }
                    account.copy(busy = false, email = r.value.email, message = null).also { syncNow(quiet = false) }
                }
                is ApiResult.Failure -> account.copy(busy = false, message = r.message)
                is ApiResult.Offline -> account.copy(busy = false, message = r.message)
            }
        }
    }

    fun forgotPassword(email: String) {
        if (account.busy) return
        account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            account = account.copy(busy = false, message = when (val r = c.api.forgot(email.trim())) {
                is ApiResult.Ok -> UiText.res(R.string.account_forgot_sent)
                is ApiResult.Failure -> r.message
                is ApiResult.Offline -> r.message
            })
        }
    }

    fun signOut() {
        viewModelScope.launch { c.api.logout() }
        forgetAccount(UiText.res(R.string.account_signed_out))
    }

    /** Deletes the account on the server. Progress on this phone stays, as after signing out. */
    fun deleteAccount() {
        if (account.busy) return
        account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            when (val r = c.api.deleteAccount()) {
                is ApiResult.Ok -> forgetAccount(UiText.res(R.string.account_deleted))
                is ApiResult.Failure -> account = account.copy(busy = false, message = r.message)
                is ApiResult.Offline -> account = account.copy(busy = false, message = r.message)
            }
        }
    }

    private fun forgetAccount(message: UiText) {
        c.records.setCursor(0)
        c.tokens.lastSyncedAt = 0
        board = null; rankUp = null; c.profiles.boardSeen = null
        account = account.copy(email = null, busy = false, message = message, lastSyncedAt = 0)
    }

    private var syncing = false

    fun syncNow(quiet: Boolean = false) {
        if (c.api.session == null || syncing) return
        syncing = true
        if (!quiet) account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            val r = try {
                withContext(Dispatchers.IO) { c.recordSync.sync() }
            } catch (e: JSONException) {
                RecordSyncResult.Failed(UiText.res(R.string.net_unexpected_response), offline = false)
            }
            when (r) {
                is RecordSyncResult.Done -> {
                    val now = System.currentTimeMillis()
                    c.tokens.lastSyncedAt = now
                    if (r.pulled > 0) profile = withContext(Dispatchers.IO) { readProfile() }
                    refresh()
                    account = account.copy(busy = false, lastSyncedAt = now, syncError = null, message = if (quiet) account.message else UiText.res(R.string.account_synced))
                    if (boardOpened || c.profiles.boardSeen != null) loadBoard() // the XP is on the server now, so the ranking has it
                }
                is RecordSyncResult.Failed -> {
                    val out = c.api.session == null
                    account = account.copy(busy = false, email = if (out) null else account.email, syncError = r.message,
                        message = if (quiet && !out) account.message else r.message)
                    boardError = r.message
                }
            }
            syncing = false
        }
    }

    // --- weekly leaderboard ---------------------------------------------------------------------------

    /** The ranking as the server last sent it; null until it has. */
    var board by mutableStateOf<Board?>(null)
        private set
    var boardError by mutableStateOf<UiText?>(null)
        private set
    /** Old and new place, when the session just finished moved the learner up this week. */
    var rankUp by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    private var boardOpened = false
    /** The name the others see: the one the account was created with. */
    val boardName: String get() = c.api.session?.profileName.orEmpty()
    fun boardSeen(): BoardSeen? = c.profiles.boardSeen
    fun boardShown(me: BoardRow) { c.profiles.boardSeen = BoardSeen(me.id, me.rank, me.xp) }

    /** Sends new XP first, then asks for the ranking (see [syncNow]). */
    fun openBoard() {
        if (c.api.session == null) return
        boardOpened = true
        boardError = null
        syncNow(quiet = true)
    }

    fun joinBoard(on: Boolean) {
        viewModelScope.launch { loadBoard(on); if (!on && board?.joined == false) c.profiles.boardSeen = null }
    }

    private suspend fun loadBoard(join: Boolean? = null) {
        when (val r = c.api.board(join)) {
            is ApiResult.Ok -> {
                val old = board?.me
                val me = r.value.me
                if (old != null && me != null && old.id == me.id && me.rank < old.rank) rankUp = old.rank to me.rank
                board = r.value
                boardError = null
            }
            is ApiResult.Failure -> boardError = r.message
            is ApiResult.Offline -> boardError = r.message
        }
    }

    override fun onCleared() {
        speaker.shutdown()
        clips.shutdown()
        sfx.release()
    }
}

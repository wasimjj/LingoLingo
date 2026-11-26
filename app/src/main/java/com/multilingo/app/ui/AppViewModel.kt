package com.multilingo.app.ui
import com.multilingo.app.i18n.UiText
import com.multilingo.app.R

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multilingo.app.MultiLingoApp
import com.multilingo.app.audio.SoundEffects
import com.multilingo.app.audio.Speaker
import com.multilingo.app.audio.SpeechStatus
import com.multilingo.app.data.CourseInfo
import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.data.LanguageRegistry
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.LoadedCourse
import com.multilingo.app.data.ScenarioPack
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.data.UserProfile
import com.multilingo.app.data.records.LegacyMigration
import com.multilingo.app.data.records.RecordSyncResult
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.ItemIndex
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LevelTests
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.Rewards
import com.multilingo.app.domain.ScenarioSession
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.StreakState
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.net.ApiResult
import com.multilingo.app.net.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
    data class Lesson(val level: Int, val lessonId: String, val kind: LessonKind) : Activity
    data class LevelTest(val level: Int) : Activity
    data object DailyReview : Activity
    data object Mistakes : Activity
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
    /** Set for level tests: the level number (the UI writes "Level n test"). */
    val testLevel: Int? = null,
    val levelTestPassed: Boolean? = null,
    val passMark: Int? = null,
    val achievements: List<String> = emptyList(),
)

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
    private val sfx = SoundEffects()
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
    /** Bumped after every progress write so derived UI recomposes. */
    var progressTick by mutableIntStateOf(0)
        private set
    var account by mutableStateOf(AccountUi(c.api.isConfigured, c.api.session?.email, lastSyncedAt = c.tokens.lastSyncedAt))
        private set

    val activeLocale: String get() = active?.packs?.first()?.ttsLocale ?: "en-US"
    val onboarded: Boolean get() = profile.onboarded && active != null

    // --- loading ------------------------------------------------------------------------------------

    init { load() }

    fun load() {
        loadState = LoadState.Loading
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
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
            settings = settings, languages = langs)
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
        progressTick++
    }

    /** Opens a course in the best available explanation language for this learner. */
    fun openCourse(courseId: String) {
        val info = courses.firstOrNull { it.id == courseId } ?: run { loadState = LoadState.Error(UiText.res(R.string.error_course_missing, courseId)); return }
        val explain = profile.languages.explainLangFor(info.explainLangs, info.target)
            ?: run { loadState = LoadState.Error(UiText.res(R.string.error_course_languages)); return }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) { runCatching { c.packs.load(courseId, explain) } }
            loaded.fold(
                onSuccess = {
                    active = it
                    speaker.setLanguage(it.packs.first().ttsLocale)
                    loadState = LoadState.Ready
                },
                onFailure = { loadState = LoadState.Error(it.message?.let(UiText::Raw) ?: UiText.res(R.string.error_open_course)) },
            )
        }
    }

    // --- onboarding and settings --------------------------------------------------------------------

    fun completeOnboarding(courseId: String, nativeLang: String, startLevel: Int, goalXp: Int, name: String) {
        val info = courses.first { it.id == courseId }
        val langs = profile.languages.copy(native = nativeLang)
        val explain = langs.explainLangFor(info.explainLangs, info.target) ?: "en"
        profile = profile.copy(onboarded = true, name = name.trim().take(40), languages = langs, settings = profile.settings.copy(dailyGoalXp = goalXp))
        c.repo.enroll(courseId, explain, startLevel)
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

    fun resetProgress() {
        if (c.api.session != null) signOut()
        c.repo.clearAll()
        c.profiles.clear()
        profile = UserProfile()
        active = null
        session = null
        progressTick++
    }

    // --- derived progress ---------------------------------------------------------------------------

    val progression: Progression? get() = active?.let { Progression(it.levels) }
    fun courseState(): CourseState { progressTick; return active?.let { c.repo.courseState(it.course.id) } ?: CourseState() }
    fun nextStep(): NextStep? = progression?.next(courseState())
    val todayXp: Int get() { progressTick; return c.repo.xpOn(today) }
    val totalXp: Int get() { progressTick; return c.repo.totalXp() }
    val streakState: StreakState get() { progressTick; return c.repo.streak() }
    val displayedStreak: Int get() = StreakCalculator.displayed(streakState, today)
    val practicedToday: Boolean get() = StreakCalculator.practicedToday(streakState, today)
    fun xpByDay(): Map<LocalDate, Int> { progressTick; return c.repo.xpByDay() }
    fun mistakes() = active?.let { progressTick; c.repo.mistakes(it.course.id) }.orEmpty()
    fun dueCount(): Int = active?.let { progressTick; Srs.dueQueue(c.repo.srsCards(it.course.id), today).size } ?: 0
    fun stats() = run { progressTick; c.repo.stats() }
    fun unlockedAchievements(): Set<String> { progressTick; return c.repo.achievements() }
    fun scenarioRecords() = active?.let { progressTick; c.repo.scenarios(it.course.id) }.orEmpty()
    fun srsCard(itemId: String) = active?.let { c.repo.srsCard(it.course.id, itemId) }
    fun lessonBest(lessonId: String) = active?.let { progressTick; c.repo.lessonBest(it.course.id, lessonId) }

    // --- lesson sessions ----------------------------------------------------------------------------

    var session by mutableStateOf<LessonSession?>(null)
        private set
    var sessionTick by mutableIntStateOf(0)
        private set
    var activity by mutableStateOf<Activity?>(null)
        private set
    var lastResult by mutableStateOf<ResultSummary?>(null)
        private set

    private fun options() = GeneratorOptions(
        listening = profile.settings.listeningExercises && speaker.status != SpeechStatus.UNAVAILABLE && speaker.status != SpeechStatus.LANGUAGE_MISSING,
    )

    private fun generator() = ExerciseGenerator(active!!.course, Random(System.nanoTime()))

    fun startLesson(lessonId: String): Boolean {
        val a = active ?: return false
        val lesson = a.course.lesson(lessonId) ?: return false
        val level = a.levels.first { lv -> lv.units.any { u -> u.lessons.any { it.id == lessonId } } }.ordinal
        return begin(Activity.Lesson(level, lessonId, lesson.kind), SessionKind.LESSON, lessonId, generator().forLesson(lesson, options()))
    }

    fun startLevelTest(level: Int): Boolean {
        val a = active ?: return false
        val lv = a.levels.firstOrNull { it.ordinal == level } ?: return false
        val items = LevelTests.items(lv, ItemIndex(a.course), Random(System.nanoTime()))
        return begin(Activity.LevelTest(level), SessionKind.PRACTICE, null, generator().forItems(items, options().copy(maxReviewItems = items.size)))
    }

    fun startDailyReview(): Boolean {
        val a = active ?: return false
        val index = ItemIndex(a.course)
        val due = Srs.dueQueue(c.repo.srsCards(a.course.id), today, limit = 15).mapNotNull { index.ref(it.itemId) }
        if (due.isEmpty()) return false
        return begin(Activity.DailyReview, SessionKind.PRACTICE, null, generator().forItems(due, options().copy(maxReviewItems = due.size)))
    }

    fun startMistakesReview(): Boolean {
        val a = active ?: return false
        val index = ItemIndex(a.course)
        val refs = c.repo.mistakes(a.course.id).take(12).mapNotNull { index.ref(it.itemId) }
        if (refs.isEmpty()) return false
        return begin(Activity.Mistakes, SessionKind.MISTAKES, null, generator().forItems(refs, options().copy(maxReviewItems = refs.size)))
    }

    private fun begin(act: Activity, kind: SessionKind, lessonId: String?, exercises: List<com.multilingo.app.domain.Exercise>): Boolean {
        val s = LessonSession(kind, active!!.course.id, lessonId, exercises)
        if (s.isFinished) return false
        activity = act
        session = s
        sessionTick++
        return true
    }

    fun submit(answer: UserAnswer): Grade? {
        val s = session ?: return null
        if (s.awaitingContinue || s.isFinished) return null
        val g = s.submit(answer)
        if (profile.settings.sound && answer !is UserAnswer.Skip) if (g.correct) sfx.correct() else sfx.wrong()
        if (answer is UserAnswer.Text && s.current is com.multilingo.app.domain.Exercise.Speak) c.repo.bumpCounter("speaking", "count")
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
        session = null
        activity = null
    }

    fun speak(text: String, slow: Boolean = false) = speaker.speak(text, profile.settings.speechRate * if (slow) 0.6f else 1f)

    private fun finish(s: LessonSession) {
        val a = active ?: return
        val act = activity ?: return
        val r = s.result()
        val course = a.course.id
        val index = ItemIndex(a.course)
        val streakBefore = c.repo.streak()
        val xpBefore = c.repo.xpOn(today)
        val goal = profile.settings.dailyGoalXp
        val stateBefore = c.repo.courseState(course)

        // Mistakes and spaced repetition, by stable content id.
        val missed = r.missed.mapNotNull(index::id).toSet()
        val mastered = r.mastered.mapNotNull(index::id).toSet()
        for (id in missed) c.repo.recordMistake(course, id, if (id.contains(".s.")) "sentences" else "vocabulary")
        for (id in mastered - missed) c.repo.clearMistake(course, id)
        for (id in missed + mastered) {
            val card = c.repo.srsCard(course, id) ?: Srs.newCard(id, today)
            c.repo.saveSrs(course, Srs.review(card, Srs.recallFor(id !in missed, id in mastered), today))
        }

        var title: String? = null
        var testLevel: Int? = null
        var passed: Boolean? = null
        var passMark: Int? = null
        val xp = when (act) {
            is Activity.Lesson -> {
                c.repo.completeLesson(course, act.lessonId, r.accuracy)
                if (act.kind == LessonKind.CHECKPOINT) c.repo.markCheckpoint(course, act.lessonId)
                title = a.course.lesson(act.lessonId)?.title
                (if (act.kind == LessonKind.CHECKPOINT) Rewards.CHECKPOINT else Rewards.LESSON) + if (r.accuracy == 100) Rewards.PERFECT_BONUS else 0
            }
            is Activity.LevelTest -> {
                val lv = a.levels.first { it.ordinal == act.level }
                passMark = lv.test.passMark
                passed = LevelTests.passed(lv, r.accuracy)
                testLevel = act.level
                if (passed) { c.repo.passLevelTest(course, act.level, r.accuracy); Rewards.LEVEL_TEST } else Rewards.REVIEW
            }
            Activity.DailyReview, Activity.Mistakes -> Rewards.REVIEW
        }
        c.repo.addXp(course, xp, act::class.simpleName ?: "session")
        val streakAfter = c.repo.streak()
        val newAch = Achievements.newlyUnlocked(c.repo.stats(), c.repo.achievements())
        newAch.forEach { c.repo.unlockAchievement(it.id) }
        if (profile.settings.sound) sfx.complete()
        val stateAfter = c.repo.courseState(course)
        val prog = Progression(a.levels)
        val courseDone = prog.next(stateAfter) == NextStep.CourseComplete && prog.next(stateBefore) != NextStep.CourseComplete
        lastResult = ResultSummary(
            result = r.copy(xp = xp), streak = streakAfter.current,
            streakExtended = streakAfter.lastActive == today && streakBefore.lastActive != today,
            freezeEarned = streakAfter.freezes > streakBefore.freezes,
            freezesUsed = if (streakAfter.lastActive == today && streakBefore.lastActive != today) maxOf(0, streakBefore.freezes - streakAfter.freezes) else 0,
            goalJustReached = xpBefore < goal && xpBefore + xp >= goal, courseCompleted = courseDone, xp = xp, title = title, testLevel = testLevel,
            levelTestPassed = passed, passMark = passMark, achievements = newAch.map { it.id },
        )
        session = null
        progressTick++
        if (c.api.session != null) syncNow(quiet = true)
    }

    fun closeResult() { lastResult = null; activity = null }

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

    fun scenarioUnlocked(sc: ScenarioPack): Boolean = progression?.levelUnlocked(sc.unlockLevel, courseState()) ?: false

    fun startScenario(id: String) {
        val sc = active?.scenarios?.get(id) ?: return
        scenario = ScenarioSession(sc)
        aiScenarioLines.clear()
        aiScenarioMet = emptySet()
        scenarioTick++
    }

    fun answerScenario(text: String) {
        val s = scenario ?: return
        if (s.isFinished || text.isBlank()) return
        s.answer(text)
        scenarioTick++
        if (s.isFinished) saveScenario(s.score().percent, s.score().stars)
    }

    fun scenarioHint(): String? = scenario?.hint().also { scenarioTick++ }

    private fun saveScenario(percent: Int, stars: Int) {
        val a = active ?: return
        val sc = scenario?.scenario ?: return
        val previous = c.repo.scenarios(a.course.id)[sc.id]?.best
        c.repo.saveScenario(a.course.id, sc.id, percent, stars)
        c.repo.addXp(a.course.id, Rewards.scenarioXp(previous, percent, stars), "scenario")
        Achievements.newlyUnlocked(c.repo.stats(), c.repo.achievements()).forEach { c.repo.unlockAchievement(it.id) }
        progressTick++
        if (c.api.session != null) syncNow(quiet = true)
    }

    fun sendAiScenario(text: String) {
        val a = active ?: return
        val sc = scenario?.scenario ?: return
        if (text.isBlank() || aiBusy) return
        aiScenarioLines += ChatLine(true, text)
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

    val tutorLines = mutableStateListOf<ChatLine>()
    var tutorMode by mutableStateOf("learning")

    fun sendTutor(text: String, lessonId: String? = null) {
        val a = active ?: return
        if (text.isBlank() || aiBusy) return
        if (tutorLines.isEmpty()) c.repo.bumpCounter("tutor", "conversations")
        tutorLines += ChatLine(true, text)
        aiBusy = true
        val history = JSONArray()
        tutorLines.filter { !it.error }.takeLast(20).forEach { history.put(JSONObject().put("role", if (it.fromLearner) "user" else "assistant").put("content", it.text)) }
        val level = progression?.next(courseState()).let { s -> (s as? NextStep.Lesson)?.levelOrdinal ?: 1 }
        val cefr = a.levels.firstOrNull { it.ordinal == level }?.cefr?.take(2)?.let { if (it == "Pr") "A1" else it } ?: "A1"
        val body = JSONObject().put("course_id", a.course.id).put("native_lang", profile.languages.native.takeIf { it != a.target } ?: "en")
            .put("explain_lang", a.explain).put("ui_lang", profile.languages.ui).put("cefr", cefr).put("mode", tutorMode)
            .put("mistake_ids", JSONArray(c.repo.mistakes(a.course.id).take(10).map { it.itemId })).put("messages", history)
        (lessonId ?: (nextStep() as? NextStep.Lesson)?.lessonId)?.let { body.put("lesson_id", it) }
        viewModelScope.launch {
            when (val r = c.api.postJson("/v1/ai/tutor/chat", body)) {
                is ApiResult.Ok -> {
                    val d = r.value
                    val corr = d.optJSONArray("corrections")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
                        .map { Correction(it.optString("said"), it.optString("better"), it.optString("why").takeIf { w -> w.isNotBlank() && w != "null" }, it.optBoolean("verified")) }
                    val words = d.optJSONArray("new_words")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }.orEmpty()
                        .map { it.optString("text") to it.optString("meaning") }
                    tutorLines += ChatLine(false, d.optString("reply"), corr, words, d.optString("model"))
                }
                is ApiResult.Failure -> tutorLines += ChatLine(false, "", error = true, notice = if (r.status == 401) UiText.res(R.string.tutor_sign_in_needed) else r.message)
                is ApiResult.Offline -> tutorLines += ChatLine(false, "", error = true, notice = r.message)
            }
            aiBusy = false
        }
    }

    fun clearTutor() = tutorLines.clear()

    // --- account and sync ---------------------------------------------------------------------------

    fun refreshServerStatus() {
        if (!c.api.isConfigured) return
        viewModelScope.launch { account = account.copy(server = c.api.status()) }
    }

    fun signIn(email: String, password: String, createName: String?, nativeLang: String = profile.languages.native) {
        if (account.busy) return
        account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            val r = if (createName != null) c.api.register(email.trim(), password, createName.trim(), nativeLang) else c.api.login(email.trim(), password)
            account = when (r) {
                is ApiResult.Ok -> account.copy(busy = false, email = r.value.email, message = null).also { syncNow(quiet = false) }
                is ApiResult.Failure -> account.copy(busy = false, message = r.message)
                is ApiResult.Offline -> account.copy(busy = false, message = r.message)
            }
        }
    }

    fun signOut() {
        viewModelScope.launch { c.api.logout() }
        c.records.setCursor(0)
        c.tokens.lastSyncedAt = 0
        account = account.copy(email = null, message = UiText.res(R.string.account_signed_out), lastSyncedAt = 0)
    }

    private var syncing = false

    fun syncNow(quiet: Boolean = false) {
        if (c.api.session == null || syncing) return
        syncing = true
        if (!quiet) account = account.copy(busy = true, message = null)
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { c.recordSync.sync() }
            when (r) {
                is RecordSyncResult.Done -> {
                    val now = System.currentTimeMillis()
                    c.tokens.lastSyncedAt = now
                    if (r.pulled > 0) profile = readProfile()
                    progressTick++
                    account = account.copy(busy = false, lastSyncedAt = now, syncError = null, message = if (quiet) account.message else UiText.res(R.string.account_synced))
                }
                is RecordSyncResult.Failed -> {
                    val out = c.api.session == null
                    account = account.copy(busy = false, email = if (out) null else account.email, syncError = r.message,
                        message = if (quiet && !out) account.message else r.message)
                }
            }
            syncing = false
        }
    }

    override fun onCleared() {
        speaker.shutdown()
        sfx.release()
    }
}

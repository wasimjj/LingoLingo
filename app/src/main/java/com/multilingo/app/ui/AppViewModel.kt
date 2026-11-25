package com.multilingo.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.multilingo.app.audio.SoundEffects
import com.multilingo.app.audio.Speaker
import com.multilingo.app.audio.SpeechStatus
import com.multilingo.app.data.ContentRepository
import com.multilingo.app.data.Course
import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.Mistake
import com.multilingo.app.data.ProfileStore
import com.multilingo.app.data.Settings
import com.multilingo.app.data.UserProfile
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.UserAnswer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.random.Random

sealed interface LoadState {
    data object Loading : LoadState
    data class Error(val message: String) : LoadState
    data object Ready : LoadState
}

enum class HomeTab { LEARN, REVIEW, PROGRESS, PROFILE }

data class ResultSummary(
    val result: SessionResult,
    val streak: Int,
    val streakExtended: Boolean,
    val freezeEarned: Boolean,
    val freezesUsed: Int,
    val goalJustReached: Boolean,
    val courseCompleted: Boolean,
)

sealed interface Route {
    data object Onboarding : Route
    data object Home : Route
    data object Lesson : Route
    data class Result(val summary: ResultSummary) : Route
}

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val content = ContentRepository(app)
    private val store = ProfileStore(app)
    val speaker = Speaker(app)
    private val sfx = SoundEffects()
    private val today: LocalDate get() = LocalDate.now()

    var loadState by mutableStateOf<LoadState>(LoadState.Loading)
        private set
    var courses by mutableStateOf<List<Course>>(emptyList())
        private set
    var loadWarnings by mutableStateOf<List<String>>(emptyList())
        private set
    var profile by mutableStateOf(UserProfile())
        private set
    var route by mutableStateOf<Route>(Route.Home)
        private set
    var homeTab by mutableStateOf(HomeTab.LEARN)

    var session by mutableStateOf<LessonSession?>(null)
        private set
    /** Bumped whenever the mutable [session] changes, so Compose recomposes. */
    var sessionTick by mutableIntStateOf(0)
        private set

    val activeCourse: Course?
        get() = courses.firstOrNull { it.id == profile.activeCourseId } ?: courses.firstOrNull()

    val todayXp: Int get() = profile.xpOn(today)
    val displayedStreak: Int get() = StreakCalculator.displayed(profile.streak, today)
    val practicedToday: Boolean get() = StreakCalculator.practicedToday(profile.streak, today)

    init { load() }

    fun load() {
        loadState = LoadState.Loading
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { content.load() to store.load() } }
            outcome.fold(
                onSuccess = { (result, saved) ->
                    if (result.courses.isEmpty()) {
                        loadState = LoadState.Error("No courses could be loaded.\n" + result.failures.joinToString("\n"))
                        return@fold
                    }
                    courses = result.courses
                    loadWarnings = result.failures
                    profile = saved
                    activeCourse?.let { speaker.setLanguage(it.locale) }
                    route = if (saved.onboarded && saved.activeCourseId != null) Route.Home else Route.Onboarding
                    loadState = LoadState.Ready
                },
                onFailure = { loadState = LoadState.Error(it.message ?: "Could not read the lesson files.") },
            )
        }
    }

    private fun update(transform: (UserProfile) -> UserProfile) {
        profile = transform(profile)
        val snapshot = profile
        viewModelScope.launch(Dispatchers.IO) { store.save(snapshot) }
    }

    // --- Onboarding, courses and settings ---------------------------------------------------------

    fun completeOnboarding(courseId: String, startUnit: Int, settings: Settings, startNow: Boolean) {
        update {
            val cp = it.progressFor(courseId).copy(startUnit = startUnit)
            it.copy(onboarded = true, activeCourseId = courseId, settings = settings, courses = it.courses + (courseId to cp))
        }
        courses.firstOrNull { it.id == courseId }?.let { speaker.setLanguage(it.locale) }
        homeTab = HomeTab.LEARN
        route = Route.Home
        if (startNow) activeCourse?.let { c ->
            com.multilingo.app.data.nextLesson(c, profile.progressFor(c.id))?.let { startLesson(it.id) }
        }
    }

    fun selectCourse(id: String) {
        val course = courses.firstOrNull { it.id == id } ?: return
        update { it.copy(activeCourseId = id) }
        speaker.setLanguage(course.locale)
    }

    fun updateSettings(transform: (Settings) -> Settings) = update { it.copy(settings = transform(it.settings)) }
    fun setName(name: String) = update { it.copy(name = name.take(40)) }

    fun resetProgress() {
        store.clear()
        profile = UserProfile()
        session = null
        route = Route.Onboarding
    }

    fun removeMistake(m: Mistake) = update { p -> p.copy(mistakes = p.mistakes.filterNot { it.courseId == m.courseId && it.ref == m.ref }) }

    // --- Sessions ---------------------------------------------------------------------------------

    private fun generatorOptions() = GeneratorOptions(
        listening = profile.settings.listeningExercises && speaker.status != SpeechStatus.UNAVAILABLE && speaker.status != SpeechStatus.LANGUAGE_MISSING,
    )

    fun startLesson(lessonId: String) {
        val course = activeCourse ?: return
        val lesson = course.lesson(lessonId) ?: return
        val exercises = ExerciseGenerator(course, Random(System.nanoTime())).forLesson(lesson, generatorOptions())
        begin(LessonSession(SessionKind.LESSON, course.id, lesson.id, exercises))
    }

    fun startMistakesReview(): Boolean {
        val course = activeCourse ?: return false
        val refs = profile.mistakesFor(course.id).sortedByDescending { it.count }.map { it.ref }.filter { course.resolve(it) != null }
        if (refs.isEmpty()) return false
        val exercises = ExerciseGenerator(course, Random(System.nanoTime())).forItems(refs, generatorOptions())
        begin(LessonSession(SessionKind.MISTAKES, course.id, null, exercises))
        return true
    }

    /** Items from completed lessons in the active course. */
    fun learnedItems(course: Course): List<ItemRef> {
        val cp = profile.progressFor(course.id)
        return course.lessons.filter { cp.isCompleted(it.id) }.flatMap { l ->
            l.words.indices.map { ItemRef(l.id, ItemKind.WORD, it) } + l.sentences.indices.map { ItemRef(l.id, ItemKind.SENTENCE, it) }
        }
    }

    fun startPractice(): Boolean {
        val course = activeCourse ?: return false
        val refs = learnedItems(course)
        if (refs.isEmpty()) return false
        val exercises = ExerciseGenerator(course, Random(System.nanoTime())).forItems(refs, generatorOptions())
        begin(LessonSession(SessionKind.PRACTICE, course.id, null, exercises))
        return true
    }

    private fun begin(s: LessonSession) {
        if (s.isFinished) return
        session = s
        sessionTick++
        route = Route.Lesson
    }

    fun submit(answer: UserAnswer): Grade? {
        val s = session ?: return null
        if (s.awaitingContinue || s.isFinished) return null
        val grade = s.submit(answer)
        if (profile.settings.sound && answer !is UserAnswer.Skip) if (grade.correct) sfx.correct() else sfx.wrong()
        sessionTick++
        return grade
    }

    fun continueSession() {
        val s = session ?: return
        if (!s.awaitingContinue) return
        s.advance()
        sessionTick++
        if (s.isFinished) finish(s)
    }

    fun quitSession() {
        session = null
        route = Route.Home
    }

    fun speak(text: String, slow: Boolean = false) {
        val rate = profile.settings.speechRate * if (slow) 0.6f else 1f
        speaker.speak(text, rate)
    }

    private fun finish(s: LessonSession) {
        val result = s.result()
        val day = today
        val before = profile
        val streakUpdate = StreakCalculator.onActivity(before.streak, day)
        val goal = before.settings.dailyGoalXp
        val xpBefore = before.xpOn(day)
        val xpAfter = xpBefore + result.xp
        val course = courses.firstOrNull { it.id == result.courseId }

        update { p ->
            var courses = p.courses
            if (result.lessonId != null) {
                val cp = p.progressFor(result.courseId)
                val old = cp.lessons[result.lessonId] ?: LessonRecord()
                val rec = LessonRecord(old.timesCompleted + 1, maxOf(old.bestAccuracy, result.accuracy))
                courses = courses + (result.courseId to cp.copy(lessons = cp.lessons + (result.lessonId to rec)))
            }
            val epochDay = day.toEpochDay()
            val mistakes = p.mistakes.toMutableList()
            mistakes.removeAll { it.courseId == result.courseId && it.ref in result.mastered }
            for (ref in result.missed) {
                val i = mistakes.indexOfFirst { it.courseId == result.courseId && it.ref == ref }
                if (i >= 0) mistakes[i] = mistakes[i].copy(count = mistakes[i].count + 1, lastMissedEpochDay = epochDay)
                else mistakes += Mistake(result.courseId, ref, 1, epochDay)
            }
            val xpByDay = (p.xpByDay + (day to xpAfter)).filterKeys { !it.isBefore(day.minusDays(90)) }
            p.copy(
                courses = courses,
                totalXp = p.totalXp + result.xp,
                xpByDay = xpByDay,
                streak = streakUpdate.state,
                mistakes = mistakes.sortedByDescending { it.lastMissedEpochDay }.take(200),
            )
        }
        if (profile.settings.sound) sfx.complete()
        val courseCompleted = course != null && result.lessonId != null &&
            course.lessons.all { profile.progressFor(course.id).isCompleted(it.id) } &&
            !course.lessons.all { before.progressFor(course.id).isCompleted(it.id) }
        session = null
        route = Route.Result(
            ResultSummary(
                result = result,
                streak = streakUpdate.state.current,
                streakExtended = streakUpdate.extended,
                freezeEarned = streakUpdate.freezeEarned,
                freezesUsed = streakUpdate.freezesUsed,
                goalJustReached = xpBefore < goal && xpAfter >= goal,
                courseCompleted = courseCompleted,
            ),
        )
    }

    fun closeResult(reviewMistakes: Boolean = false) {
        route = Route.Home
        if (reviewMistakes) startMistakesReview()
    }

    fun courseProgress(course: Course): CourseProgress = profile.progressFor(course.id)

    override fun onCleared() {
        speaker.shutdown()
        sfx.release()
    }
}

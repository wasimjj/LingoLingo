package com.multilingo.app.debug

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import com.multilingo.app.data.CoursePack
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.Progression
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * M4.1 previews for the owner (debug builds only). They draw the bundled French course with a FIXED sample learner: no
 * database, profile, settings or network is read or written here, and the real progress rules ([Progression]) compute what
 * is shown.
 *
 * Extras: screen=system|home|path|level|lessonintro|lesson|vocab|conversation|tutor, theme=light|dark, hc, reduce, rtl = true,
 * scale=<text size>, mode=0|1|2 (tutor), play=true (plays the unit-completion feedback on the level screen), stage=done (its final state).
 */
class M4PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fun on(k: String) = intent.getStringExtra(k) == "true"
        val dark = intent.getStringExtra("theme") == "dark"
        val t = android.graphics.Color.TRANSPARENT
        val bars = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
        enableEdgeToEdge(bars, bars)
        val settings = Settings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, highContrast = on("hc"), reduceMotion = on("reduce"),
            textScale = intent.getStringExtra("scale")?.toFloatOrNull() ?: 1f)
        setContent {
            val sample by produceState<Sample?>(null) { value = withContext(Dispatchers.IO) { Sample.load(this@M4PreviewActivity) } }
            CompositionLocalProvider(LocalLayoutDirection provides if (on("rtl")) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                SoftTheme(settings) {
                    Box(Modifier.fillMaxSize().background(LocalSoft.current.ground)) {
                        sample?.let { M4Screen(intent.getStringExtra("screen") ?: "system", it, on("play"), intent.getStringExtra("stage") == "done",
                            intent.getStringExtra("mode")?.toIntOrNull() ?: 0) }
                    }
                }
            }
        }
    }
}

/** The bundled course and one invented learner: levels 1–3 finished, level 4 up to the checkpoint of unit 2. */
class Sample(val pack: CoursePack) {
    val prog = Progression(pack.levels)
    val level = pack.levels.first { it.ordinal == 4 }
    val unit = level.units[1]
    private val before = pack.levels.filter { it.ordinal < 4 }.flatMap { l -> l.units.flatMap { it.lessons } } + level.units[0].lessons
    val state = CourseState(completedLessons = (before + unit.lessons.dropLast(1)).map { it.id }.toSet(), passedLevelTests = setOf(1, 2, 3))
    val afterUnit = state.copy(completedLessons = state.completedLessons + unit.lessons.last().id)

    fun word(text: String) = pack.vocab.values.first { it.text == text }

    companion object {
        fun load(c: Context) = Sample(PackParser.parse(c.assets.open("packs/fr-en-s01.json").bufferedReader().use { it.readText() }))
    }
}

@Composable
private fun Ide(screen: String, dark: Boolean) {
    val c = LocalContext.current
    SoftTheme(Settings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, reduceMotion = true)) {
        Box(Modifier.fillMaxSize().background(LocalSoft.current.ground)) { M4Screen(screen, Sample.load(c), play = false, finished = false) }
    }
}

// The same screens in Android Studio's preview pane.
@Preview(name = "Home light", heightDp = 900) @Composable private fun P1() = Ide("home", false)
@Preview(name = "Home dark", heightDp = 900) @Composable private fun P2() = Ide("home", true)
@Preview(name = "Path light", heightDp = 900) @Composable private fun P3() = Ide("path", false)
@Preview(name = "Path dark", heightDp = 900) @Composable private fun P4() = Ide("path", true)
@Preview(name = "Level light", heightDp = 900) @Composable private fun P5() = Ide("level", false)
@Preview(name = "Level dark", heightDp = 900) @Composable private fun P6() = Ide("level", true)
@Preview(name = "Lesson light", heightDp = 900) @Composable private fun P7() = Ide("lesson", false)
@Preview(name = "Lesson dark", heightDp = 900) @Composable private fun P8() = Ide("lesson", true)
@Preview(name = "Vocabulary light", heightDp = 900) @Composable private fun P9() = Ide("vocab", false)
@Preview(name = "Vocabulary dark", heightDp = 900) @Composable private fun P10() = Ide("vocab", true)
@Preview(name = "Conversation light", heightDp = 900) @Composable private fun P11() = Ide("conversation", false)
@Preview(name = "Conversation dark", heightDp = 900) @Composable private fun P12() = Ide("conversation", true)
@Preview(name = "Tutor light", heightDp = 900) @Composable private fun P13() = Ide("tutor", false)
@Preview(name = "Tutor dark", heightDp = 900) @Composable private fun P14() = Ide("tutor", true)

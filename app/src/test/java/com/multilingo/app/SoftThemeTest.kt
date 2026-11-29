package com.multilingo.app

import androidx.compose.ui.graphics.Color
import com.multilingo.app.ui.theme.Contrast
import com.multilingo.app.ui.theme.softDark
import com.multilingo.app.ui.theme.softLight
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** M4.1: readable contrast in every theme, and the proposal stays out of all real screens but the reward pages until it is approved. */
class SoftThemeTest {
    @Test fun everyTextPairIsReadable() {
        val bad = ArrayList<String>()
        for (dark in listOf(false, true)) for (hc in listOf(false, true)) {
            val c = if (dark) softDark(hc) else softLight(hc)
            fun check(name: String, fg: Color, bg: Color, min: Double) {
                val r = Contrast.ratio(fg, bg)
                if (r < min) bad += "dark=$dark hc=$hc $name %.2f < $min".format(r)
            }
            for ((n, bg) in listOf("ground" to c.ground, "surface" to c.surface, "inset" to c.inset)) {
                check("text/$n", c.text, bg, if (hc) 7.0 else 4.5)
                check("muted/$n", c.muted, bg, if (hc) 7.0 else 4.5)
                check("accent/$n", c.accent, bg, 4.5)
                check("done/$n", c.done, bg, 4.5)
                check("danger/$n", c.danger, bg, 4.5)
                check("warm/$n", c.warm, bg, 4.5)
                check("guide/$n", c.guide, bg, 4.5)
            }
            check("onAccent", c.onAccent, c.accent, 4.5)
            check("onDone", c.onDone, c.done, 4.5)
            check("accentSoft", c.onAccentSoft, c.accentSoft, 4.5)
            check("doneSoft", c.onDoneSoft, c.doneSoft, 4.5)
            check("guideSoft", c.onGuideSoft, c.guideSoft, 4.5)
            check("warmSoft", c.onWarmSoft, c.warmSoft, 4.5)
            if (hc) check("line", c.line, c.surface, 3.0)
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun onlyTheRewardPagesUseTheProposal() {
        val root = File("src/main/java/com/multilingo/app")
        val users = root.walkTopDown().filter { it.extension == "kt" && it.name != "Soft.kt" && it.parentFile.name != "soft" }
            .filter { f -> f.readText().let { "ui.soft" in it || "SoftTheme" in it || "LocalSoft" in it } }.map { it.name }.toList()
        assertTrue("used by $users before the owner approved it", users == listOf("ResultScreen.kt")) // the owner asked for the reward pages
    }
}

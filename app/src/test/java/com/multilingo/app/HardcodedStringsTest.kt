package com.multilingo.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Localisation guard (WP9a). Interface text belongs in res/values/strings.xml, never in Kotlin. All app
 * code is scanned: screens, components, the view model, the domain layer and the network client. The
 * baseline is zero, so any new English literal in a UI parameter or a user-facing message fails the build.
 *
 * Not counted: course content (it comes from the content packs), the characters' proper names, internal
 * codes and identifiers, comments, and the QA menu, which only the QA app has.
 */
class HardcodedStringsTest {
    companion object {
        const val BASELINE = 0

        /** Literal text passed where the learner will see or hear it. */
        private val patterns = listOf(
            // Compose text and labels: Text("Continue"), title = "Settings", label = "Play", placeholder = …
            Regex("""(?:\bText|\btext|\blabel|\btitle|\bsubtitle|\bdescription|contentDescription|stateDescription|\bplaceholder|supportingText|ChunkyButton|\bTag|\bBadge|MessageState|ScreenScaffold|SectionCard|\bSection|ToggleRow|Heading|LoadingState|StatTile|StatPill|StatChip|KamiMessage)\s*[(=]\s*"(?=[^"]*[A-Za-z]{2})"""),
            // Messages created outside the UI must be UiText or codes, not English strings.
            Regex("""(?:LoadState\.Error|ApiResult\.Failure|ApiResult\.Offline|RecordSyncResult\.Failed|ChatLine|\bmessage\s*=|\bnote\s*=|\binstruction\b[^=]*=)\s*\(?\s*(?:\d+\s*,\s*)?"(?=[^"]*[A-Za-z]{2})"""),
            // Grades with an English note: Grade(true, x, "Almost")
            Regex("""\bGrade\([^)]*,\s*"[A-Za-z][^"]*"\s*\)"""),
        )

        private fun isComment(line: String) = line.trimStart().let { it.startsWith("*") || it.startsWith("//") || it.startsWith("/*") }

        fun scan(root: File): Map<String, Int> = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name != "QaMenu.kt" }
            .associate { f ->
                f.relativeTo(root).invariantSeparatorsPath.removePrefix("com/multilingo/app/") to f.readLines()
                    .filterNot(::isComment)
                    .filterNot { "animate" in it || "Transition" in it } // Compose animation labels are not UI text
                    .sumOf { line -> patterns.sumOf { it.findAll(line).count() } }
            }
            .filterValues { it > 0 }
    }

    @Test fun noHardcodedInterfaceText() {
        val counts = scan(File("src/main/java"))
        val total = counts.values.sum()
        val report = counts.entries.sortedByDescending { it.value }.joinToString("\n") { "  ${it.value}  ${it.key}" }
        println("Hardcoded UI strings: $total (baseline $BASELINE)\n$report")
        assertTrue("Hardcoded UI strings: $total (baseline $BASELINE). Use string resources or UiText.\n$report", total <= BASELINE)
    }

    @Test fun scannerCatchesTheCommonMistakes() {
        val dir = File(System.getProperty("java.io.tmpdir"), "ml-scan-" + System.nanoTime()).apply { mkdirs() }
        File(dir, "Bad.kt").writeText(
            """
            Text("Continue")
            ChunkyButton("Start lesson", {})
            loadState = LoadState.Error("Could not open the course.")
            ApiResult.Failure(401, "Not signed in")
            Grade(true, "", "Skipped")
            // Text("in a comment is fine")
            Text(stringResource(R.string.action_continue))
            """.trimIndent(),
        )
        assertEquals(5, scan(dir).values.sum())
        dir.deleteRecursively()
    }
}

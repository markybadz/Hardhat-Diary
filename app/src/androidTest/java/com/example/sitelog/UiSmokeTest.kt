package com.example.sitelog

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Taps through the real app: every tab, the main editors, and activity recreation (rotation) with unsaved typing. */
@RunWith(AndroidJUnit4::class)
class UiSmokeTest {
    // By default the test rule runs composition effects unconfined, so a database Flow can recompose the screen on Room's
    // background thread, which the real app never does (it crashed with "Can't create handler" and lost navigation).
    // A standard dispatcher keeps everything queued on the test's own thread, like the app's main thread.
    @OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(effectContext = StandardTestDispatcher())

    /** On timeout the failure message lists what was on screen, so the cause can be read from the CI annotation. */
    private fun waitFor(text: String) {
        try {
            ui.waitUntil(20_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            val seen = ui.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n ->
                val words = n.config.getOrNull(SemanticsProperties.EditableText)?.text ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                words?.let { if (SemanticsProperties.Disabled in n.config) "$it (disabled)" else it }
            }
            throw AssertionError("Waited for \"$text\". Texts on screen: ${seen.joinToString(" | ").take(1200)}")
        }
    }
    // Clicks through semantics: a touch aimed at screen coordinates can miss while the keyboard is still closing.
    private fun tap(text: String) { waitFor(text); ui.onAllNodesWithText(text).onFirst().performSemanticsAction(SemanticsActions.OnClick); ui.waitForIdle() }
    private fun tab(name: String) { ui.onNode(hasText(name) and isSelectable()).performScrollTo().performClick(); ui.waitForIdle() }
    private fun back() { ui.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; ui.waitForIdle() }

    private fun newProject(): String {
        val name = "CI project ${System.nanoTime()}"
        tap("+")
        waitFor("New project")
        ui.onNode(hasSetTextAction() and hasText("Project name")).performTextInput(name)
        tap("Create")
        waitFor("Overview")
        return name
    }

    /** New records must open their editor every time; this once failed about one run in three. */
    @Test fun newRecordsOpenRepeatedly() {
        repeat(8) { newProject(); tab("Issues"); tap("New issue"); waitFor("Title"); back(); back() }
    }

    @Test fun everyTabOpens() {
        newProject()
        listOf("Overview", "Diary", "Inspect", "Issues", "RFIs", "Risks", "Changes", "Progress", "RACI", "Minutes", "Tracker", "Report").forEach { tab(it) }
    }

    @Test fun typedIssueSurvivesRecreationAndShowsInTracker() {
        newProject()
        tab("Issues")
        tap("New issue")
        waitFor("Title")
        ui.onNode(hasSetTextAction() and hasText("Title")).performTextInput("Cracked tile at lobby")
        ui.activityRule.scenario.recreate()
        waitFor("Cracked tile at lobby")
        back()
        tab("Tracker")
        waitFor("Cracked tile at lobby")
    }

    @Test fun diaryInspectionMinutesRaciAndGuideOpen() {
        newProject()
        tab("Diary"); tap("New diary entry"); waitFor("Save and close"); back()
        tab("Inspect"); tap("New inspection"); tap("General site safety"); waitFor("Save and close"); back()
        tab("Minutes"); tap("New minutes"); waitFor("Share PDF"); back()
        tab("RACI"); tap("Load typical construction example"); waitFor("Add activity")
        tab("Overview")
        back()
        tap("Guide"); waitFor("Project management basics")
    }
}

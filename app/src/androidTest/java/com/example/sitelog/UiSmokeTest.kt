package com.example.sitelog

import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Taps through the running app from outside, the way a person would (UiAutomator). There is no test clock or test
 * dispatcher inside the app, so a failure here is about the app as it really runs. (The Compose test rule was tried
 * first: its own dispatcher took over database coroutines and produced failures the app itself cannot have.)
 */
@RunWith(AndroidJUnit4::class)
class UiSmokeTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(inst)
    private val pkg = inst.targetContext.packageName

    @Before fun launch() {
        device.wakeUp()
        val intent = inst.targetContext.packageManager.getLaunchIntentForPackage(pkg)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        inst.targetContext.startActivity(intent)
        waitFor(By.text("Projects"))
    }

    private fun onScreen(): String {
        val xml = ByteArrayOutputStream().also { device.dumpWindowHierarchy(it) }.toString()
        return Regex("(?:text|content-desc)=\"([^\"]+)\"").findAll(xml).map { it.groupValues[1] }.joinToString(" | ").take(1200)
    }

    private fun waitFor(selector: BySelector, what: String = selector.toString()): UiObject2 {
        val end = SystemClock.uptimeMillis() + 30_000
        while (SystemClock.uptimeMillis() < end) {
            device.wait(Until.findObject(selector), 2_000)?.let { return it }
            closeOtherAppsNotResponding()
        }
        throw AssertionError("Waited for $what. On screen: ${onScreen()}")
    }

    /** Slow CI emulators show "Pixel Launcher isn't responding" over the app. The same box about this app must still fail the test. */
    private fun closeOtherAppsNotResponding() {
        val title = device.findObject(By.textContains("isn't responding")) ?: return
        if (title.text.contains("Hardhat")) throw AssertionError("The app stopped responding: ${title.text}")
        device.findObject(By.text("Wait"))?.click()
        device.waitForIdle()
    }

    private fun waitText(text: String) = waitFor(By.text(text), "\"$text\"")
    private fun tap(text: String) { fresh { waitText(text).click() }; device.waitForIdle() }

    /** The screen can redraw between finding something and using it; find it again in that case. */
    private fun <T> fresh(action: () -> T): T {
        repeat(4) { try { return action() } catch (e: StaleObjectException) { device.waitForIdle() } }
        return action()
    }

    /** Something only that tab's page shows. (The accessibility "selected" flag proved unreliable on some emulators.) */
    private val pageOf = mapOf("Overview" to "Open issues", "Diary" to "New diary entry", "Inspect" to "New inspection", "Issues" to "New issue",
        "RFIs" to "New RFI", "Risks" to "New Risk", "Changes" to "New Change", "Progress" to "New milestone", "RACI" to "Load typical construction example",
        "Minutes" to "New minutes", "Tracker" to "0 open  |  0 overdue", "Report" to "PDF site report", "Audio" to "Start recording")

    private fun opened(name: String): Boolean {
        val page = pageOf.getValue(name)
        // A project with records shows other Tracker totals.
        val selector = if (name == "Tracker") By.textContains(" overdue") else By.text(page)
        return device.wait(Until.hasObject(selector), 2_000)
    }

    /**
     * The tab row scrolls sideways, so swipe along it until the tab shows. A tap made while the row is still moving only
     * stops it, so a tab counts as opened once its own page shows.
     */
    private fun tab(name: String) {
        var direction = Direction.LEFT
        var swipes = 0
        repeat(40) {
            val done = try {
                val tab = device.findObject(By.text(name))
                if (tab != null) {
                    tab.click(); device.waitForIdle()
                    opened(name)
                } else {
                    // The tab row is the highest scrollable thing on the screen.
                    waitFor(By.scrollable(true), "the tab row")
                    val row = device.findObjects(By.scrollable(true)).minBy { it.visibleBounds.top }
                    row.setGestureMargin(device.displayWidth / 8)
                    row.swipe(direction, 0.6f)
                    if (++swipes % 7 == 0) direction = if (direction == Direction.LEFT) Direction.RIGHT else Direction.LEFT
                    SystemClock.sleep(600)
                    false
                }
            } catch (e: StaleObjectException) {
                SystemClock.sleep(600); false
            }
            device.waitForIdle()
            if (done) return
            closeOtherAppsNotResponding()
        }
        throw AssertionError("No tab \"$name\". On screen: ${onScreen()}")
    }

    private fun shownText() = device.findObjects(By.pkg(pkg)).mapNotNull { runCatching { it.text }.getOrNull() }.sorted()

    private fun keyboardShown() = device.executeShellCommand("dumpsys input_method").contains("mInputShown=true")
    private fun focused() = device.executeShellCommand("dumpsys window").lineSequence().firstOrNull { "mCurrentFocus" in it }?.trim().orEmpty()

    /**
     * Press back and expect [target]. An open keyboard takes the first press, as it does for a person. A second press is
     * only allowed if something other than the app had the screen; a back press the app itself ignores fails the test.
     */
    private fun backTo(target: String) {
        closeOtherAppsNotResponding()
        if (keyboardShown()) { device.pressBack(); device.waitForIdle() }
        val before = focused()
        val screen = shownText()
        device.pressBack(); device.waitForIdle()
        if (device.wait(Until.hasObject(By.text(target)), 10_000)) return
        val after = focused()
        if (pkg !in before || pkg !in after) {
            closeOtherAppsNotResponding()
            // Never press again if that would leave a screen the first press already reached.
            if (device.hasObject(By.text(target))) return
            if (shownText() == screen) { device.pressBack(); device.waitForIdle() }
        }
        waitFor(By.text(target), "\"$target\" after back (focus before: $before; after: $after; keyboard: ${keyboardShown()})")
    }

    private fun newProject(): String {
        val name = "CI project ${System.nanoTime()}"
        tap("+")
        waitText("New project")
        fresh { waitFor(By.clazz("android.widget.EditText"), "the name field").text = name }
        device.waitForIdle()
        tap("Create")
        waitText("Overview")
        return name
    }

    /** New records must open their editor every time. */
    @Test fun newRecordsOpenRepeatedly() {
        repeat(5) {
            newProject(); tab("Issues"); tap("New issue"); waitText("Issue")
            backTo("New issue"); tap("Back"); waitText("Projects")
        }
    }

    @Test fun everyTabOpens() {
        newProject()
        listOf("Overview", "Diary", "Inspect", "Issues", "RFIs", "Risks", "Changes", "Progress", "RACI", "Minutes", "Tracker", "Report", "Audio").forEach { tab(it) }
    }

    @Test fun typedIssueSurvivesRotationAndShowsInTracker() {
        newProject()
        tab("Issues")
        tap("New issue")
        waitText("Issue")
        fresh { waitFor(By.clazz("android.widget.EditText"), "the title field").text = "Cracked tile at lobby" }
        try {
            device.setOrientationLeft(); device.waitForIdle()
            waitFor(By.textContains("Cracked tile at lobby"), "the typed title after rotating")
        } finally { device.setOrientationNatural(); device.unfreezeRotation() }
        device.waitForIdle()
        backTo("New issue")
        tab("Tracker")
        waitText("Cracked tile at lobby")
    }

    @Test fun diaryMinutesRaciAndGuideOpen() {
        newProject()
        tab("Diary"); tap("New diary entry"); waitText("Diary entry"); backTo("New diary entry")
        tab("Minutes"); tap("New minutes"); waitText("Share PDF"); backTo("New minutes")
        tab("RACI"); tap("Load typical construction example"); waitText("Add activity")
        tap("Back"); waitText("Projects")
        tap("Guide"); waitText("Project management basics")
    }

    @Test fun locationIsExplainedBeforeAndroidAsks() {
        newProject()
        tab("Diary"); tap("New diary entry")
        tap("Fill weather from my GPS location")
        waitText("Use your location?")
        tap("Not now")
        waitFor(By.textStartsWith("Weather was not looked up"), "the refusal note")
    }

    @Test fun recordingIsSavedAndListed() {
        newProject()
        tab("Audio")
        inst.uiAutomation.grantRuntimePermission(pkg, "android.permission.RECORD_AUDIO")
        tap("Start recording")
        waitFor(By.textStartsWith("Stop recording"), "the stop button")
        SystemClock.sleep(2_500)
        fresh { waitFor(By.textStartsWith("Stop recording"), "the stop button").click() }
        waitText("Delete recording")
        waitText("Transcribe")
    }
}

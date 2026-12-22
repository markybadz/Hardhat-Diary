package com.example.sitelog

import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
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
    private fun tap(text: String) { waitText(text).click(); device.waitForIdle() }

    /** The tab row scrolls sideways, so swipe along it until the tab shows. */
    private fun tab(name: String) {
        repeat(14) { i ->
            device.findObject(By.text(name))?.let { it.click(); device.waitForIdle(); return }
            // The tab row is the highest scrollable thing on the screen.
            waitFor(By.scrollable(true), "the tab row")
            val row = device.findObjects(By.scrollable(true)).minBy { it.visibleBounds.top }
            row.setGestureMargin(device.displayWidth / 8)
            row.swipe(if (i < 7) Direction.LEFT else Direction.RIGHT, 0.6f)
            device.waitForIdle()
        }
        throw AssertionError("No tab \"$name\". On screen: ${onScreen()}")
    }

    private fun back() { device.pressBack(); device.waitForIdle() }

    private fun newProject(): String {
        val name = "CI project ${System.nanoTime()}"
        tap("+")
        waitText("New project")
        waitFor(By.clazz("android.widget.EditText"), "the name field").text = name
        device.waitForIdle()
        tap("Create")
        waitText("Overview")
        return name
    }

    /** New records must open their editor every time. */
    @Test fun newRecordsOpenRepeatedly() {
        repeat(5) {
            newProject(); tab("Issues"); tap("New issue"); waitText("Issue")
            back(); waitText("New issue"); tap("Back"); waitText("Projects")
        }
    }

    @Test fun everyTabOpens() {
        newProject()
        listOf("Overview", "Diary", "Inspect", "Issues", "RFIs", "Risks", "Changes", "Progress", "RACI", "Minutes", "Tracker", "Report").forEach { tab(it) }
    }

    @Test fun typedIssueSurvivesRotationAndShowsInTracker() {
        newProject()
        tab("Issues")
        tap("New issue")
        waitText("Issue")
        waitFor(By.clazz("android.widget.EditText"), "the title field").text = "Cracked tile at lobby"
        try {
            device.setOrientationLeft(); device.waitForIdle()
            waitFor(By.textContains("Cracked tile at lobby"), "the typed title after rotating")
        } finally { device.setOrientationNatural(); device.unfreezeRotation() }
        device.waitForIdle()
        back(); waitText("New issue")
        tab("Tracker")
        waitText("Cracked tile at lobby")
    }

    @Test fun diaryMinutesRaciAndGuideOpen() {
        newProject()
        tab("Diary"); tap("New diary entry"); waitText("Diary entry"); back(); waitText("New diary entry")
        tab("Minutes"); tap("New minutes"); waitText("Share PDF"); back(); waitText("New minutes")
        tab("RACI"); tap("Load typical construction example"); waitText("Add activity")
        tap("Back"); waitText("Projects")
        tap("Guide"); waitText("Project management basics")
    }
}

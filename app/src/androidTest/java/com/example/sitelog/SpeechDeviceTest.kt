package com.example.sitelog

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.sitelog.data.Speech
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Downloads the real speech model the way the app does, then transcribes an English clip that ships with it. */
@RunWith(AndroidJUnit4::class)
class SpeechDeviceTest {
    @Test fun downloadsTheModelAndTranscribesSpeech() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val clip = File(ctx.cacheDir, "clip.wav")
        Speech.install(ctx, keep = mapOf("test_wavs/0.wav" to clip)) {}
        assertTrue("model installed", Speech.ready(ctx))
        for (language in listOf("en", "")) {
            val text = Speech.transcribe(ctx, clip, language) {}.lowercase()
            assertTrue("\"$language\" gave: $text", "nightfall" in text && "yellow lamps" in text)
        }
    }
}

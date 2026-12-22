package com.example.sitelog

import com.example.sitelog.data.Wav
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class WavTest {
    private fun wav(seconds: Double, quietAt: Double? = null): File = File.createTempFile("wav", ".wav").apply {
        deleteOnExit()
        val n = (seconds * Wav.RATE).toInt()
        val data = ByteArray(n * 2)
        for (i in 0 until n) {
            val quiet = quietAt != null && i >= quietAt * Wav.RATE && i < (quietAt + 0.5) * Wav.RATE
            val v = if (quiet) 0 else if (i % 2 == 0) 8000 else -8000
            data[i * 2] = (v and 0xff).toByte(); data[i * 2 + 1] = (v shr 8).toByte()
        }
        writeBytes(Wav.header(0) + data) // header still says zero, as after a crash
    }

    @Test fun repairWritesTheRealLength() {
        val f = wav(2.0); Wav.repair(f)
        assertArrayEquals(Wav.header((2 * Wav.RATE * 2).toLong()), f.readBytes().copyOf(Wav.HEADER))
        assertEquals(2000, Wav.durationMs(f))
    }

    @Test fun longAudioIsCutInPauses() {
        val sizes = mutableListOf<Int>(); var last = 0f
        Wav.forEachChunk(wav(65.0, quietAt = 25.0)) { s, done -> sizes += s.size; last = done }
        assertEquals(65 * Wav.RATE, sizes.sum())
        assertTrue(sizes.all { it <= 28 * Wav.RATE })
        assertEquals(25.1, sizes.first().toDouble() / Wav.RATE, 0.4)
        assertEquals(1f, last, 0.0001f)
    }

    @Test fun emptyRecordingGivesNoChunks() {
        Wav.forEachChunk(wav(0.0)) { _, _ -> fail("no audio expected") }
    }
}

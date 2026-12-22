package com.example.sitelog.data

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** 16-bit mono WAV, the format recordings are stored in. Pure Kotlin so it is unit-tested on the JVM. */
object Wav {
    const val RATE = 16_000
    const val HEADER = 44

    fun header(dataBytes: Long, rate: Int = RATE): ByteArray = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt((36 + dataBytes).toInt()); put("WAVE".toByteArray())
        put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(rate); putInt(rate * 2); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(dataBytes.toInt())
    }.array()

    /** Writes the sizes into the header from the file's real length, so a recording cut off by a crash is still playable. */
    fun repair(file: File) {
        if (file.length() < HEADER) return
        RandomAccessFile(file, "rw").use { it.write(header((file.length() - HEADER) / 2 * 2)) }
    }

    fun durationMs(file: File): Long = if (file.length() <= HEADER) 0 else (file.length() - HEADER) * 1000 / (RATE * 2)

    /**
     * Reads the file in pieces no longer than [maxSeconds] (the speech model handles at most 30), cutting at the quietest
     * moment in the last [searchSeconds] of each piece so that words are not split. Only one piece is in memory at a time.
     */
    fun forEachChunk(file: File, maxSeconds: Int = 28, searchSeconds: Int = 6, block: (samples: FloatArray, done: Float) -> Unit) {
        RandomAccessFile(file, "r").use { f ->
            val total = ((f.length() - HEADER) / 2).coerceAtLeast(0)
            var pos = 0L
            while (pos < total) {
                val want = minOf((maxSeconds * RATE).toLong(), total - pos).toInt()
                val bytes = ByteArray(want * 2)
                f.seek(HEADER + pos * 2); f.readFully(bytes)
                val shorts = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                val samples = FloatArray(want) { shorts.get(it) / 32768f }
                val cut = if (pos + want >= total) want else quietestCut(samples, want - searchSeconds * RATE)
                pos += cut
                block(if (cut == want) samples else samples.copyOf(cut), pos.toFloat() / total)
            }
        }
    }

    /** Middle of the quietest 0.2 s window starting at or after [from]. */
    fun quietestCut(s: FloatArray, from: Int, window: Int = RATE / 5): Int {
        var best = s.size; var bestEnergy = Float.MAX_VALUE
        var i = from.coerceAtLeast(0)
        while (i + window <= s.size) {
            var e = 0f
            for (j in i until i + window) e += s[j] * s[j]
            if (e < bestEnergy) { bestEnergy = e; best = i + window / 2 }
            i += window / 2
        }
        return best
    }
}

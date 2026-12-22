package com.example.sitelog.data

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The offline transcriber: the Whisper "tiny" multilingual model run by sherpa-onnx on the phone. The model is downloaded
 * once, checked against a fixed checksum, and then used without any network. Audio never leaves the phone.
 */
object Speech {
    const val MODEL_URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2"
    const val MODEL_SHA256 = "c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1"
    const val DOWNLOAD_MB = 111
    private val FILES = listOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt")

    /** Code to name. An empty code lets the model detect the language. */
    val LANGUAGES = listOf("" to "Detect automatically", "en" to "English", "tl" to "Tagalog / Filipino", "zh" to "Chinese", "ja" to "Japanese",
        "ko" to "Korean", "id" to "Indonesian", "ms" to "Malay", "th" to "Thai", "vi" to "Vietnamese", "hi" to "Hindi", "ar" to "Arabic",
        "es" to "Spanish", "fr" to "French", "de" to "German", "pt" to "Portuguese", "ru" to "Russian")

    fun dir(ctx: Context) = File(ctx.filesDir, "speech-model")
    fun ready(ctx: Context) = FILES.all { File(dir(ctx), it).length() > 0 }

    /** Downloads and unpacks the model. [keep] can name further files from the archive to unpack (used by the device test). */
    fun install(ctx: Context, keep: Map<String, File> = emptyMap(), progress: (Float) -> Unit) {
        val archive = File(ctx.cacheDir, "speech-model.tar.bz2")
        val target = dir(ctx).apply { mkdirs() }
        try {
            val c = URL(MODEL_URL).openConnection() as HttpURLConnection
            c.connectTimeout = 30_000; c.readTimeout = 60_000
            try {
                if (c.responseCode != 200) throw IOException("The download server answered ${c.responseCode}.")
                val length = c.contentLengthLong.takeIf { it > 0 } ?: (DOWNLOAD_MB * 1_048_576L)
                var got = 0L
                c.inputStream.use { input -> archive.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n); got += n; progress((got.toFloat() / length).coerceAtMost(1f) * 0.8f) }
                } }
            } finally { c.disconnect() }
            if (BackupFormat.sha256(archive) != MODEL_SHA256) throw IOException("The download was incomplete or changed. Please try again.")
            TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
                var unpacked = 0
                while (true) {
                    val e = tar.nextEntry ?: break
                    val name = e.name.substringAfter('/')
                    // Only fixed names are written, so nothing in the archive chooses where a file goes.
                    val dest = if (name in FILES) File(target, "$name.part") else keep[name] ?: continue
                    dest.outputStream().use { tar.copyTo(it) }
                    if (name in FILES) { if (!dest.renameTo(File(target, name))) throw IOException("Could not save the model."); progress(0.8f + 0.2f * ++unpacked / FILES.size) }
                }
            }
            if (!ready(ctx)) throw IOException("The model files are missing from the download.")
        } finally {
            archive.delete()
            target.listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
        }
    }

    /** Blocking; call from a background thread. */
    fun transcribe(ctx: Context, wav: File, language: String, progress: (Float) -> Unit): String {
        check(ready(ctx)) { "The speech model is not installed." }
        val d = dir(ctx)
        val config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(encoder = File(d, FILES[0]).path, decoder = File(d, FILES[1]).path, language = language, task = "transcribe"),
                tokens = File(d, FILES[2]).path, numThreads = Runtime.getRuntime().availableProcessors().coerceIn(1, 4), modelType = "whisper",
            )
        )
        val recognizer = OfflineRecognizer(null, config)
        try {
            val parts = mutableListOf<String>()
            Wav.forEachChunk(wav) { samples, done ->
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(samples, Wav.RATE)
                    recognizer.decode(stream)
                    recognizer.getResult(stream).text.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
                } finally { stream.release() }
                progress(done)
            }
            return parts.joinToString(" ")
        } finally { recognizer.release() }
    }
}

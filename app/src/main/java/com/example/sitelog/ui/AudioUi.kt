package com.example.sitelog.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.sitelog.data.Recording
import com.example.sitelog.data.Speech
import com.example.sitelog.data.Wav
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Writes the microphone to a WAV file on its own thread until [stop] is called. */
private class Recorder(val file: File, source: AudioRecord) {
    @Volatile private var running = true
    @Volatile var bytes = 0L
        private set
    private val worker = thread(name = "recorder") {
        try {
            file.outputStream().use { out ->
                out.write(Wav.header(0))
                val buf = ByteArray(3200)
                source.startRecording()
                while (running) {
                    val n = source.read(buf, 0, buf.size)
                    if (n < 0) break
                    out.write(buf, 0, n); bytes += n
                }
            }
        } finally {
            source.release()
            Wav.repair(file)
        }
    }
    fun stop() { running = false; worker.join(2_000) }
}

@SuppressLint("MissingPermission")
private fun startRecorder(file: File): Recorder? = try {
    val min = AudioRecord.getMinBufferSize(Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val source = AudioRecord(MediaRecorder.AudioSource.MIC, Wav.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, Wav.RATE * 2))
    if (source.state == AudioRecord.STATE_INITIALIZED) Recorder(file, source) else { source.release(); null }
} catch (e: Exception) { null }

private fun clock(ms: Long) = String.format(Locale.US, "%d:%02d", ms / 60_000, ms / 1000 % 60)

@Composable
fun AudioTab(vm: SiteViewModel, pid: Long) {
    val ctx = LocalContext.current
    val recordings by vm.dao.recordings(pid).collectAsStateWithLifecycle(emptyList())
    var recorder by remember { mutableStateOf<Recorder?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var note by rememberSaveable { mutableStateOf("") }
    var explaining by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var askDownload by rememberSaveable { mutableStateOf<Long?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    var playing by remember { mutableStateOf<Pair<Long, MediaPlayer>?>(null) }
    fun stopPlaying() { playing?.second?.release(); playing = null }
    fun finish() {
        val r = recorder ?: return
        recorder = null
        r.stop()
        if (Wav.durationMs(r.file) < 500) r.file.delete()
        else vm.addRecording(pid, "Recording " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()), r.file)
    }
    fun begin() {
        stopPlaying()
        val f = File(File(ctx.filesDir, "audio").apply { mkdirs() }, "rec_${System.currentTimeMillis()}.wav")
        recorder = startRecorder(f)
        note = if (recorder == null) "The microphone could not be opened. Close other apps that are using it and try again." else ""
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) begin() else note = "Recording needs the microphone. You can allow it in your phone's settings."
    }
    // Android cuts the microphone off once the app is out of sight, so save what there is at that moment.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { finish(); stopPlaying() }
    DisposableEffect(Unit) { onDispose { finish(); stopPlaying() } }
    if (recorder != null) DisposableEffect(Unit) {
        val window = (ctx as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    LaunchedEffect(recorder) { while (recorder != null) { elapsed = (recorder?.bytes ?: 0) * 1000 / (Wav.RATE * 2); kotlinx.coroutines.delay(200) } }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.height(4.dp))
        if (recorder == null) Button(onClick = {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin() else explaining = true
        }, Modifier.fillMaxWidth()) { Text("Start recording") }
        else Button(onClick = { finish() }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) {
            Text("Stop recording  ${clock(elapsed)}")
        }
        if (recorder != null) Text("Keep this screen open. Recording stops if you leave the app or this tab.", style = MaterialTheme.typography.bodySmall)
        Row {
            OutlinedButton(onClick = { picking = true }) { Text("Language: " + Speech.LANGUAGES.first { it.first == language }.second) }
            DropdownMenu(picking, { picking = false }) { Speech.LANGUAGES.forEach { (code, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { language = code; picking = false }) } }
        }
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
        vm.speechMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (recordings.isEmpty()) Text("No recordings yet. Tell people you are recording before you start.", Modifier.padding(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(recordings, key = { it.id }) { r ->
                val job = vm.speechJob
                RecordingCard(vm, r, isPlaying = playing?.first == r.id,
                    onPlay = {
                        val was = playing?.first; stopPlaying()
                        if (was != r.id) try {
                            val m = MediaPlayer()
                            m.setDataSource(r.path); m.prepare(); m.setOnCompletionListener { stopPlaying() }; m.start(); playing = r.id to m
                        } catch (e: Exception) { note = "This recording could not be played." }
                    },
                    status = if (job?.id == r.id) job.label else null,
                    canTranscribe = job == null && recorder == null,
                    onTranscribe = { if (Speech.ready(ctx)) vm.transcribe(r.id, language) else askDownload = r.id },
                    onShare = {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, r.title).putExtra(Intent.EXTRA_TEXT, r.transcript), "Share transcript"))
                    },
                    onDelete = { deleting = r.id })
            }
        }
    }
    if (explaining) AlertDialog(
        onDismissRequest = { explaining = false },
        title = { Text("Use the microphone?") },
        text = { Text("Recordings are saved only on this phone. Nothing is sent anywhere unless you share it. Tell people you are recording, and follow the law where you are.") },
        confirmButton = { TextButton(onClick = { explaining = false; perm.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { explaining = false }) { Text("Not now") } },
    )
    askDownload?.let { id ->
        AlertDialog(
            onDismissRequest = { askDownload = null },
            title = { Text("Download the transcriber?") },
            text = { Text("This is a one-time download of about ${Speech.DOWNLOAD_MB} MB from GitHub, best on Wi-Fi. After that, transcription works without internet and your audio never leaves the phone.") },
            confirmButton = { TextButton(onClick = { askDownload = null; vm.transcribe(id, language) }) { Text("Download") } },
            dismissButton = { TextButton(onClick = { askDownload = null }) { Text("Not now") } },
        )
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete this recording?") },
            text = { Text("The audio and its transcript are removed from this phone.") },
            confirmButton = { TextButton(onClick = { deleting = null; stopPlaying(); vm.deleteRecording(id) }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RecordingCard(vm: SiteViewModel, r: Recording, isPlaying: Boolean, status: String?, canTranscribe: Boolean,
    onPlay: () -> Unit, onTranscribe: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(r.title, fontWeight = FontWeight.Bold)
            Text(clock(r.durationMs), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPlay) { Text(if (isPlaying) "Stop" else "Play") }
                OutlinedButton(enabled = canTranscribe, onClick = onTranscribe) { Text(if (r.transcript.isBlank()) "Transcribe" else "Transcribe again") }
            }
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall)
            if (r.transcript.isNotBlank()) {
                var text by remember(r.id) { mutableStateOf(r.transcript) }
                var saved by remember(r.id) { mutableStateOf(r.transcript) }
                // A new transcription replaces what is shown; the echo of the user's own typing does not move the cursor.
                LaunchedEffect(r.transcript) { if (r.transcript != saved) { text = r.transcript; saved = r.transcript } }
                OutlinedTextField(text, { text = it; saved = it; vm.saveTranscript(r.id, it) }, label = { Text("Transcript (check it against the audio)") }, modifier = Modifier.fillMaxWidth(), maxLines = 12)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (r.transcript.isNotBlank()) TextButton(onClick = onShare) { Text("Share text") }
                TextButton(onClick = onDelete) { Text("Delete recording") }
            }
        }
    }
}

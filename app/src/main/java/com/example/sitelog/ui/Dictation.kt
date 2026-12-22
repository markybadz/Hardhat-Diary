package com.example.sitelog.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/** Language tags offered in the picker. "" = phone default. Any other tag can be typed under "Other". */
private val LANGS = listOf(
    "" to "Phone default", "en-PH" to "English (Philippines)", "fil-PH" to "Filipino", "en-US" to "English (US)", "en-GB" to "English (UK)",
    "ceb-PH" to "Cebuano", "es-ES" to "Spanish", "zh-CN" to "Chinese (Mandarin)", "ar-SA" to "Arabic", "hi-IN" to "Hindi",
    "id-ID" to "Indonesian", "ja-JP" to "Japanese", "ko-KR" to "Korean", "fr-FR" to "French", "de-DE" to "German", "pt-BR" to "Portuguese (Brazil)",
)

fun joinText(current: String, add: String): String = if (add.isBlank()) current else if (current.isBlank()) add.trim() else current.trimEnd() + "\n" + add.trim()

/**
 * Speech-to-text using Android's built-in recognizer. Listens continuously until Stop is pressed and
 * hands each recognised phrase to [onText]. Needs the microphone permission; works offline only when the
 * phone has the offline pack for the chosen language.
 */
@Composable
fun DictateButton(onText: (String) -> Unit) {
    val ctx = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var lang by rememberSaveable { mutableStateOf("") }
    var custom by rememberSaveable { mutableStateOf("") }
    var offline by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val recognizer = remember { mutableStateOf<SpeechRecognizer?>(null) }
    val active = rememberUpdatedState(listening)
    val sink = rememberUpdatedState(onText)
    val tag = custom.trim().ifBlank { lang }

    fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
        if (tag.isNotBlank()) { putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag); putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag) }
    }

    fun stop() { listening = false; partial = ""; recognizer.value?.run { cancel(); destroy() }; recognizer.value = null }

    fun start() {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { error = "No speech recognition service on this phone. Install or enable Google speech services."; return }
        error = null
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        r.setRecognitionListener(object : RecognitionListener {
            fun again() { if (active.value) runCatching { r.startListening(intent()) } }
            override fun onResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { sink.value(it) }
                partial = ""; again()
            }
            override fun onPartialResults(b: Bundle?) { partial = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "" }
            override fun onError(code: Int) {
                when (code) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again()
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> { /* a restart is already queued */ }
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> { error = "This language is not available on the phone${if (offline) " offline. Turn off 'Prefer offline' or download its offline pack in Google settings" else ""}."; stop() }
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { error = "Microphone permission is needed."; stop() }
                    else -> { error = "Speech recognition stopped (error $code). Check the connection or try another language."; stop() }
                }
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        recognizer.value = r
        listening = true
        r.startListening(intent())
    }

    DisposableEffect(Unit) { onDispose { recognizer.value?.run { cancel(); destroy() } } }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else error = "Microphone permission was denied." }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!listening) {
                OutlinedButton(onClick = {
                    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start() else perm.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text("Dictate (voice to text)") }
            } else Button(onClick = { stop() }) { Text("Stop dictating") }
            Box {
                TextButton(onClick = { menu = true }) { Text(if (custom.isNotBlank()) custom.trim() else LANGS.firstOrNull { it.first == lang }?.second ?: lang) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    LANGS.forEach { (t, n) -> DropdownMenuItem(text = { Text(n) }, onClick = { lang = t; custom = ""; menu = false; if (listening) { stop() } }) }
                }
            }
        }
        if (listening) Text(if (partial.isBlank()) "Listening..." else partial, style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(offline, { offline = it }, enabled = !listening); Spacer(Modifier.width(8.dp)); Text("Prefer offline", style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(custom, { custom = it }, label = { Text("Other language tag (e.g. th-TH, vi-VN)") }, singleLine = true, enabled = !listening, modifier = Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

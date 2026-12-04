package io.github.immidi.typewriterime.ghost

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.util.ArrayDeque
import kotlin.random.Random

/**
 * Haunted Ghost Typewriter Controller (inspired by the ghost-writer concept):
 * - When RECORD_AUDIO permission & on-device SpeechRecognizer are available, listens to your voice,
 *   drives the cursive ink-loop scribble waveform from live RMS dB, and queues recognized characters
 *   to autonomously hammer the physical mechanical keys on the keyboard.
 * - When mic permission is unavailable (or triggered in demo/clipboard mode), smoothly auto-types
 *   clipboard text or a classic haunted-typewriter quote so the keys visibly move on their own.
 * - Remains 100% compliant with ZERO INTERNET permission in AndroidManifest.xml.
 */
class GhostTyperController(
    private val context: Context,
    private val callback: Callback
) {

    interface Callback {
        fun onGhostStateChanged(active: Boolean, languageLabel: String)
        fun onGhostAmplitude(level: Float)
        fun onGhostTypeChar(ch: Char)
    }

    var isActive: Boolean = false
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val charQueue = ArrayDeque<Char>()
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentLanguageTag: String = "zh-CN"
    private var lastPartialText: String = ""
    private var isVoiceListening: Boolean = false

    private val typingStepRunnable = object : Runnable {
        override fun run() {
            if (!isActive) return
            val next = charQueue.pollFirst()
            if (next != null) {
                callback.onGhostAmplitude(0.55f + Random.nextFloat() * 0.40f)
                callback.onGhostTypeChar(next)
                val delayMs = when (next) {
                    ' ', '，', ',' -> 62L
                    '.', '。', '!', '！', '\n' -> 125L
                    else -> 40L + Random.nextLong(22L)
                }
                handler.postDelayed(this, delayMs)
            } else if (!isVoiceListening) {
                // Finished auto-typing demo / clipboard snippet
                stop()
            } else {
                // Keep breathing softly while waiting for more speech
                callback.onGhostAmplitude(0.18f)
                handler.postDelayed(this, 90L)
            }
        }
    }

    fun toggle(isChinese: Boolean, clipboardFallback: String? = null) {
        if (isActive) {
            stop()
        } else {
            start(isChinese, clipboardFallback)
        }
    }

    fun start(isChinese: Boolean, clipboardFallback: String? = null) {
        if (isActive) stop()
        isActive = true
        currentLanguageTag = if (isChinese) "zh-CN" else "en-US"
        val badge = if (isChinese) "中文 · 幽灵" else "English"
        lastPartialText = ""
        charQueue.clear()

        callback.onGhostStateChanged(true, badge)

        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (hasAudioPerm && SpeechRecognizer.isRecognitionAvailable(context)) {
            isVoiceListening = true
            startSpeechSession()
            handler.postDelayed(typingStepRunnable, 60L)
        } else {
            // Graceful offline Haunted Clipboard / Demo Auto-Typer so keys visibly dance even without mic!
            isVoiceListening = false
            val script = when {
                !clipboardFallback.isNullOrBlank() && clipboardFallback.length in 3..140 -> clipboardFallback
                isChinese -> "键盘里住着一只小幽灵，我来说话，它帮我敲打字机。"
                else -> "I think there is a ghost living inside my keyboard. "
            }
            enqueueText(script)
            handler.postDelayed(typingStepRunnable, 120L)
        }
    }

    fun startDemoText(text: String, languageLabel: String = "幽灵代打") {
        if (isActive) stop()
        isActive = true
        isVoiceListening = false
        charQueue.clear()
        callback.onGhostStateChanged(true, languageLabel)
        enqueueText(text)
        handler.postDelayed(typingStepRunnable, 100L)
    }

    fun stop() {
        isActive = false
        isVoiceListening = false
        charQueue.clear()
        handler.removeCallbacksAndMessages(null)
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        callback.onGhostAmplitude(0f)
        callback.onGhostStateChanged(false, "")
    }

    private fun enqueueText(text: String) {
        for (ch in text) {
            charQueue.addLast(ch)
        }
    }

    private fun startSpeechSession() {
        if (!isActive || !isVoiceListening) return
        runCatching {
            speechRecognizer?.destroy()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    callback.onGhostAmplitude(0.22f)
                }

                override fun onBeginningOfSpeech() {
                    callback.onGhostAmplitude(0.5f)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0.12f, 1.0f)
                    callback.onGhostAmplitude(norm)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    callback.onGhostAmplitude(0.18f)
                }

                override fun onError(error: Int) {
                    if (!isActive) return
                    // Auto-restart on silence timeout; gracefully stop on fatal audio error
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        handler.postDelayed({ startSpeechSession() }, 250L)
                    } else {
                        stop()
                    }
                }

                override fun onResults(results: Bundle?) {
                    val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    emitDiff(best, addTrailingSpace = !currentLanguageTag.startsWith("zh"))
                    lastPartialText = ""
                    if (isActive && isVoiceListening) {
                        handler.postDelayed({ startSpeechSession() }, 180L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    emitDiff(best, addTrailingSpace = false)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            sr.startListening(intent)
        }.onFailure {
            stop()
        }
    }

    private fun emitDiff(latest: String, addTrailingSpace: Boolean) {
        if (latest.isEmpty()) return
        if (latest.startsWith(lastPartialText)) {
            val delta = latest.substring(lastPartialText.length)
            if (delta.isNotEmpty()) enqueueText(delta)
            lastPartialText = latest
        } else if (lastPartialText.isEmpty()) {
            enqueueText(latest)
            lastPartialText = latest
        }
        if (addTrailingSpace && latest.isNotEmpty() && !latest.endsWith(" ")) {
            charQueue.addLast(' ')
        }
    }

    fun release() {
        stop()
    }
}

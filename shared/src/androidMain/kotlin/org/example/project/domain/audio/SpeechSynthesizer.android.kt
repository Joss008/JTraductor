package org.example.project.domain.audio

import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.example.project.platform.AndroidPlatformBridge
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

actual class SpeechSynthesizer actual constructor() {
    private val initMutex = Mutex()
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null
    private val utteranceCounter = AtomicLong(0L)
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private suspend fun ensureInitialized(): TextToSpeech? {
        initMutex.withLock {
            if (tts != null && initDeferred?.isCompleted == true) {
                return if (initDeferred?.await() == true) tts else null
            }
            if (initDeferred == null) {
                val deferred = CompletableDeferred<Boolean>()
                initDeferred = deferred
                withContext(Dispatchers.Main) {
                    val context = AndroidPlatformBridge.requireContext()
                    tts = TextToSpeech(context) { status ->
                        if (status == TextToSpeech.SUCCESS) {
                            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit

                                override fun onDone(utteranceId: String?) {
                                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                                }

                                @Deprecated("Deprecated in Android SDK")
                                override fun onError(utteranceId: String?) {
                                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                                }

                                override fun onError(utteranceId: String?, errorCode: Int) {
                                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                                }

                                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                    utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                                }
                            })
                            deferred.complete(true)
                        } else {
                            deferred.complete(false)
                        }
                    }
                }
            }
        }
        val ready = initDeferred?.await() == true
        return if (ready) tts else null
    }

    actual suspend fun speak(text: String, languageTag: String) {
        if (text.isBlank()) return
        val engine = ensureInitialized() ?: return

        val utteranceId = "jtrad_tts_${utteranceCounter.incrementAndGet()}"
        val completion = CompletableDeferred<Unit>()
        pendingUtterances[utteranceId] = completion

        try {
            val started = withContext(Dispatchers.Main) {
                val requestedLocale = Locale.forLanguageTag(languageTag)
                val availability = engine.isLanguageAvailable(requestedLocale)
                if (availability >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = requestedLocale
                } else {
                    val fallbackLocale = Locale.forLanguageTag(requestedLocale.language)
                    if (engine.isLanguageAvailable(fallbackLocale) >= TextToSpeech.LANG_AVAILABLE) {
                        engine.language = fallbackLocale
                    }
                }
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId) != TextToSpeech.ERROR
            }
            if (!started) {
                pendingUtterances.remove(utteranceId)
                return
            }
            completion.await()
        } finally {
            val removed = pendingUtterances.remove(utteranceId)
            if (removed != null && !removed.isCompleted) {
                withContext(Dispatchers.Main) {
                    runCatching { engine.stop() }
                }
            }
        }
    }

    actual fun stop() {
        pendingUtterances.values.forEach { it.complete(Unit) }
        pendingUtterances.clear()
        runCatching { tts?.stop() }
    }

    actual fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        initDeferred = null
    }
}

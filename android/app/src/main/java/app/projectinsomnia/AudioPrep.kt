package app.projectinsomnia

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File

/**
 * Turns each chosen word into a sound file, once, using the phone's own
 * offline voice. The files are kept on the phone and reused every night,
 * so no internet is ever needed and the screen can stay off.
 */
class AudioPrep(private val context: Context) {

    enum class VoiceState { READY, MISSING_DATA, NOT_SUPPORTED, ENGINE_ERROR }

    private var tts: TextToSpeech? = null
    private var ready = false
    private val main = Handler(Looper.getMainLooper())
    private val pendingOnReady = mutableListOf<() -> Unit>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            main.post {
                ready = status == TextToSpeech.SUCCESS
                pendingOnReady.forEach { it() }
                pendingOnReady.clear()
            }
        }
    }

    private fun whenReady(block: () -> Unit) {
        if (ready || tts == null) block() else pendingOnReady.add(block)
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
    }

    fun audioDir(lang: Lang): File = File(context.filesDir, "audio/${lang.code}").apply { mkdirs() }

    fun fileFor(lang: Lang, key: String): File =
        File(audioDir(lang), key.replace(":", "_") + ".wav")

    fun isPrepared(lang: Lang, key: String): Boolean = fileFor(lang, key).let { it.exists() && it.length() > 1000 }

    fun checkVoice(lang: Lang, cb: (VoiceState) -> Unit) = whenReady {
        val engine = tts
        if (!ready || engine == null) { cb(VoiceState.ENGINE_ERROR); return@whenReady }
        val r = engine.isLanguageAvailable(lang.locale)
        cb(
            when (r) {
                TextToSpeech.LANG_MISSING_DATA -> VoiceState.MISSING_DATA
                TextToSpeech.LANG_NOT_SUPPORTED -> VoiceState.NOT_SUPPORTED
                else -> VoiceState.READY
            }
        )
    }

    /** Speak a word right now (preview button). */
    fun preview(lang: Lang, text: String) = whenReady {
        val engine = tts ?: return@whenReady
        engine.language = lang.locale
        engine.setSpeechRate(0.8f)
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "preview")
    }

    /**
     * Make the sound files for [keys] that don't exist yet.
     * [progress] gets (done, total); [finished] gets the number of failures.
     */
    fun prepare(
        lang: Lang,
        keys: List<String>,
        progress: (Int, Int) -> Unit,
        finished: (Int) -> Unit,
    ) = whenReady {
        val engine = tts
        if (!ready || engine == null) { finished(keys.size); return@whenReady }

        val todo = keys.filter { !isPrepared(lang, it) }
        if (todo.isEmpty()) { finished(0); return@whenReady }

        engine.language = lang.locale
        engine.setSpeechRate(0.75f)  // calm, slow voice for the night

        var done = 0
        var failed = 0
        val total = todo.size
        progress(0, total)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { step(false) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { step(true) }
            override fun onError(utteranceId: String?, errorCode: Int) { step(true) }

            private fun step(err: Boolean) {
                main.post {
                    if (err) failed++
                    done++
                    progress(done, total)
                    if (done == total) finished(failed)
                }
            }
        })

        for (key in todo) {
            val text = Vocab.word(key)?.inLang(lang)
            val result = if (text == null) TextToSpeech.ERROR
                else engine.synthesizeToFile(text, Bundle(), fileFor(lang, key), key)
            if (result != TextToSpeech.SUCCESS) {
                // the engine refused this one: count it as failed so we never hang
                main.post {
                    failed++
                    done++
                    progress(done, total)
                    if (done == total) finished(failed)
                }
            }
        }
    }

    /** All prepared files for the given words, in order. */
    fun files(lang: Lang, keys: Collection<String>): List<File> =
        keys.map { fileFor(lang, it) }.filter { it.exists() && it.length() > 1000 }
}

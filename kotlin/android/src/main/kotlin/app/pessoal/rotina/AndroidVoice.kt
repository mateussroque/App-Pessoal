package app.pessoal.rotina

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.pessoal.rotina.core.Dictation
import app.pessoal.rotina.ui.Voice

/** O ditado do Android. Usa o que roda dentro do celular; sem ele, o do serviço de voz que a pessoa já tem. */
class AndroidVoice(private val activity: Activity, private val allow: suspend () -> Boolean) : Voice, RecognitionListener {
    override var listening by mutableStateOf(false)
        private set
    override var problem by mutableStateOf<String?>(null)
        private set
    private var recognizer: SpeechRecognizer? = null
    private var said = Dictation()
    private var heard: (String) -> Unit = {}
    /** Pausas seguidas sem fala. */
    private var silences = 0

    override suspend fun start(text: String, heard: (String) -> Unit) {
        problem = null
        if (!allow()) { problem = "Sem o microfone não dá para ouvir. Libere em Configurações, na página do Prumo, ou escreva."; return }
        said = Dictation(text)
        this.heard = heard
        silences = 0
        val inside = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)
        if (!inside && !SpeechRecognizer.isRecognitionAvailable(activity)) { problem = NONE; return }
        open(inside && !retried)
    }

    private fun open(inside: Boolean) {
        recognizer?.destroy()
        recognizer = (if (inside && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(activity) else SpeechRecognizer.createSpeechRecognizer(activity))
            .apply { setRecognitionListener(this@AndroidVoice) }
        listening = true
        listen()
    }

    private fun listen() {
        recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true))
    }

    override fun stop() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }

    private fun take(results: Bundle?): Boolean {
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (text.isNotBlank()) heard(said.hear(text))
        return text.isNotBlank()
    }

    override fun onPartialResults(results: Bundle?) { if (listening) take(results) }

    /** O Android encerra a cada pausa. Quem conta o dia para e pensa: continua ouvindo. */
    override fun onResults(results: Bundle?) {
        if (!listening) return
        if (take(results)) silences = 0
        said.keep()
        listen()
    }

    override fun onError(error: Int) {
        if (!listening) return
        val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        when {
            quiet && ++silences < 2 -> { said.keep(); listen() }
            quiet -> stop()
            // O ditado de dentro do celular existe, mas sem português.
            Build.VERSION.SDK_INT >= 31 && (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)
                && !retried && SpeechRecognizer.isRecognitionAvailable(activity) -> { retried = true; open(inside = false) }
            else -> { stop(); problem = if (error == SpeechRecognizer.ERROR_NETWORK || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) "O ditado deste celular precisa de internet. Dá para escrever também." else NONE }
        }
    }

    private var retried = false

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rms: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(type: Int, params: Bundle?) = Unit

    private companion object {
        const val NONE = "Não consegui ouvir por aqui. Toque no texto e use o microfone do teclado."
    }
}

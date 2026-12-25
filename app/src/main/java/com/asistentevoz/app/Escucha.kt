package com.asistentevoz.app

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Escucha una frase en español y avisa de lo que oyó.
 * No guarda el audio ni el texto. Usa solo el reconocimiento que hace el
 * propio celular: si no lo tiene, no escucha, para no enviar audio a internet.
 */
class Escucha(private val contexto: Context, private val oyente: Oyente) : RecognitionListener {

    interface Oyente {
        fun alCambiarEstado(escuchando: Boolean, mensaje: Int)
        /** Lo oído hasta el momento; puede cambiar mientras se habla. */
        fun alOir(texto: String)
        /** La frase completa, cuando ya se dejó de escuchar. */
        fun alTerminar(texto: String)
    }

    val disponible: Boolean = disponibleEn(contexto)

    var activa = false
        private set

    /** Por qué terminó la última escucha, o null si terminó bien. */
    var ultimoError: Int? = null
        private set

    private var reconocedor: SpeechRecognizer? = null

    private val pedido = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        val local = Locale.getDefault()
        val idioma = if (local.language == "es") local.toLanguageTag() else "es-ES"
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        // Las órdenes son cortas: no hace falta un silencio largo para darlas por terminadas.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Le dice al reconocedor qué frases son las más probables.
            putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(Comando.EJEMPLOS))
        }
    }

    fun empezar() {
        if (!disponible) {
            cambiar(false, R.string.modo_no_disponible)
            return
        }
        ultimoError = null
        val actual = reconocedor ?: crear().also { reconocedor = it }
        cambiar(true, R.string.escuchando)
        actual.startListening(pedido)
    }

    fun cancelar() {
        reconocedor?.cancel()
        cambiar(false, R.string.listo)
    }

    fun cerrar() {
        activa = false
        reconocedor?.destroy()
        reconocedor = null
    }

    @TargetApi(Build.VERSION_CODES.S) // solo se llama si "disponible", que ya comprueba la versión
    private fun crear(): SpeechRecognizer =
        SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto).also {
            it.setRecognitionListener(this)
        }

    private fun cambiar(escuchando: Boolean, mensaje: Int) {
        activa = escuchando
        oyente.alCambiarEstado(escuchando, mensaje)
    }

    private fun mejorTexto(resultados: Bundle?): String? =
        resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.takeIf { it.isNotBlank() }

    override fun onPartialResults(parciales: Bundle?) {
        if (activa) mejorTexto(parciales)?.let(oyente::alOir)
    }

    override fun onResults(resultados: Bundle?) {
        if (!activa) return
        val texto = mejorTexto(resultados)
        texto?.let(oyente::alOir)
        cambiar(false, if (texto != null) R.string.listo else R.string.error_no_entendi)
        texto?.let(oyente::alTerminar)
    }

    override fun onError(error: Int) {
        if (!activa) return
        ultimoError = error
        val faltaIdioma = error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
        if (faltaIdioma && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            reconocedor?.triggerModelDownload(pedido)
        }
        cambiar(
            false,
            when {
                faltaIdioma -> R.string.error_idioma
                error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.error_no_entendi
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.error_permiso
                else -> R.string.error_general
            }
        )
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    companion object {
        /** Si el celular puede reconocer la voz por sí mismo. */
        fun disponibleEn(contexto: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(contexto)
    }
}

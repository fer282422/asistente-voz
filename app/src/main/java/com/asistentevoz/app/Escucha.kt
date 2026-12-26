package com.asistentevoz.app

import android.annotation.TargetApi
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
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

    private val reloj = Handler(Looper.getMainLooper())
    private val vigilar = Runnable(::comprobarSenal)
    private var ultimaSenal = 0L

    private fun pedido() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, idioma)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    }

    fun empezar() {
        if (!disponible) {
            cambiar(false, R.string.modo_no_disponible)
            return
        }
        ultimoError = null
        val actual = reconocedor ?: crear().also { reconocedor = it }
        cambiar(true, R.string.escuchando)
        ultimaSenal = SystemClock.elapsedRealtime()
        reloj.postDelayed(vigilar, SIN_SENAL_MS)
        actual.startListening(pedido())
    }

    fun cancelar() {
        reconocedor?.cancel()
        cambiar(false, R.string.listo)
    }

    fun cerrar() {
        activa = false
        reloj.removeCallbacks(vigilar)
        soltarReconocedor()
    }

    private fun soltarReconocedor() {
        reconocedor?.destroy()
        reconocedor = null
    }

    /** A veces el reconocedor se queda colgado sin avisar; sin esto no se volvería a escuchar. */
    private fun comprobarSenal() {
        val falta = ultimaSenal + SIN_SENAL_MS - SystemClock.elapsedRealtime()
        if (falta > 0) reloj.postDelayed(vigilar, falta) else fallar(ERROR_SIN_RESPUESTA)
    }

    private fun hayVida() {
        ultimaSenal = SystemClock.elapsedRealtime()
    }

    @TargetApi(Build.VERSION_CODES.S) // solo se llama si "disponible", que ya comprueba la versión
    private fun crear(): SpeechRecognizer =
        SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto).also {
            it.setRecognitionListener(this)
        }

    /** El celular puede tener otro español distinto del suyo, como el de España; si es así, se usa ese. */
    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private fun revisarIdioma() {
        if (idiomaRevisado) return
        idiomaRevisado = true
        val nuevo = crear().also { reconocedor = it }
        nuevo.checkRecognitionSupport(pedido(), contexto.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(soporte: RecognitionSupport) {
                fun elegir(idiomas: List<String>) = idiomas.filter { it.startsWith("es") }
                    .let { lista -> lista.firstOrNull { it == idioma } ?: lista.firstOrNull() }
                val instalado = elegir(soporte.installedOnDeviceLanguages)
                idioma = instalado ?: elegir(soporte.supportedOnDeviceLanguages) ?: return
                if (instalado == null && reconocedor === nuevo) nuevo.triggerModelDownload(pedido())
            }

            override fun onError(error: Int) = Unit
        })
    }

    private fun cambiar(escuchando: Boolean, mensaje: Int) {
        activa = escuchando
        reloj.removeCallbacks(vigilar)
        oyente.alCambiarEstado(escuchando, mensaje)
    }

    private fun mejorTexto(resultados: Bundle?): String? =
        resultados?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.takeIf { it.isNotBlank() }

    override fun onPartialResults(parciales: Bundle?) {
        hayVida()
        if (activa) mejorTexto(parciales)?.let(oyente::alOir)
    }

    override fun onResults(resultados: Bundle?) {
        if (!activa) return
        val texto = mejorTexto(resultados)
        texto?.let(oyente::alOir)
        cambiar(false, if (texto != null) R.string.listo else R.string.error_no_entendi)
        texto?.let(oyente::alTerminar)
    }

    override fun onError(error: Int) = fallar(error)

    private fun fallar(error: Int) {
        if (!activa) return
        ultimoError = error
        val faltaIdioma = error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
            error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
        val soloSilencio = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        // Después de un fallo de verdad se empieza con uno nuevo, por si este quedó mal.
        if (!soloSilencio) {
            soltarReconocedor()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) revisarIdioma()
        }
        cambiar(
            false,
            when {
                faltaIdioma -> R.string.error_idioma
                soloSilencio -> R.string.error_no_entendi
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.error_permiso
                else -> R.string.error_general
            }
        )
    }

    override fun onReadyForSpeech(params: Bundle?) = hayVida()
    override fun onBeginningOfSpeech() = hayVida()
    override fun onRmsChanged(rmsdB: Float) = hayVida()
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = hayVida()
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    companion object {
        /** El reconocedor dejó de contestar. No es un código de Android. */
        const val ERROR_SIN_RESPUESTA = -1

        private var idioma = Locale.getDefault().let { if (it.language == "es") it.toLanguageTag() else "es-ES" }
        private var idiomaRevisado = false

        private const val SIN_SENAL_MS = 15_000L

        /** Si el celular puede reconocer la voz por sí mismo. */
        fun disponibleEn(contexto: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(contexto)
    }
}

package com.asistentevoz.app

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.asistentevoz.app.Multimedia.Resultado
import kotlin.math.abs

/** Ejecuta cada orden y cuenta qué pasó con [avisar]. */
class Ordenes(
    private val contexto: Context,
    private val enSegundoPlano: Boolean,
    private val avisar: (String) -> Unit,
) {
    private val multimedia = Multimedia(contexto)

    fun ejecutar(comando: Comando) {
        when (comando) {
            Comando.Pausar -> {
                // Tocar un Short cambia entre pausa y play, así que antes se mira cómo está.
                if (!multimedia.sonando || !tocarShort()) multimedia.pausar()
                avisar(R.string.hecho_pausa)
            }
            Comando.Reanudar -> {
                if (multimedia.sonando || !tocarShort()) multimedia.reanudar()
                avisar(R.string.hecho_play)
            }
            is Comando.CambiarVolumen -> avisarVolumen(multimedia.cambiarVolumen(comando.puntos))
            is Comando.PonerVolumen -> avisarVolumen(multimedia.ponerVolumen(comando.porcentaje))
            is Comando.Mover -> mover(comando.segundos)
            Comando.OmitirAnuncio -> omitirAnuncio()
            Comando.OmitirSiHayBoton -> omitirSiHayBoton()
            Comando.AbrirYoutubeMusic -> abrir(
                contexto.packageManager.getLaunchIntentForPackage(YOUTUBE_MUSIC), R.string.falta_youtube_music,
            )
            is Comando.AbrirApp -> {
                val app = Apps(contexto).buscar(comando.nombre)
                // En segundo plano calla si no la encuentra: pudo decirlo el propio video.
                if (app != null || !enSegundoPlano) abrir(app, R.string.app_no_encontrada)
            }
            Comando.Siguiente -> {
                if (!pasarShort(siguiente = true)) multimedia.siguiente()
                avisar(R.string.hecho_siguiente)
            }
            Comando.Anterior -> {
                if (!pasarShort(siguiente = false)) multimedia.anterior()
                avisar(R.string.hecho_anterior)
            }
            is Comando.Sonido -> {
                multimedia.ponerSonido(comando.encendido)
                avisar(if (comando.encendido) R.string.sonido_encendido else R.string.sonido_apagado)
            }
            Comando.MeGusta -> darMeGusta()
            is Comando.PonerVelocidad -> ponerVelocidad(comando.veces)
            is Comando.CambiarVelocidad -> ponerVelocidad(
                ((multimedia.velocidad ?: 1f) + if (comando.masRapido) 0.25f else -0.25f)
                    .coerceIn(Comando.VELOCIDAD_MINIMA, Comando.VELOCIDAD_MAXIMA)
            )
            is Comando.CambiarBrillo -> conBrillo { it.cambiar(comando.puntos) }
            is Comando.PonerBrillo -> conBrillo { it.poner(comando.porcentaje) }
            is Comando.Temporizador -> {
                Temporizador.poner(contexto, comando.segundos)
                avisar(contexto.getString(R.string.temporizador_puesto, tiempo(comando.segundos)))
            }
            Comando.CancelarTemporizador -> avisar(
                if (Temporizador.cancelar(contexto)) R.string.temporizador_cancelado else R.string.sin_temporizador
            )
            is Comando.SaltoAutomatico -> ponerSaltoAutomatico(comando.encendido)
            Comando.Apagar -> {
                ServicioVoz.parar(contexto)
                avisar(R.string.escucha_apagada)
            }
        }
    }

    /** Los Shorts no obedecen las teclas de pausa y play; hay que tocar la pantalla. */
    private fun tocarShort() = ServicioAnuncios.instancia?.tocarShort() == true

    private fun pasarShort(siguiente: Boolean) = ServicioAnuncios.instancia?.pasarShort(siguiente) == true

    private fun conBrillo(cambio: (Brillo) -> Int) {
        val brillo = Brillo(contexto)
        if (!brillo.permitido) return avisar(R.string.falta_permiso_brillo)
        avisar(contexto.getString(R.string.hecho_brillo, cambio(brillo)))
    }

    /** Muchas apps no dejan cambiar la velocidad desde fuera, así que se mira si hizo caso. */
    private fun ponerVelocidad(veces: Float) {
        val resultado = multimedia.pedirVelocidad(veces)
        if (resultado != Resultado.HECHO) return avisarFallo(resultado, R.string.no_se_puede_velocidad)
        Handler(Looper.getMainLooper()).postDelayed({
            val hizoCaso = multimedia.velocidad?.let { abs(it - veces) < 0.01f } == true
            if (hizoCaso) {
                avisar(contexto.getString(R.string.hecho_velocidad, veces.toString().removeSuffix(".0")))
            } else {
                avisar(R.string.no_se_puede_velocidad)
            }
        }, 800L)
    }

    private fun darMeGusta() {
        if (multimedia.darMeGusta()) return avisar(R.string.hecho_me_gusta)
        val servicio = ServicioAnuncios.instancia ?: return avisar(R.string.falta_permiso_anuncios)
        avisar(if (servicio.darMeGusta()) R.string.hecho_me_gusta else R.string.sin_me_gusta)
    }

    private fun tiempo(segundos: Int): String {
        val horas = segundos / 3600
        val minutos = segundos / 60 % 60
        return listOfNotNull(
            "$horas h".takeIf { horas > 0 },
            "$minutos min".takeIf { minutos > 0 },
            "${segundos % 60} s".takeIf { segundos % 60 > 0 },
        ).joinToString(" ")
    }

    private fun mover(segundos: Int) = when (val resultado = multimedia.mover(segundos)) {
        Resultado.HECHO -> avisar(
            contexto.getString(
                if (segundos > 0) R.string.hecho_adelantar else R.string.hecho_retroceder,
                abs(segundos),
            )
        )
        else -> avisarFallo(resultado, R.string.no_se_puede_mover)
    }

    private fun avisarFallo(resultado: Resultado, noSePuede: Int) = avisar(
        when (resultado) {
            Resultado.SIN_PERMISO -> R.string.falta_permiso_mover
            Resultado.NADA_SONANDO -> R.string.nada_sonando
            else -> noSePuede
        }
    )

    private fun omitirAnuncio() {
        val servicio = ServicioAnuncios.instancia ?: return avisar(R.string.falta_permiso_anuncios)
        avisar(R.string.buscando_omitir)
        servicio.omitirAnuncio { tocado ->
            avisar(if (tocado) R.string.hecho_omitir else R.string.sin_boton_omitir)
        }
    }

    /** En segundo plano calla si no hay botón: la palabra pudo decirla el propio video. */
    private fun omitirSiHayBoton() {
        val servicio = ServicioAnuncios.instancia
        when {
            servicio?.omitirSiHayBoton() == true -> avisar(R.string.hecho_omitir)
            enSegundoPlano -> Unit
            else -> avisar(if (servicio == null) R.string.falta_permiso_anuncios else R.string.sin_boton_omitir)
        }
    }

    private fun ponerSaltoAutomatico(encendido: Boolean) {
        Ajustes(contexto).omitirSolo = encendido
        val servicio = ServicioAnuncios.instancia
        servicio?.aplicarAjustes()
        avisar(
            when {
                !encendido -> R.string.salto_apagado
                servicio == null -> R.string.falta_permiso_anuncios
                else -> R.string.salto_encendido
            }
        )
    }

    private fun avisarVolumen(porcentaje: Int) = avisar(contexto.getString(R.string.hecho_volumen, porcentaje))

    private fun abrir(app: Intent?, siFalta: Int) {
        if (app == null) return avisar(siFalta)
        // En segundo plano, Android solo deja abrir otra app desde el servicio de accesibilidad.
        val desde = if (enSegundoPlano) ServicioAnuncios.instancia else contexto
        if (desde == null) return avisar(R.string.falta_permiso_abrir)
        desde.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        avisar(R.string.abriendo)
    }

    private fun avisar(mensaje: Int) = avisar(contexto.getString(mensaje))

    private companion object {
        const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
    }
}

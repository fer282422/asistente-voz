package com.asistentevoz.app

import android.content.Context
import android.content.Intent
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
            Comando.AbrirYoutubeMusic -> abrirYoutubeMusic()
            is Comando.SaltoAutomatico -> ponerSaltoAutomatico(comando.encendido)
            Comando.Apagar -> {
                ServicioVoz.parar(contexto)
                avisar(R.string.escucha_apagada)
            }
        }
    }

    /** Los Shorts no obedecen las teclas de pausa y play; hay que tocar la pantalla. */
    private fun tocarShort() = ServicioAnuncios.instancia?.tocarShort() == true

    private fun mover(segundos: Int) = when (multimedia.mover(segundos)) {
        Resultado.HECHO -> avisar(
            contexto.getString(
                if (segundos > 0) R.string.hecho_adelantar else R.string.hecho_retroceder,
                abs(segundos),
            )
        )
        Resultado.SIN_PERMISO -> avisar(R.string.falta_permiso_mover)
        Resultado.NADA_SONANDO -> avisar(R.string.nada_sonando)
        Resultado.NO_SE_PUEDE -> avisar(R.string.no_se_puede_mover)
    }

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

    private fun abrirYoutubeMusic() {
        val abrir = contexto.packageManager.getLaunchIntentForPackage(YOUTUBE_MUSIC)
            ?: return avisar(R.string.falta_youtube_music)
        // En segundo plano, Android solo deja abrir otra app desde el servicio de accesibilidad.
        val desde = if (enSegundoPlano) ServicioAnuncios.instancia else contexto
        if (desde == null) return avisar(R.string.falta_permiso_abrir)
        desde.startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        avisar(R.string.abriendo_youtube_music)
    }

    private fun avisar(mensaje: Int) = avisar(contexto.getString(mensaje))

    private companion object {
        const val YOUTUBE_MUSIC = "com.google.android.apps.youtube.music"
    }
}

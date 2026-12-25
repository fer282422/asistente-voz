package com.asistentevoz.app

import java.text.Normalizer

/** Órdenes que la app entiende. Cada una es una lista fija de formas de decirla. */
sealed interface Comando {
    data object Pausar : Comando
    data object Reanudar : Comando
    data object OmitirAnuncio : Comando

    /** Una palabra suelta, como "skip", que también puede haber dicho el video. */
    data object OmitirSiHayBoton : Comando
    data object AbrirYoutubeMusic : Comando
    data object Apagar : Comando

    /** Enciende o apaga que los anuncios se omitan sin pedirlo. */
    data class SaltoAutomatico(val encendido: Boolean) : Comando

    /** Puntos de 0 a 100 que se suman al volumen actual, o se restan si es negativo. */
    data class CambiarVolumen(val puntos: Int) : Comando

    /** Deja el volumen en ese porcentaje. */
    data class PonerVolumen(val porcentaje: Int) : Comando

    /** Adelanta si es positivo y retrocede si es negativo. */
    data class Mover(val segundos: Int) : Comando

    companion object {
        val EJEMPLOS = listOf(
            "pausa", "play", "sube el volumen", "baja el volumen", "adelanta", "retrocede",
            "adelanta 10 segundos", "retrocede 10 segundos", "salta el anuncio", "abre YouTube Music",
            "sube 10 por ciento", "baja 10 por ciento", "volumen al máximo", "volumen al mínimo",
            "skip", "salta", "omite", "apaga el asistente", "activa el salto automático",
            "desactiva el salto automático",
        )

        /** El volumen nunca baja de aquí por voz, para no quedarse en silencio. */
        const val VOLUMEN_MINIMO = 10
        private const val VOLUMEN_POR_DEFECTO = 12

        private const val SEGUNDOS_POR_DEFECTO = 10

        // Solo se mira el final de lo oído, por si el video habla sin parar.
        private const val PALABRAS = 10

        private val ANUNCIO = Regex(
            """\b(salta|saltar|saltate|omite|omitir|quita|quitar|skip|skipea|skipear|esquipea|esquipear) (el |los |la |este )?(anuncios?|publicidad)\b"""
        )
        private val ANUNCIO_SUELTO = Regex("""\b(salta|saltar|saltate|omite|omitir|skip|skipea|skipear|esquipea|esquipear)$""")
        private val SALTO_AUTOMATICO = Regex(
            """\b(?:(activa|activar|enciende|encender|prende|prender)|desactiva|desactivar|apaga|apagar) (?:el )?salto automatico\b"""
        )
        private val APAGAR = Regex(
            """\b(apaga|apagar|desactiva|desactivar) (el asistente|asistente|la escucha)\b"""
        )
        // El reconocedor a veces escribe "you tube" o "música" en lugar de "music".
        private val YOUTUBE_MUSIC = Regex(
            """\b(abre|abreme|abrir|abra) (el |la )?(app de |aplicacion de )?you ?tube (music|musica)\b"""
        )
        private val ADELANTAR = Regex("""\b(adelanta|adelantar|adelantalo|adelantale|avanza|avanzar)\b""")
        private val RETROCEDER = Regex("""\b(retrocede|retroceder|atrasa|atrasar|rebobina|rebobinar)\b""")
        // Estas palabras tienen otros usos, así que necesitan un tiempo detrás.
        private val ADELANTAR_CON_TIEMPO = Regex("""\b(salta|saltar|saltate)\b""")
        private val RETROCEDER_CON_TIEMPO = Regex("""\b(regresa|regresar|devuelve|devolver)\b""")
        // Grupos: 1 subir, 2 bajar, 3 "volumen", 4 el resto de la frase.
        private val VOLUMEN = Regex(
            """\b(?:(sube|subir|subele|subelo|aumenta|aumentar)|(baja|bajar|bajale|bajalo|disminuye|disminuir))\b""" +
                """(?: un poco)?( (?:el |al )?volumen\b)?(.*)"""
        )
        private val VOLUMEN_SIN_VERBO = Regex("""\bvolumen\b(.*)""")
        // Grupos: 1 "al" (dejarlo en ese nivel), 2 máximo o mínimo, 3 y 4 el número, 5 "por ciento".
        private val CANTIDAD = Regex(
            """^ (?:como )?(al |a |hasta el |hasta )?(?:en |un |el |como )*""" +
                """(?:(maximo|tope|minimo)\b|([a-z]+|\d{1,3})(?: y ([a-z]+))?( por ?ciento)?\b)"""
        )
        private val PAUSA = Regex("""\b(pausa|pausar|pausalo|pausala|deten|detener)\b""")
        private val PLAY = Regex("""\b(play|pley|reproduce|reproducir|reanuda|reanudar|continua|continuar)\b""")

        private val NUMEROS = mapOf(
            "un" to 1, "uno" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5,
            "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10, "once" to 11,
            "doce" to 12, "trece" to 13, "catorce" to 14, "quince" to 15, "dieciseis" to 16,
            "diecisiete" to 17, "dieciocho" to 18, "diecinueve" to 19, "veinte" to 20,
            "veintiun" to 21, "veintiuno" to 21, "veintidos" to 22, "veintitres" to 23,
            "veinticuatro" to 24, "veinticinco" to 25, "veintiseis" to 26, "veintisiete" to 27,
            "veintiocho" to 28, "veintinueve" to 29, "treinta" to 30, "cuarenta" to 40,
            "cincuenta" to 50, "sesenta" to 60, "setenta" to 70, "ochenta" to 80, "noventa" to 90,
            "cien" to 100, "ciento" to 100,
        )

        /** Devuelve la orden que hay en el texto, o null si no hay ninguna. */
        fun en(texto: String): Comando? {
            val oido = simplificar(texto)
            SALTO_AUTOMATICO.find(oido)?.let { return SaltoAutomatico(it.groupValues[1].isNotEmpty()) }
            return when {
                ANUNCIO in oido -> OmitirAnuncio
                YOUTUBE_MUSIC in oido -> AbrirYoutubeMusic
                APAGAR in oido -> Apagar
                else -> volumen(oido) ?: mover(oido) ?: when {
                    ANUNCIO_SUELTO in oido -> OmitirSiHayBoton
                    PAUSA in oido -> Pausar
                    PLAY in oido -> Reanudar
                    else -> null
                }
            }
        }

        /**
         * Cuánto esperar antes de obedecer algo que todavía se está oyendo.
         * Solo hace falta si le puede faltar el final: "adelanta... 10 segundos",
         * "sube el volumen... 20 por ciento" o "salta... el anuncio".
         */
        fun espera(comando: Comando, texto: String): Long {
            val ultima = simplificar(texto).substringAfterLast(" ")
            return when (comando) {
                is Mover -> when {
                    ultima.startsWith("segundo") -> 0L
                    ultima.startsWith("minuto") -> 700L // puede seguir "y medio"
                    else -> 1500L
                }
                is CambiarVolumen, is PonerVolumen ->
                    if (ultima.endsWith("ciento") || ultima in EXTREMOS) 0L else 700L
                OmitirSiHayBoton -> if (ultima.startsWith("salta")) 1000L else 500L
                else -> 0L
            }
        }

        private val EXTREMOS = setOf("maximo", "tope", "minimo")

        private fun volumen(oido: String): Comando? {
            val conVerbo = VOLUMEN.find(oido)
            if (conVerbo == null) {
                val resto = VOLUMEN_SIN_VERBO.find(oido)?.groupValues?.get(1) ?: return null
                return cantidad(resto, exigirPorCiento = true)?.let { PonerVolumen(it.first) }
            }
            val (subir, _, volumen, resto) = conVerbo.destructured
            // Sin la palabra "volumen" hace falta el "por ciento": "sube 10 escalones" no es una orden.
            val (puntos, fijo) = cantidad(resto, exigirPorCiento = volumen.isEmpty())
                ?: return if (volumen.isEmpty()) null else CambiarVolumen(conSigno(VOLUMEN_POR_DEFECTO, subir))
            return if (fijo) PonerVolumen(puntos) else CambiarVolumen(conSigno(puntos, subir))
        }

        private fun conSigno(puntos: Int, subir: String) = if (subir.isEmpty()) -puntos else puntos

        /** El porcentaje dicho, y si es el nivel final ("al 50") o lo que hay que mover ("50"). */
        private fun cantidad(resto: String, exigirPorCiento: Boolean): Pair<Int, Boolean>? {
            val (al, extremo, numero, unidades, porCiento) = CANTIDAD.find(resto)?.destructured ?: return null
            if (extremo.isNotEmpty()) return (if (extremo == "minimo") VOLUMEN_MINIMO else 100) to true
            if (exigirPorCiento && porCiento.isEmpty()) return null
            val valor = (numero.toIntOrNull() ?: NUMEROS[numero] ?: return null) + (NUMEROS[unidades] ?: 0)
            return if (valor == 0 && al.isEmpty()) null else valor.coerceAtMost(100) to al.isNotEmpty()
        }

        private operator fun String.contains(frase: Regex) = frase.containsMatchIn(this)

        private fun mover(oido: String): Mover? {
            ADELANTAR.find(oido)?.let { return Mover(segundos(oido, it) ?: SEGUNDOS_POR_DEFECTO) }
            RETROCEDER.find(oido)?.let { return Mover(-(segundos(oido, it) ?: SEGUNDOS_POR_DEFECTO)) }
            ADELANTAR_CON_TIEMPO.find(oido)?.let { v -> segundos(oido, v)?.let { return Mover(it) } }
            RETROCEDER_CON_TIEMPO.find(oido)?.let { v -> segundos(oido, v)?.let { return Mover(-it) } }
            return null
        }

        /** Lee "10 segundos", "un minuto y medio", "treinta y cinco"... detrás del verbo. */
        private fun segundos(oido: String, verbo: MatchResult): Int? {
            var total = 0
            var numero = 0
            var huboMinuto = false
            for (palabra in oido.substring(verbo.range.last + 1).trim().split(" ")) {
                val valor = palabra.toIntOrNull() ?: NUMEROS[palabra]
                when {
                    valor != null -> numero = (numero + valor).coerceAtMost(MAXIMO)
                    palabra == "medio" || palabra == "media" -> if (huboMinuto) total += 30 else numero = -1
                    palabra.startsWith("minuto") || palabra == "min" -> {
                        total += if (numero == -1) 30 else numero * 60
                        numero = 0
                        huboMinuto = true
                    }
                    palabra.startsWith("segundo") || palabra == "seg" || palabra == "s" -> {
                        total += numero.coerceAtLeast(0)
                        numero = 0
                    }
                }
            }
            return (total + numero.coerceAtLeast(0)).takeIf { it > 0 }
        }

        private const val MAXIMO = 36_000

        /** Minúsculas, sin tildes ni signos y con un solo espacio entre palabras. */
        private fun simplificar(texto: String): String =
            Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD)
                .replace(Regex("""\p{Mn}+"""), "")
                .replace("%", " por ciento ")
                .replace(Regex("""[^a-z0-9]+"""), " ")
                .replace(Regex("""(\d)([a-z])"""), "$1 $2")
                .trim()
                .split(" ")
                .takeLast(PALABRAS)
                .joinToString(" ")
    }
}

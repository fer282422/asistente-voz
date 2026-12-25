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

    /** [nombre] es lo que se dijo; puede no ser ninguna app. */
    data class AbrirApp(val nombre: String) : Comando
    data object Siguiente : Comando
    data object Anterior : Comando
    data object MeGusta : Comando
    data class Sonido(val encendido: Boolean) : Comando

    /** 1 es la velocidad normal. */
    data class PonerVelocidad(val veces: Float) : Comando
    data class CambiarVelocidad(val masRapido: Boolean) : Comando

    /** Pausa lo que suene cuando pase ese tiempo. */
    data class Temporizador(val segundos: Int) : Comando
    data object CancelarTemporizador : Comando
    data object Apagar : Comando

    /** Enciende o apaga que los anuncios se omitan sin pedirlo. */
    data class SaltoAutomatico(val encendido: Boolean) : Comando

    /** Puntos de 0 a 100 que se suman al volumen actual, o se restan si es negativo. */
    data class CambiarVolumen(val puntos: Int) : Comando

    /** Deja el volumen en ese porcentaje. */
    data class PonerVolumen(val porcentaje: Int) : Comando

    /** Igual que [CambiarVolumen], con el brillo de la pantalla. */
    data class CambiarBrillo(val puntos: Int) : Comando
    data class PonerBrillo(val porcentaje: Int) : Comando

    /** Adelanta si es positivo y retrocede si es negativo. */
    data class Mover(val segundos: Int) : Comando

    companion object {
        val EJEMPLOS = listOf(
            "pausa", "play", "sube el volumen", "baja el volumen", "adelanta", "retrocede",
            "adelanta 10 segundos", "retrocede 10 segundos", "salta el anuncio", "abre YouTube Music",
            "sube 10 por ciento", "baja 10 por ciento", "volumen al máximo", "volumen al mínimo",
            "skip", "salta", "omite", "apaga el asistente", "apaga Aura María", "activa el salto automático",
            "desactiva el salto automático", "siguiente canción", "canción anterior", "siguiente video",
            "silencia", "activa el sonido", "sube el brillo", "baja el brillo", "velocidad normal", "velocidad 1.5",
            "más rápido", "más lento", "temporizador de 30 minutos", "cancela el temporizador", "pon me gusta",
            "abre WhatsApp", "abre Spotify",
        )

        /** El volumen y el brillo no bajan de aquí por voz, para no quedarse sin oír o sin ver. */
        const val MINIMO = 10
        private const val VOLUMEN_POR_DEFECTO = 12
        private const val BRILLO_POR_DEFECTO = 20
        private const val TEMPORIZADOR_POR_DEFECTO = 30 * 60
        private const val TEMPORIZADOR_MAXIMO = 12 * 60 * 60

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
            """\b(apaga|apagar|desactiva|desactivar) (el asistente|asistente|la escucha|l?aura( maria)?)\b"""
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
        private val CANCELAR_TEMPORIZADOR = Regex("""\b(cancela|cancelar|quita|quitar|apaga|apagar) (el )?temporizador\b""")
        private val TEMPORIZADOR = Regex("""\btemporizador\b""")
        private val APAGAR_EN = Regex("""\b(apaga|apagar|para|parar|quita|quitar) (todo|la musica|el video) (en|dentro de)\b""")
        private val SIN_SONIDO = Regex("""\b(silencia|silenciar|silencialo|mute|mutea|mutear|quita(r)? el sonido)\b""")
        private val CON_SONIDO = Regex(
            """\b(quita(r)? el silencio|(activa|activar|pon|poner|devuelve|devolver) el sonido|desmutea|desmutear|unmute)\b"""
        )
        // Sin "dale like" ni "dale me gusta": los videos lo dicen a cada rato.
        private val ME_GUSTA = Regex("""\b(pon|ponle|ponlo) (un )?(me gusta|like)\b""")

        private const val PISTA = "(?:cancion|video|tema|pista|short)"
        private const val PASAR = "(?:pon|ponme|pasa|salta|cambia|regresa|vuelve)(?: a)? (?:la |el |al )?"
        // Grupo 1: la palabra de delante. "En el siguiente video..." es algo que dicen los videos.
        private val SIGUIENTE = Regex("""(?:^|\b(\w+) )siguiente $PISTA\b""")
        private val ANTERIOR = Regex("""(?:^|\b(\w+) )(?:$PISTA anterior|anterior $PISTA)\b""")
        private val PASAR_SIGUIENTE = Regex("""\b${PASAR}siguiente\b|\bcambia de $PISTA\b|^siguiente$""")
        private val PASAR_ANTERIOR = Regex("""\b$PASAR(?:$PISTA )?anterior\b|^anterior$""")
        private val ARTICULOS = setOf("el", "la", "del", "al", "un", "una", "este", "esta", "mi", "tu", "su")

        // Grupos: 1 una palabra, 2 las unidades, 3 los decimales. "1.5" llega como "1 5".
        private val VELOCIDAD = Regex(
            """\bvelocidad (?:a |al |en |de |por |x )*(?:(normal|doble|media)|(\d|cero|uno|una|dos)""" +
                """(?:(?: punto| coma| y)? (\d{1,2}|cinco|veinticinco|cincuenta|setenta y cinco|medio|media))?)\b"""
        )
        private val DOBLE_VELOCIDAD = Regex("""\bdoble velocidad\b""")
        private val MAS_RAPIDO = Regex("""\b(sube|aumenta) la velocidad\b|\b(pon|ponlo) mas rapido\b|^mas rapido$""")
        private val MAS_LENTO = Regex("""\b(baja|disminuye) la velocidad\b|\b(pon|ponlo) mas (lento|despacio)\b|^mas (lento|despacio)$""")

        private val ABRIR = Regex(
            """\b(?:abre|abreme|abrir|abra) (?:(?:el|la) )?(?:(?:app|aplicacion) (?:de )?)?(\w+(?: \w+){0,3})$"""
        )
        // Grupos: 1 subir, 2 bajar, 3 "volumen" o "brillo", 4 el resto de la frase.
        private val NIVEL = Regex(
            """\b(?:(sube|subir|subele|subelo|aumenta|aumentar)|(baja|bajar|bajale|bajalo|disminuye|disminuir))\b""" +
                """(?: un poco)?( (?:el |al )?(?:volumen|brillo)\b)?(.*)"""
        )
        private val BRILLO = Regex("""\bbrillo\b""")
        private val NIVEL_SIN_VERBO = Regex("""\b(?:volumen|brillo)\b(.*)""")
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
                CANCELAR_TEMPORIZADOR in oido -> CancelarTemporizador
                CON_SONIDO in oido -> Sonido(true)
                SIN_SONIDO in oido -> Sonido(false)
                ME_GUSTA in oido -> MeGusta
                PASAR_SIGUIENTE in oido || sinArticulo(SIGUIENTE, oido) -> Siguiente
                PASAR_ANTERIOR in oido || sinArticulo(ANTERIOR, oido) -> Anterior
                else -> temporizador(oido) ?: velocidad(oido) ?: nivel(oido) ?: mover(oido) ?: when {
                    ANUNCIO_SUELTO in oido -> OmitirSiHayBoton
                    PAUSA in oido -> Pausar
                    ABRIR in oido -> AbrirApp(ABRIR.find(oido)!!.groupValues[1])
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
                is Temporizador -> if (ultima.startsWith("minuto") || ultima.startsWith("hora")) 700L else 1500L
                is PonerVelocidad -> if (ultima in VELOCIDADES) 0L else 900L
                is AbrirApp -> 900L // el nombre puede tener más palabras
                Siguiente, Anterior -> if (" " in simplificar(texto)) 0L else 1000L
                is CambiarVolumen, is PonerVolumen, is CambiarBrillo, is PonerBrillo ->
                    if (ultima.endsWith("ciento") || ultima in EXTREMOS) 0L else 700L
                OmitirSiHayBoton -> if (ultima.startsWith("salta")) 1000L else 500L
                else -> 0L
            }
        }

        private val EXTREMOS = setOf("maximo", "tope", "minimo")

        private val VELOCIDADES = setOf("normal", "doble", "velocidad")

        private fun sinArticulo(frase: Regex, oido: String) =
            frase.findAll(oido).any { it.groupValues[1] !in ARTICULOS }

        private fun temporizador(oido: String): Comando? {
            val conNombre = TEMPORIZADOR.find(oido)
            val frase = conNombre ?: APAGAR_EN.find(oido) ?: return null
            val dicho = segundos(oido, frase)
                ?: return if (conNombre != null) Temporizador(TEMPORIZADOR_POR_DEFECTO) else null
            // "Temporizador de 30" son minutos.
            val conUnidad = UNIDAD.containsMatchIn(oido.substring(frase.range.last + 1))
            return Temporizador((if (conUnidad) dicho else dicho * 60).coerceAtMost(TEMPORIZADOR_MAXIMO))
        }

        private val UNIDAD = Regex("""\b(segundos?|minutos?|min|horas?)\b""")

        private fun velocidad(oido: String): Comando? {
            if (MAS_RAPIDO in oido) return CambiarVelocidad(masRapido = true)
            if (MAS_LENTO in oido) return CambiarVelocidad(masRapido = false)
            if (DOBLE_VELOCIDAD in oido) return PonerVelocidad(2f)
            val (palabra, unidades, decimales) = VELOCIDAD.find(oido)?.destructured ?: return null
            val veces = when (palabra) {
                "normal" -> 1f
                "doble" -> 2f
                "media" -> 0.5f
                else -> {
                    val decimal = when (decimales) {
                        "" -> "0"
                        "medio", "media", "cinco" -> "5"
                        "veinticinco" -> "25"
                        "cincuenta" -> "50"
                        "setenta y cinco" -> "75"
                        else -> decimales
                    }
                    val entero = unidades.toIntOrNull() ?: NUMEROS[unidades] ?: 0
                    "$entero.$decimal".toFloat()
                }
            }
            return if (veces in VELOCIDAD_MINIMA..VELOCIDAD_MAXIMA) PonerVelocidad(veces) else null
        }

        const val VELOCIDAD_MINIMA = 0.25f
        const val VELOCIDAD_MAXIMA = 2f

        /** Volumen o brillo: se dicen igual y solo cambia el nombre. Sin nombre, es el volumen. */
        private fun nivel(oido: String): Comando? {
            val brillo = BRILLO in oido
            fun poner(valor: Int) = if (brillo) PonerBrillo(valor) else PonerVolumen(valor)
            fun cambiar(puntos: Int) = if (brillo) CambiarBrillo(puntos) else CambiarVolumen(puntos)

            val conVerbo = NIVEL.find(oido)
            if (conVerbo == null) {
                val resto = NIVEL_SIN_VERBO.find(oido)?.groupValues?.get(1) ?: return null
                return cantidad(resto, exigirPorCiento = true)?.let { poner(it.first) }
            }
            val (subir, _, nombre, resto) = conVerbo.destructured
            // Sin la palabra "volumen" o "brillo" hace falta el "por ciento": "sube 10 escalones" no es una orden.
            val (puntos, fijo) = cantidad(resto, exigirPorCiento = nombre.isEmpty())
                ?: return if (nombre.isEmpty()) null
                else cambiar(conSigno(if (brillo) BRILLO_POR_DEFECTO else VOLUMEN_POR_DEFECTO, subir))
            return if (fijo) poner(puntos) else cambiar(conSigno(puntos, subir))
        }

        private fun conSigno(puntos: Int, subir: String) = if (subir.isEmpty()) -puntos else puntos

        /** El porcentaje dicho, y si es el nivel final ("al 50") o lo que hay que mover ("50"). */
        private fun cantidad(resto: String, exigirPorCiento: Boolean): Pair<Int, Boolean>? {
            val (al, extremo, numero, unidades, porCiento) = CANTIDAD.find(resto)?.destructured ?: return null
            if (extremo.isNotEmpty()) return (if (extremo == "minimo") MINIMO else 100) to true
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
            var mitad = 0 // lo que vale "y medio" o "y media" según la unidad de antes
            for (palabra in oido.substring(verbo.range.last + 1).trim().split(" ")) {
                val valor = palabra.toIntOrNull() ?: NUMEROS[palabra]
                when {
                    valor != null -> numero = (numero + valor).coerceAtMost(MAXIMO)
                    palabra == "medio" || palabra == "media" -> if (mitad > 0) total += mitad else numero = -1
                    palabra.startsWith("hora") -> {
                        total += if (numero == -1) 1800 else numero.coerceAtMost(24) * 3600
                        numero = 0
                        mitad = 1800
                    }
                    palabra.startsWith("minuto") || palabra == "min" -> {
                        total += if (numero == -1) 30 else numero * 60
                        numero = 0
                        mitad = 30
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
        internal fun simplificar(texto: String): String =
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

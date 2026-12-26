package com.asistentevoz.app

import com.asistentevoz.app.Comando.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComandoTest {

    private fun comprobar(vararg casos: Pair<String, Comando?>) =
        casos.forEach { (frase, esperado) -> assertEquals(frase, esperado, Comando.en(frase)) }

    @Test
    fun `reconoce las ordenes simples`() = comprobar(
        "pausa" to Pausar,
        "¡Pausa el video!" to Pausar,
        "Play" to Reanudar,
        "continúa" to Reanudar,
        "sube el volumen" to CambiarVolumen(12),
        "súbele al volumen" to CambiarVolumen(12),
        "baja un poco el volumen" to CambiarVolumen(-12),
        "salta el anuncio" to OmitirAnuncio,
        "esquipea los anuncios" to OmitirAnuncio,
        "abre YouTube Music" to AbrirYoutubeMusic,
        "¿puedes abrir You Tube Música?" to AbrirYoutubeMusic,
    )

    @Test
    fun `entiende cantidades de volumen`() = comprobar(
        "sube 10%" to CambiarVolumen(10),
        "sube 5 %" to CambiarVolumen(5),
        "sube un diez por ciento" to CambiarVolumen(10),
        "súbelo treinta y cinco por ciento" to CambiarVolumen(35),
        "sube 10% el volumen" to CambiarVolumen(10),
        "sube el volumen 20" to CambiarVolumen(20),
        "sube el volumen un poco" to CambiarVolumen(12),
        "baja cinco porciento" to CambiarVolumen(-5),
        "baja el volumen un 15%" to CambiarVolumen(-15),
        "sube el volumen al 50%" to PonerVolumen(50),
        "pon el volumen al cuarenta por ciento" to PonerVolumen(40),
        "sube al máximo" to PonerVolumen(100),
        "volumen al máximo" to PonerVolumen(100),
        "sube el volumen al cien por ciento" to PonerVolumen(100),
        "baja al mínimo" to PonerVolumen(10),
        "volumen mínimo" to PonerVolumen(10),
    )

    @Test
    fun `una palabra suelta omite el anuncio`() = comprobar(
        "skip" to OmitirSiHayBoton,
        "Salta" to OmitirSiHayBoton,
        "omite" to OmitirSiHayBoton,
        "omitir" to OmitirSiHayBoton,
        "compra ya en tu tienda salta" to OmitirSiHayBoton,
        "salta 10 segundos" to Mover(10),
        "omite este paso" to null,
    )

    @Test
    fun `cambia de cancion o de video`() = comprobar(
        "siguiente" to Siguiente,
        "siguiente canción" to Siguiente,
        "pon la siguiente canción" to Siguiente,
        "pasa al siguiente" to Siguiente,
        "canción anterior" to Anterior,
        "pon el video anterior" to Anterior,
        "regresa a la anterior" to Anterior,
    )

    @Test
    fun `sonido y me gusta`() = comprobar(
        "silencia" to Sonido(false),
        "quita el sonido" to Sonido(false),
        "quita el silencio" to Sonido(true),
        "activa el sonido" to Sonido(true),
        "pon me gusta" to MeGusta,
        "ponle like" to MeGusta,
    )

    @Test
    fun `entiende el brillo`() = comprobar(
        "sube el brillo" to CambiarBrillo(20),
        "baja el brillo un 10%" to CambiarBrillo(-10),
        "sube 15% el brillo" to CambiarBrillo(15),
        "brillo al 50%" to PonerBrillo(50),
        "brillo al máximo" to PonerBrillo(100),
        "baja el brillo al mínimo" to PonerBrillo(10),
    )

    @Test
    fun `entiende la velocidad`() = comprobar(
        "velocidad 1.5" to PonerVelocidad(1.5f),
        "velocidad 1,25" to PonerVelocidad(1.25f),
        "velocidad uno punto cinco" to PonerVelocidad(1.5f),
        "velocidad uno y medio" to PonerVelocidad(1.5f),
        "pon la velocidad a 2" to PonerVelocidad(2f),
        "velocidad normal" to PonerVelocidad(1f),
        "reproduce a doble velocidad" to PonerVelocidad(2f),
        "velocidad 9" to null,
        "más rápido" to CambiarVelocidad(true),
        "baja la velocidad" to CambiarVelocidad(false),
    )

    @Test
    fun `entiende el temporizador`() = comprobar(
        "temporizador de 30 minutos" to Temporizador(1800),
        "pon un temporizador de una hora y media" to Temporizador(5400),
        "temporizador de media hora" to Temporizador(1800),
        "temporizador 20" to Temporizador(1200),
        "temporizador" to Temporizador(1800),
        "apaga la música en 45 minutos" to Temporizador(2700),
        "cancela el temporizador" to CancelarTemporizador,
    )

    @Test
    fun `abre otras apps`() {
        comprobar(
            "abre WhatsApp" to AbrirApp("whatsapp"),
            "abre la aplicación de Spotify" to AbrirApp("spotify"),
            "abre Play Store" to AbrirApp("play store"),
            "abre YouTube" to AbrirApp("youtube"),
            "abre la puerta y pausa" to Pausar,
        )
        val apps = listOf("WhatsApp Business", "WhatsApp", "Google Chrome", "YouTube", "YT Music", "Play Store")
        fun elegida(dicho: String) = Apps.elegir(dicho, apps)?.let(apps::get)
        assertEquals("WhatsApp", elegida("what's app"))
        assertEquals("WhatsApp Business", elegida("whatsapp business"))
        assertEquals("YouTube", elegida("youtube por favor"))
        assertEquals("Google Chrome", elegida("chrome"))
        assertEquals("Play Store", elegida("play store"))
        assertEquals(null, elegida("puerta"))
    }

    @Test
    fun `solo toca el me gusta del video`() {
        listOf("Me gusta", "Me gusta este video junto con otras 12 mil personas", "like this video along with 3 others")
            .forEach { assertTrue(it, ServicioAnuncios.esMeGusta(it)) }
        listOf("No me gusta este video", "Me gusta este comentario junto con 5 personas", "Dislike this video", null)
            .forEach { assertFalse("$it", ServicioAnuncios.esMeGusta(it)) }
    }

    @Test
    fun `apaga la escucha`() = comprobar(
        "apaga el asistente" to Apagar,
        "desactiva la escucha" to Apagar,
        "apaga Aura María" to Apagar,
        "apaga Laura María" to Apagar,
        "activa el salto automático" to SaltoAutomatico(true),
        "apaga el salto automático" to SaltoAutomatico(false),
    )

    @Test
    fun `entiende cuanto hay que mover`() = comprobar(
        "adelanta 10 segundos" to Mover(10),
        "adelanta cinco segundos" to Mover(5),
        "adelántalo 30s" to Mover(30),
        "avanza treinta y cinco segundos" to Mover(35),
        "adelanta un minuto" to Mover(60),
        "adelanta un minuto y medio" to Mover(90),
        "adelanta medio minuto" to Mover(30),
        "adelanta 1 minuto y 20 segundos" to Mover(80),
        "salta 15 segundos" to Mover(15),
        "retrocede veinte segundos" to Mover(-20),
        "regresa 5 segundos" to Mover(-5),
        "adelanta" to Mover(10),
        "retrocede" to Mover(-10),
    )

    @Test
    fun `no confunde otras frases con una orden`() = comprobar(
        "" to null,
        "hola, ¿se escucha?" to null,
        "en el siguiente video les cuento" to null,
        "como vimos en el video anterior" to null,
        "denle like y me gusta" to null,
        "la velocidad de la luz" to null,
        "silencio por favor" to null,
        "el brillo de sus ojos" to null,
        "me gusta YouTube Music" to null,
        "salta la cuerda" to null,
        "sube a casa" to null,
        "sube 10 escalones" to null,
        "sube el telón" to null,
        "apaga la luz" to null,
        "apaga" to null,
        "regresa a casa" to null,
        "este video es para ustedes" to null,
        "el volumen de ventas sube" to null,
    )

    @Test
    fun `solo espera cuando a la orden le puede faltar el tiempo`() {
        fun espera(frase: String) = Comando.espera(Comando.en(frase)!!, frase)
        listOf(
            "pausa", "play", "salta el anuncio", "adelanta 10 segundos", "sube 10%", "volumen al máximo", "apaga el asistente",
        )
            .forEach { assertEquals(it, 0L, espera(it)) }
        assertEquals(1500L, espera("adelanta"))
        assertEquals(1500L, espera("adelanta diez"))
        assertEquals(700L, espera("adelanta un minuto"))
        assertEquals(700L, espera("sube el volumen"))
        assertEquals(1000L, espera("salta"))
        assertEquals(500L, espera("skip"))
    }

    @Test
    fun `las frases de ejemplo son ordenes validas`() {
        val ejemplos = listOf(
            "pausa", "play", "sube el volumen", "baja el volumen", "adelanta", "retrocede",
            "adelanta 10 segundos", "retrocede 10 segundos", "salta el anuncio", "abre YouTube Music",
            "sube 10 por ciento", "baja 10 por ciento", "volumen al máximo", "volumen al mínimo",
            "skip", "salta", "omite", "apaga el asistente", "apaga Aura María", "activa el salto automático",
            "desactiva el salto automático", "siguiente canción", "canción anterior", "siguiente video",
            "silencia", "activa el sonido", "sube el brillo", "baja el brillo", "velocidad normal", "velocidad 1.5",
            "más rápido", "más lento", "temporizador de 30 minutos", "cancela el temporizador", "pon me gusta",
            "abre WhatsApp", "abre Spotify",
        )
        ejemplos.forEach { assertTrue(it, Comando.en(it) != null) }
    }

    @Test
    fun `solo mira el final de lo oido`() = comprobar(
        "pausa uno dos tres cuatro cinco seis siete ocho nueve diez" to null,
        "uno dos tres cuatro cinco seis siete ocho nueve diez pausa" to Pausar,
    )

    @Test
    fun `solo toca el boton de omitir anuncios`() {
        listOf("Omitir", "Omitir anuncio", "Omitir anuncios", "Saltar anuncio", "Skip", "Skip ads", "Skip Ad ▶")
            .forEach { assertTrue(it, ServicioAnuncios.esBotonOmitir(it)) }
        listOf("Omitir navegación", "Saltar la cuerda en casa", "Skip Bayless", "", null)
            .forEach { assertFalse("$it", ServicioAnuncios.esBotonOmitir(it)) }
    }

    @Test
    fun `distingue cuando el boton habla de un anuncio`() {
        listOf("Omitir anuncio", "Omitir anuncios", "Skip ad", "Skip Ads").forEach { assertTrue(it, ServicioAnuncios.mencionaAnuncio(it)) }
        listOf("Omitir", "Skip", "Saltar", "Skip adventure", null).forEach { assertFalse("$it", ServicioAnuncios.mencionaAnuncio(it)) }
    }
}

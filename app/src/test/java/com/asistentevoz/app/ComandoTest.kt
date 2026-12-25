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
    fun `apaga la escucha`() = comprobar(
        "apaga el asistente" to Apagar,
        "desactiva la escucha" to Apagar,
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
        "abre YouTube" to null,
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
    fun `los ejemplos para el reconocedor son ordenes validas`() =
        Comando.EJEMPLOS.forEach { assertTrue(it, Comando.en(it) != null) }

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

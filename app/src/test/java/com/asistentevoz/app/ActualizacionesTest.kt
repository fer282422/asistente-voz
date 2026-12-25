package com.asistentevoz.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActualizacionesTest {

    @Test
    fun `lee el numero de la version publicada`() {
        assertEquals(12, Actualizaciones.numero("v12"))
        listOf("", "12", "v", "v1.2", "beta", "v3-prueba").forEach { assertNull(it, Actualizaciones.numero(it)) }
    }
}

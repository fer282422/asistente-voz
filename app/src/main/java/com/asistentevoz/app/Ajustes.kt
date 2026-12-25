package com.asistentevoz.app

import android.content.Context

/** Lo que la persona elige en la app, guardado solo en el celular. */
class Ajustes(contexto: Context) {

    private val datos = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    /** Tocar "Omitir" en cuanto salga, sin que haya que pedirlo. */
    var omitirSolo: Boolean
        get() = datos.getBoolean(OMITIR_SOLO, true)
        set(valor) = datos.edit().putBoolean(OMITIR_SOLO, valor).apply()

    private companion object {
        const val OMITIR_SOLO = "omitir_solo"
    }
}

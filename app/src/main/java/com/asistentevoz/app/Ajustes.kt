package com.asistentevoz.app

import android.content.Context

/** Lo que la persona elige en la app, guardado solo en el celular. */
class Ajustes(contexto: Context) {

    private val datos = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    /** Tocar "Omitir" en cuanto salga, sin que haya que pedirlo. */
    var omitirSolo: Boolean
        get() = datos.getBoolean(OMITIR_SOLO, true)
        set(valor) = datos.edit().putBoolean(OMITIR_SOLO, valor).apply()

    /** Si la persona dejó encendida la escucha; Android la corta al actualizar o si la app falla. */
    var escuchaEncendida: Boolean
        get() = datos.getBoolean(ESCUCHA_ENCENDIDA, false)
        set(valor) = datos.edit().putBoolean(ESCUCHA_ENCENDIDA, valor).apply()

    /** Si el botón está en el panel superior. Android avisa al ponerlo y al quitarlo. */
    var botonEnPanel: Boolean
        get() = datos.getBoolean(BOTON_EN_PANEL, false)
        set(valor) = datos.edit().putBoolean(BOTON_EN_PANEL, valor).apply()

    private companion object {
        const val OMITIR_SOLO = "omitir_solo"
        const val ESCUCHA_ENCENDIDA = "escucha_encendida"
        const val BOTON_EN_PANEL = "boton_en_panel"
    }
}

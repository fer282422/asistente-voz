package com.asistentevoz.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.provider.Settings
import kotlin.math.roundToInt

/** Cambia el brillo de la pantalla. Necesita el permiso "modificar ajustes del sistema". */
class Brillo(private val contexto: Context) {

    val permitido get() = Settings.System.canWrite(contexto)

    /** Devuelve el brillo que queda, en porcentaje. */
    fun cambiar(puntos: Int): Int {
        val actual = Settings.System.getInt(contexto.contentResolver, Settings.System.SCREEN_BRIGHTNESS, MAXIMO / 2)
        return poner((actual * 100f / MAXIMO).roundToInt() + puntos)
    }

    /** Devuelve el brillo que queda, en porcentaje. */
    fun poner(porcentaje: Int): Int {
        val final = porcentaje.coerceIn(Comando.MINIMO, 100)
        val ajustes = contexto.contentResolver
        // Con el brillo automático, el celular lo volvería a cambiar enseguida.
        Settings.System.putInt(
            ajustes, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        Settings.System.putInt(ajustes, Settings.System.SCREEN_BRIGHTNESS, (MAXIMO * final / 100f).roundToInt())
        return final
    }

    private companion object {
        /** Casi siempre 255, pero algunos fabricantes usan otra escala. */
        @SuppressLint("DiscouragedApi")
        val MAXIMO: Int = Resources.getSystem().run {
            val id = getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
            if (id != 0) getInteger(id) else 255
        }
    }
}

package com.asistentevoz.app

import android.content.Context
import android.content.Intent

/** Encuentra una app instalada por el nombre que se dijo. */
class Apps(private val contexto: Context) {

    /** Lo que abre la app, o null si no hay ninguna con ese nombre. */
    fun buscar(nombre: String): Intent? {
        val conIcono = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val paquetes = contexto.packageManager
        val apps = paquetes.queryIntentActivities(conIcono, 0)
        val elegida = elegir(nombre, apps.map { it.loadLabel(paquetes).toString() }) ?: return null
        return paquetes.getLaunchIntentForPackage(apps[elegida].activityInfo.packageName)
    }

    companion object {
        /**
         * Posición de la app que mejor encaja. Primero el nombre exacto, sin contar espacios
         * ("what's app" es "WhatsApp") ni lo que se oiga detrás; si no, una app que lo contenga
         * ("chrome" es "Google Chrome").
         */
        internal fun elegir(dicho: String, nombres: List<String>): Int? {
            val palabras = Comando.simplificar(dicho).split(" ")
            val simples = nombres.map(Comando::simplificar)
            for (cuantas in palabras.size downTo 1) {
                val junto = palabras.take(cuantas).joinToString("")
                val exacta = simples.indexOfFirst { it.isNotEmpty() && it.replace(" ", "") == junto }
                if (exacta >= 0) return exacta
            }
            val completo = palabras.joinToString(" ")
            if (completo.length < 4) return null
            return simples.indices.filter { " $completo " in " ${simples[it]} " }.minByOrNull { simples[it].length }
        }
    }
}

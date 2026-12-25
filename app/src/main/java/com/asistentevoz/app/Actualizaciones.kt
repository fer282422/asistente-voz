package com.asistentevoz.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Busca versiones nuevas en GitHub y las instala.
 *
 * Solo descarga: no envía la voz ni ningún dato de la persona. Android rechaza
 * cualquier versión que no esté firmada con la misma llave que la instalada.
 * Todo lo que usa la red tarda, así que se llama fuera del hilo principal.
 */
class Actualizaciones(private val contexto: Context) {

    /** Número de la última versión publicada, o null si ya se tiene. */
    @Throws(IOException::class)
    fun buscar(): Int? {
        val conexion = abrir("https://api.github.com/repos/$REPOSITORIO/releases/latest")
        try {
            // Todavía no se ha publicado ninguna versión.
            if (conexion.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            val respuesta = conexion.inputStream.bufferedReader().use { it.readText() }
            return numero(JSONObject(respuesta).optString("tag_name"))?.takeIf { it > BuildConfig.VERSION_CODE }
        } catch (fallo: JSONException) {
            throw IOException(fallo)
        } finally {
            conexion.disconnect()
        }
    }

    /** Descarga la versión y se la pasa a Android, que contesta a [ResultadoInstalacion]. */
    @Throws(IOException::class)
    fun instalar(version: Int) {
        val instalador = contexto.packageManager.packageInstaller
        val opciones = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        opciones.setAppPackageName(contexto.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // La persona ya pulsó "Actualizar"; si Android lo permite, no pregunta otra vez.
            opciones.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = instalador.createSession(opciones)
        try {
            instalador.openSession(id).use { sesion ->
                sesion.openWrite(ARCHIVO, 0, -1).use { salida ->
                    val conexion = abrir("https://github.com/$REPOSITORIO/releases/download/v$version/$ARCHIVO")
                    try {
                        conexion.inputStream.use { it.copyTo(salida) }
                    } finally {
                        conexion.disconnect()
                    }
                    sesion.fsync(salida)
                }
                val respuesta = Intent(contexto, ResultadoInstalacion::class.java)
                sesion.commit(PendingIntent.getBroadcast(contexto, id, respuesta, MUTABLE).intentSender)
            }
        } catch (fallo: Exception) {
            instalador.abandonSession(id)
            throw fallo
        }
    }

    private fun abrir(direccion: String) = (URL(direccion).openConnection() as HttpURLConnection).apply {
        connectTimeout = LIMITE_MS
        readTimeout = LIMITE_MS
    }

    companion object {
        /** "cuenta/nombre" en GitHub. Vacío mientras no exista; entonces no se busca nada. */
        const val REPOSITORIO = BuildConfig.REPOSITORIO
        val disponibles get() = REPOSITORIO.isNotEmpty()

        private const val ARCHIVO = "asistente-voz.apk"
        private const val LIMITE_MS = 15_000

        // Android añade el resultado a este aviso, así que tiene que poder cambiarlo.
        private val MUTABLE = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

        /** Las versiones se publican como "v2", "v3"... */
        internal fun numero(etiqueta: String): Int? =
            Regex("""v(\d+)""").matchEntire(etiqueta)?.groupValues?.get(1)?.toIntOrNull()
    }
}

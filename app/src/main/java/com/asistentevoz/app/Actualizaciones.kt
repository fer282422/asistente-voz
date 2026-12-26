package com.asistentevoz.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Busca versiones nuevas en GitHub, las descarga y abre el instalador de Android.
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

    /** Si la versión ya está descargada y lista para instalar. */
    fun descargada(version: Int): Boolean {
        val archivo = archivo(contexto)
        return archivo.exists() && esBuena(archivo, version)
    }

    /** Descarga la versión y avisa del avance, de 0 a 100. */
    @Throws(IOException::class)
    fun descargar(version: Int, avance: (Int) -> Unit) {
        val parcial = File.createTempFile("version", null, contexto.cacheDir)
        try {
            val conexion = abrir("https://github.com/$REPOSITORIO/releases/download/v$version/$ARCHIVO")
            try {
                val total = conexion.contentLengthLong
                conexion.inputStream.use { entrada ->
                    parcial.outputStream().use { salida -> copiar(entrada, salida, total, avance) }
                }
            } finally {
                conexion.disconnect()
            }
            if (!esBuena(parcial, version)) throw VersionNoValida()
            if (!parcial.renameTo(archivo(contexto))) throw IOException("No se pudo guardar la versión")
        } finally {
            parcial.delete()
        }
    }

    private fun copiar(entrada: InputStream, salida: OutputStream, total: Long, avance: (Int) -> Unit) {
        val trozo = ByteArray(TROZO)
        var copiado = 0L
        var anterior = -1
        while (true) {
            val leido = entrada.read(trozo)
            if (leido < 0) break
            salida.write(trozo, 0, leido)
            copiado += leido
            val ahora = if (total > 0) (copiado * 100 / total).toInt() else 0
            if (ahora != anterior) avance(ahora)
            anterior = ahora
        }
        if (total > 0 && copiado != total) throw IOException("La descarga se cortó")
    }

    /** Que sea esta misma app, esa versión y la misma llave. Android lo vuelve a comprobar al instalar. */
    private fun esBuena(archivo: File, version: Int): Boolean {
        val paquetes = contexto.packageManager
        val conLlave = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val datos = if (conLlave) PackageManager.GET_SIGNING_CERTIFICATES else 0
        val nueva = paquetes.getPackageArchiveInfo(archivo.path, datos) ?: return false
        @Suppress("DEPRECATION") // la forma nueva no existe antes de Android 9
        if (nueva.packageName != contexto.packageName || nueva.versionCode != version) return false
        if (!conLlave) return true
        // Algunos celulares no dicen la llave de un archivo; entonces decide Android.
        val llaves = nueva.signingInfo?.apkContentsSigners ?: return true
        val propias = paquetes.getPackageInfo(contexto.packageName, datos).signingInfo?.apkContentsSigners
        return propias != null && llaves.toSet() == propias.toSet()
    }

    /** Abre la pantalla de Android que instala lo descargado. */
    fun abrirInstalador() {
        contexto.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(ArchivoVersion.direccion(contexto), ArchivoVersion.TIPO)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    /** Lo descargado no es una versión de esta app. */
    class VersionNoValida : IOException()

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
        private const val TROZO = 16 * 1024

        internal fun archivo(contexto: Context) = File(contexto.cacheDir, ARCHIVO)

        /** Las versiones se publican como "v2", "v3"... */
        internal fun numero(etiqueta: String): Int? =
            Regex("""v(\d+)""").matchEntire(etiqueta)?.groupValues?.get(1)?.toIntOrNull()
    }
}

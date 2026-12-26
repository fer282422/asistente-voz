package com.asistentevoz.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns

/** Deja que el instalador de Android lea la versión descargada, y ningún otro archivo. */
class ArchivoVersion : ContentProvider() {

    override fun onCreate() = true

    override fun getType(uri: Uri) = TIPO

    override fun openFile(uri: Uri, modo: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(Actualizaciones.archivo(requireNotNull(context)), ParcelFileDescriptor.MODE_READ_ONLY)

    override fun query(
        uri: Uri, columnas: Array<out String>?, filtro: String?, valores: Array<out String>?, orden: String?,
    ): MatrixCursor {
        val archivo = Actualizaciones.archivo(requireNotNull(context))
        val pedidas = columnas ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(pedidas).apply {
            addRow(
                pedidas.map {
                    when (it) {
                        OpenableColumns.DISPLAY_NAME -> archivo.name
                        OpenableColumns.SIZE -> archivo.length()
                        else -> null
                    }
                }
            )
        }
    }

    override fun insert(uri: Uri, valores: ContentValues?): Uri? = null
    override fun update(uri: Uri, valores: ContentValues?, filtro: String?, datos: Array<out String>?) = 0
    override fun delete(uri: Uri, filtro: String?, datos: Array<out String>?) = 0

    companion object {
        const val TIPO = "application/vnd.android.package-archive"

        fun direccion(contexto: Context): Uri = Uri.parse("content://${contexto.packageName}.version/asistente-voz.apk")
    }
}

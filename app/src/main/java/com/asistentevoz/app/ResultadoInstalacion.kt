package com.asistentevoz.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast

/** Recibe de Android cómo fue la instalación de una versión nueva. */
class ResultadoInstalacion : BroadcastReceiver() {

    override fun onReceive(contexto: Context, aviso: Intent) {
        when (aviso.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                confirmacion(aviso)?.let { contexto.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> avisar(contexto, R.string.actualizada)
            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit // La persona dijo que no.
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                avisar(contexto, R.string.actualizacion_otra_llave)
            else -> avisar(contexto, R.string.actualizacion_fallo)
        }
    }

    private fun confirmacion(aviso: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            aviso.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            aviso.getParcelableExtra(Intent.EXTRA_INTENT)
        }

    private fun avisar(contexto: Context, mensaje: Int) =
        Toast.makeText(contexto, mensaje, Toast.LENGTH_LONG).show()
}

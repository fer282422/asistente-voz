package com.asistentevoz.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast

/**
 * Pantalla transparente que enciende la escucha y se cierra enseguida.
 * Existe porque Android solo deja abrir el micrófono desde algo visible.
 * Sale en la lista de apps como "Modo escucha" para poder decir "Ok Google, abre Modo escucha".
 */
class EncenderActivity : Activity() {

    override fun onResume() {
        super.onResume()
        val conPermiso =
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (conPermiso && Escucha.disponibleEn(this)) {
            ServicioVoz.empezar(this)
            Toast.makeText(this, R.string.escucha_encendida, Toast.LENGTH_SHORT).show()
        } else {
            // La pantalla principal pide el permiso o explica por qué no se puede.
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }
}

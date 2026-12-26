package com.asistentevoz.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Botón del panel superior del celular que enciende y apaga la escucha. */
class BotonPanel : TileService() {

    override fun onTileAdded() {
        Ajustes(this).botonEnPanel = true
    }

    override fun onTileRemoved() {
        Ajustes(this).botonEnPanel = false
    }

    override fun onStartListening() {
        Ajustes(this).botonEnPanel = true
        val boton = qsTile ?: return
        boton.state = if (ServicioVoz.activo) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        boton.updateTile()
    }

    override fun onClick() {
        if (ServicioVoz.activo) ServicioVoz.parar(this) else encender()
    }

    // La forma con PendingIntent no existe antes de Android 14.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun encender() {
        val abrir = Intent(this, EncenderActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, abrir, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(abrir)
        }
    }
}

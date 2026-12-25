package com.asistentevoz.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast

/** Temporizador para dormir: al cumplirse, pausa lo que suene. Funciona aunque la escucha esté apagada. */
class Temporizador : BroadcastReceiver() {

    override fun onReceive(contexto: Context, aviso: Intent) {
        pendiente(contexto, PendingIntent.FLAG_NO_CREATE)?.cancel()
        Ordenes(contexto, enSegundoPlano = true) { mensaje ->
            Toast.makeText(contexto, mensaje, Toast.LENGTH_SHORT).show()
        }.ejecutar(Comando.Pausar)
    }

    companion object {
        /** Si ya había uno, lo cambia por este. */
        fun poner(contexto: Context, segundos: Int) {
            contexto.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + segundos * 1000L,
                pendiente(contexto, PendingIntent.FLAG_UPDATE_CURRENT)!!,
            )
        }

        /** Devuelve false si no había ninguno. */
        fun cancelar(contexto: Context): Boolean {
            val puesto = pendiente(contexto, PendingIntent.FLAG_NO_CREATE) ?: return false
            contexto.getSystemService(AlarmManager::class.java).cancel(puesto)
            puesto.cancel()
            return true
        }

        private fun pendiente(contexto: Context, opcion: Int): PendingIntent? = PendingIntent.getBroadcast(
            contexto, 0, Intent(contexto, Temporizador::class.java), opcion or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

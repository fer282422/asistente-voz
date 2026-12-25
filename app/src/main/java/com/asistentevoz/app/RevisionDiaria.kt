package com.asistentevoz.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.io.IOException
import kotlin.concurrent.thread

/** Una vez al día mira si hay una versión nueva y avisa. No la instala sin que la persona lo pida. */
class RevisionDiaria : JobService() {

    override fun onStartJob(trabajo: JobParameters): Boolean {
        thread {
            try {
                if (Actualizaciones(this).buscar() != null) avisar()
            } catch (_: IOException) {
                // Sin conexión: mañana se vuelve a mirar.
            }
            jobFinished(trabajo, false)
        }
        return true
    }

    override fun onStopJob(trabajo: JobParameters) = false

    private fun avisar() {
        val avisos = getSystemService(NotificationManager::class.java)
        avisos.createNotificationChannel(
            NotificationChannel(CANAL, getString(R.string.canal_versiones), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        avisos.notify(
            ID,
            Notification.Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle(getString(R.string.version_nueva))
                .setContentText(getString(R.string.version_nueva_tocar))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        private const val ID = 2
        private const val CANAL = "versiones"
        private const val UN_DIA = 24 * 60 * 60 * 1000L

        fun programar(contexto: Context) {
            val trabajos = contexto.getSystemService(JobScheduler::class.java)
            if (trabajos.getPendingJob(ID) != null) return
            trabajos.schedule(
                JobInfo.Builder(ID, ComponentName(contexto, RevisionDiaria::class.java))
                    .setPeriodic(UN_DIA)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build()
            )
        }
    }
}

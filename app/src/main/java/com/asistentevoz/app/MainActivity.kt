package com.asistentevoz.app

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import java.io.IOException
import kotlin.concurrent.thread

class MainActivity : Activity(), Escucha.Oyente {

    private lateinit var boton: Button
    private lateinit var segundoPlano: Switch
    private lateinit var permisoMover: Button
    private lateinit var permisoAnuncios: Button
    private lateinit var omitirSolo: Switch
    private lateinit var textoEstado: TextView
    private lateinit var textoOido: TextView
    private lateinit var escucha: Escucha
    private lateinit var ordenes: Ordenes

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        boton = findViewById(R.id.boton_escuchar)
        segundoPlano = findViewById(R.id.interruptor_segundo_plano)
        permisoMover = findViewById(R.id.boton_permiso_mover)
        permisoAnuncios = findViewById(R.id.boton_permiso_anuncios)
        textoEstado = findViewById(R.id.texto_estado)
        textoOido = findViewById(R.id.texto_oido)
        escucha = Escucha(this, this)
        ordenes = Ordenes(this, enSegundoPlano = false) { textoEstado.text = it }

        findViewById<TextView>(R.id.texto_modo).setText(
            if (escucha.disponible) R.string.modo_celular else R.string.modo_no_disponible
        )
        if (!escucha.disponible) textoEstado.setText(R.string.no_escucha)

        boton.setOnClickListener {
            if (escucha.activa) escucha.cancelar() else conPermiso(PEDIDO_UNA_VEZ)
        }
        segundoPlano.setOnClickListener {
            if (segundoPlano.isChecked) conPermiso(PEDIDO_SEGUNDO_PLANO) else ServicioVoz.parar(this)
        }
        omitirSolo = findViewById(R.id.interruptor_omitir_solo)
        omitirSolo.setOnClickListener {
            Ajustes(this).omitirSolo = omitirSolo.isChecked
            ServicioAnuncios.instancia?.aplicarAjustes()
        }
        permisoMover.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permisoAnuncios.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.boton_permiso_brillo).setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
        val ponerBoton = findViewById<Button>(R.id.boton_panel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ponerBoton.setOnClickListener {
                getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(this, BotonPanel::class.java),
                    getString(R.string.app_name),
                    Icon.createWithResource(this, R.drawable.ic_notificacion),
                    mainExecutor,
                ) {}
            }
        } else {
            ponerBoton.visibility = View.GONE
        }
        if (Actualizaciones.disponibles) {
            RevisionDiaria.programar(this)
            buscarVersion()
        }
        findViewById<Button>(R.id.boton_bateria).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            )
        }
    }

    override fun onStart() {
        super.onStart()
        ServicioVoz.alCambiarActivo = ::mostrarControles
    }

    override fun onResume() {
        super.onResume()
        mostrarControles()
    }

    private fun mostrarControles() {
        val activo = ServicioVoz.activo
        segundoPlano.isEnabled = escucha.disponible
        segundoPlano.isChecked = activo
        omitirSolo.isChecked = Ajustes(this).omitirSolo
        // Los dos modos usan el mismo micrófono, así que nunca escuchan a la vez.
        boton.isEnabled = escucha.disponible && !activo
        permisoMover.visibility = if (Multimedia(this).puedeMover) View.GONE else View.VISIBLE
        findViewById<Button>(R.id.boton_permiso_brillo).visibility =
            if (Brillo(this).permitido) View.GONE else View.VISIBLE
        permisoAnuncios.visibility = if (ServicioAnuncios.instancia != null) View.GONE else View.VISIBLE
    }

    private fun buscarVersion() = enRed {
        val version = Actualizaciones(this).buscar() ?: return@enRed
        runOnUiThread {
            val actualizar = findViewById<Button>(R.id.boton_actualizar)
            actualizar.visibility = View.VISIBLE
            actualizar.setOnClickListener { actualizar(version) }
        }
    }

    private fun actualizar(version: Int) {
        if (!packageManager.canRequestPackageInstalls()) {
            textoEstado.setText(R.string.falta_permiso_instalar)
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null))
            )
            return
        }
        val actualizar = findViewById<Button>(R.id.boton_actualizar)
        actualizar.isEnabled = false
        textoEstado.setText(R.string.descargando)
        enRed(alFallar = { textoEstado.setText(R.string.actualizacion_fallo) }) {
            try {
                Actualizaciones(this).instalar(version)
            } finally {
                runOnUiThread { actualizar.isEnabled = true }
            }
        }
    }

    private fun enRed(alFallar: () -> Unit = {}, tarea: () -> Unit) {
        thread {
            try {
                tarea()
            } catch (_: IOException) {
                runOnUiThread(alFallar)
            }
        }
    }

    private fun conPermiso(pedido: Int) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            empezar(pedido)
            return
        }
        val permisos = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (pedido == PEDIDO_SEGUNDO_PLANO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permisos += Manifest.permission.POST_NOTIFICATIONS
        }
        requestPermissions(permisos.toTypedArray(), pedido)
    }

    override fun onRequestPermissionsResult(codigo: Int, permisos: Array<out String>, resultados: IntArray) {
        super.onRequestPermissionsResult(codigo, permisos, resultados)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            empezar(codigo)
        } else {
            textoEstado.setText(R.string.error_permiso)
            mostrarControles()
        }
    }

    private fun empezar(pedido: Int) {
        textoOido.text = ""
        when (pedido) {
            PEDIDO_UNA_VEZ -> escucha.empezar()
            PEDIDO_SEGUNDO_PLANO -> {
                if (escucha.activa) escucha.cancelar()
                pedirNotificaciones()
                ServicioVoz.empezar(this)
                textoEstado.setText(R.string.segundo_plano_listo)
            }
        }
    }

    /** Sin este permiso el servicio funciona igual, pero no se ve el botón para detenerlo. */
    private fun pedirNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), PEDIDO_NOTIFICACIONES)
        }
    }

    override fun alCambiarEstado(escuchando: Boolean, mensaje: Int) {
        boton.setText(if (escuchando) R.string.cancelar else R.string.escuchar)
        textoEstado.setText(mensaje)
    }

    override fun alOir(texto: String) {
        textoOido.text = texto
    }

    override fun alTerminar(texto: String) {
        Comando.en(texto)?.let(ordenes::ejecutar) ?: textoEstado.setText(R.string.sin_orden)
        mostrarControles()
    }

    override fun onStop() {
        super.onStop()
        ServicioVoz.alCambiarActivo = null
        // El diálogo del permiso no pasa por aquí; salir de la app sí.
        if (escucha.activa) escucha.cancelar()
    }

    override fun onDestroy() {
        escucha.cerrar()
        super.onDestroy()
    }

    private companion object {
        const val PEDIDO_UNA_VEZ = 1
        const val PEDIDO_SEGUNDO_PLANO = 2
        const val PEDIDO_NOTIFICACIONES = 3
    }
}

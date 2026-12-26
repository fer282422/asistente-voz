package com.asistentevoz.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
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
    private lateinit var permisos: List<Permiso>
    private lateinit var textoSegundoPlano: TextView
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
        textoSegundoPlano = findViewById(R.id.texto_segundo_plano)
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
        permisos = listOf(
            permiso(R.id.permiso_microfono, { tiene(Manifest.permission.RECORD_AUDIO) }) {
                pedir(Manifest.permission.RECORD_AUDIO, PEDIDO_MICROFONO)
            },
            permiso(R.id.permiso_mover, { Multimedia(this).puedeMover }) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            },
            permiso(R.id.permiso_anuncios, ::accesibilidadEncendida) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            permiso(R.id.permiso_brillo, { Brillo(this).permitido }) {
                startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, estaApp))
            },
            permiso(R.id.permiso_bateria, ::sinAhorroDeBateria, ::cambiarBateria),
            permiso(R.id.permiso_notificaciones, ::puedeAvisar) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pedir(Manifest.permission.POST_NOTIFICATIONS, PEDIDO_NOTIFICACIONES)
                } else {
                    abrirFicha()
                }
            },
            permiso(R.id.permiso_instalar, packageManager::canRequestPackageInstalls) {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, estaApp))
            },
            permiso(R.id.boton_panel, { Ajustes(this).botonEnPanel }, ::cambiarBotonPanel),
        )
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            findViewById<Switch>(R.id.boton_panel).visibility = View.GONE
        }
        if (Actualizaciones.disponibles) {
            RevisionDiaria.programar(this)
            buscarVersion()
        }
    }

    /** Un permiso lo da o lo quita Android, así que el interruptor solo muestra cómo está. */
    private class Permiso(private val interruptor: Switch, private val puesto: () -> Boolean) {
        fun mostrar() {
            interruptor.isChecked = puesto()
        }
    }

    private fun permiso(id: Int, puesto: () -> Boolean, cambiar: () -> Unit): Permiso {
        val interruptor = findViewById<Switch>(id)
        val permiso = Permiso(interruptor, puesto)
        interruptor.setOnClickListener {
            permiso.mostrar()
            cambiar()
        }
        return permiso
    }

    private val estaApp: Uri get() = Uri.fromParts("package", packageName, null)

    private fun abrirFicha() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, estaApp))

    private fun tiene(permiso: String) = checkSelfPermission(permiso) == PackageManager.PERMISSION_GRANTED

    /** Quitar un permiso, o darlo después de negarlo dos veces, solo se puede en Ajustes. */
    private fun pedir(permiso: String, pedido: Int) {
        if (tiene(permiso)) abrirFicha() else requestPermissions(arrayOf(permiso), pedido)
    }

    private fun puedeAvisar() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun accesibilidadEncendida(): Boolean {
        val servicio = ComponentName(this, ServicioAnuncios::class.java)
        return Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == servicio }
    }

    private fun sinAhorroDeBateria() =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    // La tienda de Google limita este permiso, pero la app no se publica ahí.
    @SuppressLint("BatteryLife")
    private fun cambiarBateria() {
        if (sinAhorroDeBateria()) {
            abrirFicha()
        } else {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, estaApp))
        }
    }

    private fun cambiarBotonPanel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (Ajustes(this).botonEnPanel) {
            textoEstado.setText(R.string.quitar_boton_panel)
            return
        }
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, BotonPanel::class.java),
            getString(R.string.app_name),
            Icon.createWithResource(this, R.drawable.ic_notificacion),
            mainExecutor,
        ) { resultado ->
            if (resultado == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                resultado == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            ) {
                Ajustes(this).botonEnPanel = true
            }
            mostrarControles()
        }
    }

    override fun onStart() {
        super.onStart()
        ServicioVoz.alCambiar = ::mostrarControles
    }

    override fun onResume() {
        super.onResume()
        // Android solo deja abrir el micrófono con la app a la vista, así que se recupera aquí.
        val recuperar = Ajustes(this).escuchaEncendida && !ServicioVoz.activo
        if (recuperar && escucha.disponible && tiene(Manifest.permission.RECORD_AUDIO)) ServicioVoz.empezar(this)
        mostrarControles()
    }

    private fun mostrarControles() {
        val activo = ServicioVoz.activo
        segundoPlano.isEnabled = escucha.disponible
        segundoPlano.isChecked = activo
        omitirSolo.isChecked = Ajustes(this).omitirSolo
        // Los dos modos usan el mismo micrófono, así que nunca escuchan a la vez.
        boton.isEnabled = escucha.disponible && !activo
        permisos.forEach(Permiso::mostrar)
        mostrarSegundoPlano()
    }

    /** Si escucha o por qué no, y lo último que oyó. */
    private fun mostrarSegundoPlano() {
        val estado = ServicioVoz.estado ?: getString(R.string.segundo_plano_apagado)
        textoSegundoPlano.text =
            if (ServicioVoz.activo) "$estado\n${ServicioVoz.oido ?: getString(R.string.oido_nada)}" else estado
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
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, estaApp)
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
        if (tiene(Manifest.permission.RECORD_AUDIO)) {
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
        if (codigo == PEDIDO_MICROFONO || codigo == PEDIDO_NOTIFICACIONES) {
            // Si Android ya no pregunta, solo queda darlo en Ajustes.
            val negado = permisos.firstOrNull()?.takeUnless(::tiene)
            if (negado != null && !shouldShowRequestPermissionRationale(negado)) abrirFicha()
            mostrarControles()
        } else if (tiene(Manifest.permission.RECORD_AUDIO)) {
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
                ServicioVoz.empezar(this)
                textoEstado.setText(R.string.segundo_plano_listo)
            }
        }
    }

    override fun alCambiarEstado(escuchando: Boolean, mensaje: Int) {
        boton.setText(if (escuchando) R.string.cancelar else R.string.escuchar)
        textoEstado.text = when {
            mensaje != R.string.error_general -> getString(mensaje)
            Multimedia(this).enLlamada -> getString(R.string.error_llamada)
            else -> getString(mensaje, escucha.ultimoError)
        }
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
        ServicioVoz.alCambiar = null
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
        const val PEDIDO_MICROFONO = 4
    }
}

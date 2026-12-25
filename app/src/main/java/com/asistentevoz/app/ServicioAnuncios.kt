package com.asistentevoz.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView

/**
 * Toca el botón "Omitir" de YouTube, solo o a petición, y los Shorts cuando se pide por voz.
 * También muestra el indicador transparente de que la escucha está encendida.
 *
 * Si la persona deja encendido "omitir solo", Android le avisa de los cambios de
 * pantalla de YouTube y YouTube Music, y de ninguna otra app. Si lo apaga, no
 * recibe ningún aviso y solo mira la pantalla cuando se le pide algo.
 */
class ServicioAnuncios : AccessibilityService() {

    private val reloj = Handler(Looper.getMainLooper())
    private val multimedia by lazy { Multimedia(this) }
    private val revisar = Runnable(::revisarAnuncio)
    private var busqueda: Runnable? = null
    private var revisionPendiente = false
    private var indicador: ImageView? = null

    override fun onServiceConnected() {
        instancia = this
        aplicarAjustes()
        mostrarIndicador()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        soltar()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        soltar()
        super.onDestroy()
    }

    private fun soltar() {
        reloj.removeCallbacksAndMessages(null)
        revisionPendiente = false
        quitarIndicador()
        if (instancia === this) instancia = null
    }

    /** Pide avisos a Android solo si hacen falta, para no gastar batería. */
    fun aplicarAjustes() {
        serviceInfo = serviceInfo?.apply {
            eventTypes = if (Ajustes(this@ServicioAnuncios).omitirSolo) {
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            } else {
                0
            }
        }
    }

    /** YouTube avisa muchas veces por segundo; se revisa como mucho una vez cada [REVISION_MS]. */
    override fun onAccessibilityEvent(evento: AccessibilityEvent?) {
        if (revisionPendiente || evento?.packageName !in APPS) return
        revisionPendiente = true
        reloj.postDelayed(revisar, REVISION_MS)
    }

    private fun revisarAnuncio() {
        revisionPendiente = false
        // Sin nada sonando no puede haber un anuncio en marcha.
        if (Ajustes(this).omitirSolo && multimedia.sonando) tocarOmitir(pedido = false)
    }

    override fun onInterrupt() = Unit

    /** Pone, atenúa o quita el micrófono transparente, según esté la escucha. */
    fun mostrarIndicador() {
        if (!ServicioVoz.activo) return quitarIndicador()
        val vista = indicador ?: ImageView(this).also {
            it.setImageResource(R.drawable.ic_notificacion)
            it.setBackgroundResource(R.drawable.fondo_indicador)
            val borde = pixeles(6)
            it.setPadding(borde, borde, borde, borde)
            getSystemService(WindowManager::class.java).addView(it, lugarIndicador())
            indicador = it
        }
        vista.alpha = if (ServicioVoz.dormido) 0.25f else 0.6f
    }

    private fun quitarIndicador() {
        indicador?.let { getSystemService(WindowManager::class.java).removeView(it) }
        indicador = null
    }

    /** Arriba a la derecha; los toques lo atraviesan y llegan a la app de debajo. */
    private fun lugarIndicador() = WindowManager.LayoutParams(
        pixeles(32),
        pixeles(32),
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.END
        x = pixeles(12)
        y = pixeles(72)
    }

    private fun pixeles(dp: Int) = (dp * resources.displayMetrics.density).toInt()

    /** Mira una sola vez, y solo toca el botón si está claro que es de un anuncio. */
    fun omitirSiHayBoton(): Boolean = tocarOmitir(pedido = false)

    /** El botón tarda unos segundos en salir, así que lo busca varias veces. */
    fun omitirAnuncio(alTerminar: (Boolean) -> Unit) {
        busqueda?.let(reloj::removeCallbacks)
        intentar(INTENTOS, alTerminar)
    }

    private fun intentar(quedan: Int, alTerminar: (Boolean) -> Unit) {
        when {
            tocarOmitir(pedido = true) -> alTerminar(true)
            quedan <= 1 -> alTerminar(false)
            else -> busqueda = Runnable { intentar(quedan - 1, alTerminar) }.also { reloj.postDelayed(it, 1000L) }
        }
    }

    private fun tocarOmitir(pedido: Boolean): Boolean = windows
        .mapNotNull { it.root }
        .filter { it.packageName in APPS }
        .any { raiz -> candidatos(raiz).any { (pedido || esDeAnuncio(it, raiz)) && tocar(it) } }

    /**
     * Sin que nadie lo pida hay que estar más seguro: YouTube también usa "Omitir"
     * en ventanas que no son anuncios.
     */
    private fun esDeAnuncio(nodo: AccessibilityNodeInfo, raiz: AccessibilityNodeInfo): Boolean =
        nodo.viewIdResourceName?.substringAfter(":id/")?.contains("skip") == true ||
            mencionaAnuncio(nodo.text) || mencionaAnuncio(nodo.contentDescription) ||
            MARCAS.any { raiz.findAccessibilityNodeInfosByText(it).any(AccessibilityNodeInfo::isVisibleToUser) }

    /** Toca el centro del Short que se está viendo. Devuelve false si no hay ninguno. */
    fun tocarShort(): Boolean {
        val zona = short() ?: return false
        return gesto(Path().apply { moveTo(zona.exactCenterX(), zona.exactCenterY()) }, 50L)
    }

    /** Desliza al Short siguiente o al anterior. Devuelve false si no se está viendo ninguno. */
    fun pasarShort(siguiente: Boolean): Boolean {
        val zona = short() ?: return false
        val abajo = zona.top + zona.height() * 0.75f
        val arriba = zona.top + zona.height() * 0.25f
        val camino = Path().apply {
            moveTo(zona.exactCenterX(), if (siguiente) abajo else arriba)
            lineTo(zona.exactCenterX(), if (siguiente) arriba else abajo)
        }
        return gesto(camino, 200L)
    }

    private fun short(): Rect? = windows
        .mapNotNull { it.root }
        .filter { it.packageName == YOUTUBE }
        .firstNotNullOfOrNull(::zonaDelShort)

    private fun gesto(camino: Path, milisegundos: Long) = dispatchGesture(
        GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(camino, 0L, milisegundos))
            .build(),
        null,
        null,
    )

    /** Toca "Me gusta" en YouTube o YouTube Music. Si ya estaba puesto, no lo toca, para no quitarlo. */
    @Suppress("DEPRECATION") // isChecked: lo que lo sustituye solo existe en Android 16.
    fun darMeGusta(): Boolean {
        val boton = windows
            .mapNotNull { it.root }
            .filter { it.packageName in APPS }
            .flatMap { raiz -> ME_GUSTA.flatMap(raiz::findAccessibilityNodeInfosByText) }
            .firstOrNull { it.isVisibleToUser && (esMeGusta(it.contentDescription) || esMeGusta(it.text)) }
            ?: return false
        val puesto = generateSequence(boton) { it.parent }.take(NIVELES).any { it.isSelected || it.isChecked }
        return puesto || tocar(boton)
    }

    /**
     * YouTube llama "reel" a los Shorts por dentro. En el inicio también hay
     * miniaturas con ese nombre, por eso solo vale si ocupa casi toda la pantalla.
     */
    private fun zonaDelShort(raiz: AccessibilityNodeInfo): Rect? {
        val pantalla = Rect().also(raiz::getBoundsInScreen)
        val porMirar = ArrayDeque(listOf(raiz))
        var mirados = 0
        while (porMirar.isNotEmpty() && mirados++ < MAX_NODOS) {
            val nodo = porMirar.removeFirst()
            val zona = Rect().also(nodo::getBoundsInScreen)
            val esShort = nodo.viewIdResourceName?.substringAfter(":id/")?.contains("reel") == true
            if (esShort && nodo.isVisibleToUser &&
                zona.height() > pantalla.height() * 0.6 && zona.width() > pantalla.width() * 0.6
            ) {
                return zona
            }
            for (i in 0 until nodo.childCount) nodo.getChild(i)?.let(porMirar::addLast)
        }
        return null
    }

    private fun candidatos(raiz: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
        IDS.flatMap { raiz.findAccessibilityNodeInfosByViewId("${raiz.packageName}:id/$it") } +
            PALABRAS.flatMap { raiz.findAccessibilityNodeInfosByText(it) }
                .filter { esBotonOmitir(it.text) || esBotonOmitir(it.contentDescription) }

    private fun tocar(nodo: AccessibilityNodeInfo): Boolean {
        if (!nodo.isVisibleToUser) return false
        return generateSequence(nodo) { it.parent }
            .take(NIVELES)
            .firstOrNull { it.isClickable }
            ?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    companion object {
        /** El servicio en marcha, o null si la persona no lo ha activado en Ajustes. */
        var instancia: ServicioAnuncios? = null
            private set

        private const val INTENTOS = 8
        private const val REVISION_MS = 700L
        private const val NIVELES = 4
        private const val MAX_NODOS = 400
        private const val YOUTUBE = "com.google.android.youtube"
        private val APPS = setOf(YOUTUBE, "com.google.android.apps.youtube.music")
        private val IDS = listOf("skip_ad_button", "modern_skip_ad_text")
        private val PALABRAS = listOf("Omitir", "Saltar", "Skip")
        private val MARCAS = listOf("Patrocinado", "Sponsored")
        private val ANUNCIO = Regex("""\b(anuncios?|ads?)\b""", RegexOption.IGNORE_CASE)
        private val BOTON = Regex("""\W*(omitir|saltar|skip)( (el |los )?(anuncios?|ads?))?\W*""", RegexOption.IGNORE_CASE)

        private val ME_GUSTA = listOf("Me gusta", "Like")
        private val BOTON_ME_GUSTA =
            Regex("""\W*(me gusta|like)\b(?!.*(comentario|comment)).*""", RegexOption.IGNORE_CASE)

        /** El de "No me gusta" y los de los comentarios no valen. */
        internal fun esMeGusta(texto: CharSequence?) = texto != null && BOTON_ME_GUSTA.matches(texto)

        internal fun mencionaAnuncio(texto: CharSequence?) = texto != null && ANUNCIO.containsMatchIn(texto)

        /** Exige el texto exacto, para no tocar otros botones, como "Omitir navegación". */
        internal fun esBotonOmitir(texto: CharSequence?) = texto != null && BOTON.matches(texto)
    }
}

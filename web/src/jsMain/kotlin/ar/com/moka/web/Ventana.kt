// Ventana grafica del playground (libreria grafica de Moka, entrega G1).
// Pinta en un <canvas> los cuadros que emite la maquina con mostrar_ventana().
// Convenciones iguales a la app: origen arriba a la izquierda, letra
// monoespaciada con caracteres de 0.6 x tamano (se dibuja caracter a
// caracter para que coincida exacto con ancho_texto()).
package ar.com.moka.web

import ar.com.moka.core.ejecucion.ComandoGrafico
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.CanvasTextAlign
import org.w3c.dom.CanvasTextBaseline
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLElement

internal object VentanaWeb {
    private val canvas = document.getElementById("lienzo") as HTMLCanvasElement
    private val vacio = document.getElementById("ventana-vacia") as HTMLElement
    private val tituloEl = document.getElementById("info-ventana") as HTMLElement
    private val ctx = canvas.getContext("2d") as CanvasRenderingContext2D
    private var ancho = 0
    private var alto = 0
    private var entrada: ar.com.moka.core.ejecucion.EntradaVentana? = null

    // G2: mouse, toque y teclado -> EntradaVentana (pixeles del programa).
    // Mouse: izquierdo / derecho. Toque: tap = izquierdo, pulsacion larga
    // (400 ms o mas) = derecho. El menu contextual del lienzo se bloquea.
    fun conectar(e: ar.com.moka.core.ejecucion.EntradaVentana) {
        entrada = e
        fun pos(ev: org.w3c.dom.pointerevents.PointerEvent): Pair<Int, Int> {
            val r = canvas.getBoundingClientRect()
            val kx = if (r.width > 0) ancho / r.width else 1.0
            val ky = if (r.height > 0) alto / r.height else 1.0
            return ((ev.clientX - r.left) * kx).toInt() to ((ev.clientY - r.top) * ky).toInt()
        }
        var toqueDesde = -1.0
        canvas.addEventListener("contextmenu", { ev -> ev.preventDefault() })
        canvas.addEventListener("pointermove", { ev ->
            val (x, y) = pos(ev as org.w3c.dom.pointerevents.PointerEvent); e.mover(x, y)
        })
        canvas.addEventListener("pointerdown", { ev ->
            ev as org.w3c.dom.pointerevents.PointerEvent
            val (x, y) = pos(ev)
            canvas.focus()
            if (ev.pointerType == "mouse") e.clic(x, y, ev.button.toInt() == 2)
            else { e.mover(x, y); toqueDesde = ev.timeStamp.toDouble() }
            ev.preventDefault()
        })
        canvas.addEventListener("pointerup", { ev ->
            ev as org.w3c.dom.pointerevents.PointerEvent
            if (ev.pointerType != "mouse" && toqueDesde >= 0) {
                val (x, y) = pos(ev)
                e.clic(x, y, ev.timeStamp.toDouble() - toqueDesde >= 400.0)
                toqueDesde = -1.0
            }
        })
        fun nombre(k: String): String? = when (k) {
            "ArrowLeft" -> "izquierda"; "ArrowRight" -> "derecha"; "ArrowUp" -> "arriba"; "ArrowDown" -> "abajo"
            " " -> "espacio"; "Enter" -> "enter"; "Escape" -> "escape"; "Backspace" -> "borrar"
            else -> if (k.length == 1) k.lowercase() else null
        }
        canvas.setAttribute("tabindex", "0")
        canvas.addEventListener("keydown", { ev ->
            ev as org.w3c.dom.events.KeyboardEvent
            val n = nombre(ev.key)
            if (n != null) {
                e.teclaAbajo(n)
                if (ev.key.length == 1) e.escribir(ev.key) else if (n == "borrar") e.escribir("\b")
                ev.preventDefault()
            }
        })
        canvas.addEventListener("keyup", { ev ->
            ev as org.w3c.dom.events.KeyboardEvent
            nombre(ev.key)?.let { e.teclaArriba(it) }
        })
    }

    private fun css(c: Int): String = "#" + (c and 0xFFFFFF).toString(16).padStart(6, '0')

    fun abrir(an: Int, al: Int, titulo: String) {
        ancho = an
        alto = al
        val dpr = window.devicePixelRatio.coerceAtLeast(1.0)
        canvas.width = (an * dpr).toInt()
        canvas.height = (al * dpr).toInt()
        canvas.style.display = "block"
        DivisorWeb.darEspacio()
        ajustar()
        canvas.focus()
        vacio.style.display = "none"
        tituloEl.textContent = "$titulo (${an} x ${al})"
        ctx.setTransform(dpr, 0.0, 0.0, dpr, 0.0, 0.0)
        ctx.fillStyle = "#ffffff"
        ctx.fillRect(0.0, 0.0, an.toDouble(), al.toDouble())
    }

    // Achica el lienzo (proporcional) para que entre entero en el panel, ancho y alto.
    // Los clics siguen bien porque pos() usa el rectangulo real del lienzo.
    fun ajustar() {
        if (ancho == 0) return
        val caja = document.getElementById("c-ventana") as HTMLElement
        val dispW = caja.clientWidth - 18.0
        val dispH = caja.clientHeight - 18.0
        val completa = (document.getElementById("p-ventana") as HTMLElement).classList.contains("pc")
        var k = if (completa) 100.0 else 1.0
        if (dispW > 40) k = minOf(k, dispW / ancho)
        if (dispH > 40) k = minOf(k, dispH / alto)
        k = k.coerceAtLeast(0.2)
        canvas.style.width = "${(ancho * k).toInt()}px"
        canvas.style.height = "${(alto * k).toInt()}px"
    }

    fun vigilar() {
        val caja = document.getElementById("c-ventana") as HTMLElement
        val ctor = window.asDynamic().ResizeObserver
        if (ctor != undefined) {
            val cb: () -> Unit = { ajustar() }
            val o = js("new (window.ResizeObserver)(function() { cb(); })")
            o.observe(caja)
        }
        window.addEventListener("resize", { _ -> ajustar() })
    }

    // Pantalla completa: usa la API del navegador si existe y, si no (p. ej. iPhone),
    // un panel que cubre toda la pantalla. El boton de la barra sale en ambos casos.
    fun pantallaCompleta() {
        val p = document.getElementById("p-ventana") as HTMLElement
        val btn = document.getElementById("pantalla-completa") as HTMLElement
        val activar = !p.classList.contains("pc")
        p.classList.toggle("pc", activar)
        btn.textContent = if (activar) "Salir de pantalla completa" else "Pantalla completa"
        val d = document.asDynamic()
        try {
            if (activar) {
                if (p.asDynamic().requestFullscreen != undefined) p.asDynamic().requestFullscreen()
            } else if (d.fullscreenElement != null && d.exitFullscreen != undefined) d.exitFullscreen()
        } catch (e: dynamic) { }
        window.setTimeout({ ajustar() }, 60)
    }

    fun conectarPantallaCompleta() {
        document.getElementById("pantalla-completa")?.addEventListener("click", { _ -> pantallaCompleta() })
        document.addEventListener("fullscreenchange", { _ ->
            val p = document.getElementById("p-ventana") as HTMLElement
            if (document.asDynamic().fullscreenElement == null && p.classList.contains("pc")) pantallaCompleta()
            else window.setTimeout({ ajustar() }, 60)
        })
    }

    fun cerrar() {
        val pv = document.getElementById("p-ventana") as HTMLElement
        if (pv.classList.contains("pc")) pantallaCompleta()
        canvas.style.display = "none"
        vacio.style.display = "block"
        tituloEl.textContent = ""
    }

    fun reiniciar() = cerrar()

    fun cuadro(fondo: Int, comandos: List<ComandoGrafico>) {
        if (ancho == 0) return
        ctx.fillStyle = css(fondo)
        ctx.fillRect(0.0, 0.0, ancho.toDouble(), alto.toDouble())
        for (c in comandos) {
            when (c) {
                is ComandoGrafico.Linea -> {
                    ctx.strokeStyle = css(c.color); ctx.lineWidth = c.grosor.toDouble()
                    ctx.beginPath(); ctx.moveTo(c.x1.toDouble(), c.y1.toDouble()); ctx.lineTo(c.x2.toDouble(), c.y2.toDouble()); ctx.stroke()
                }
                is ComandoGrafico.Rectangulo ->
                    if (c.relleno) {
                        ctx.fillStyle = css(c.color)
                        ctx.fillRect(c.x.toDouble(), c.y.toDouble(), c.ancho.toDouble(), c.alto.toDouble())
                    } else {
                        ctx.strokeStyle = css(c.color); ctx.lineWidth = c.grosor.toDouble()
                        ctx.strokeRect(c.x.toDouble(), c.y.toDouble(), c.ancho.toDouble(), c.alto.toDouble())
                    }
                is ComandoGrafico.Circulo -> {
                    ctx.beginPath(); ctx.arc(c.x.toDouble(), c.y.toDouble(), c.radio.toDouble(), 0.0, 6.283185307179586)
                    if (c.relleno) { ctx.fillStyle = css(c.color); ctx.fill() }
                    else { ctx.strokeStyle = css(c.color); ctx.lineWidth = c.grosor.toDouble(); ctx.stroke() }
                }
                is ComandoGrafico.Triangulo -> {
                    ctx.fillStyle = css(c.color)
                    ctx.beginPath(); ctx.moveTo(c.x1.toDouble(), c.y1.toDouble())
                    ctx.lineTo(c.x2.toDouble(), c.y2.toDouble()); ctx.lineTo(c.x3.toDouble(), c.y3.toDouble())
                    ctx.closePath(); ctx.fill()
                }
                is ComandoGrafico.Texto -> {
                    ctx.fillStyle = css(c.color)
                    ctx.font = "${c.tamano}px monospace"
                    ctx.textAlign = "center".unsafeCast<CanvasTextAlign>()
                    ctx.textBaseline = "top".unsafeCast<CanvasTextBaseline>()
                    val paso = c.tamano * 0.6
                    for (i in c.texto.indices) {
                        ctx.fillText(c.texto[i].toString(), c.x + paso * i + paso / 2, c.y.toDouble())
                    }
                }
            }
        }
    }
}

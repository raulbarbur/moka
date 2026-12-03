// Divisor arrastrable entre el editor y los paneles + boton para agrandar los paneles.
// En el telefono (columna) se arrastra hacia arriba/abajo; en pantalla ancha, a los lados.
package ar.com.moka.web

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLElement
import org.w3c.dom.pointerevents.PointerEvent

internal object DivisorWeb {
    private var manual = false
    var darEspacio: () -> Unit = {}
    fun iniciar() {
        val main = document.querySelector("main") as HTMLElement
        val izq = document.getElementById("izquierda") as HTMLElement
        val div = document.getElementById("divisor") as HTMLElement
        val max = document.getElementById("maximizar") as HTMLElement
        fun fila() = window.matchMedia("(min-width: 900px)").matches
        var arrastrando = false
        // Al abrirse una ventana grafica en pantalla angosta, los paneles se agrandan
        // solos (salvo que Raul ya haya movido el divisor a mano).
        manual = false
        darEspacio = {
            if (!manual && !fila() && !main.classList.contains("max")) izq.style.flex = "0 0 30%"
            VentanaWeb.ajustar()
        }
        div.addEventListener("pointerdown", { ev ->
            arrastrando = true
            manual = true
            div.classList.add("arrastrando")
            div.asDynamic().setPointerCapture((ev as PointerEvent).pointerId)
            ev.preventDefault()
        })
        div.addEventListener("pointermove", { ev ->
            if (!arrastrando) return@addEventListener
            ev as PointerEvent
            val r = main.getBoundingClientRect()
            val f = if (fila()) (ev.clientX - r.left) / r.width else (ev.clientY - r.top) / r.height
            val pct = (f * 100).coerceIn(8.0, 88.0)
            izq.style.flex = "0 0 $pct%"
            VentanaWeb.ajustar()
        })
        val soltar = { _: org.w3c.dom.events.Event ->
            arrastrando = false
            div.classList.remove("arrastrando")
            VentanaWeb.ajustar()
        }
        div.addEventListener("pointerup", soltar)
        div.addEventListener("pointercancel", soltar)
        max.addEventListener("click", { _ ->
            val m = main.classList.toggle("max")
            max.classList.toggle("activa", m)
            max.textContent = if (m) "⤡ Achicar" else "⤢ Agrandar"
            VentanaWeb.ajustar()
        })
        VentanaWeb.vigilar()
        VentanaWeb.conectarPantallaCompleta()
    }
}

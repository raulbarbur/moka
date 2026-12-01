// ============================================================================
//  Paneles.kt — Playground web de Moka: paneles Tokens, Arbol y TAC
// ============================================================================
//  Render plano por DOM (sin Compose), igual que Main.kt. Cada panel se
//  redibuja entero cuando cambia su artefacto: los programas del playground
//  son chicos y el redibujado total es mas simple y suficiente.
//
//  EstadoPaneles junta lo que se muestra: el analisis en vivo lo llena de
//  una vez (ResultadoAnalisis) y una corrida lo va llenando fase a fase
//  (cada FaseCompletada trae su Artefacto). Si una fase se omitio, el
//  panel correspondiente muestra el motivo.
// ============================================================================
package ar.com.moka.web

import ar.com.moka.core.ast.Posicion
import ar.com.moka.core.lexico.Token
import ar.com.moka.core.pipeline.Artefacto
import ar.com.moka.core.pipeline.Fase
import ar.com.moka.core.pipeline.ResultadoAnalisis
import ar.com.moka.core.tac.Operacion
import ar.com.moka.core.tac.ProgramaTac
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.dom.asList

// ------------------------------------------------------------------ estado
class EstadoPaneles {
    var tokens: List<Token>? = null
    var sintactico: Artefacto.Sintactico? = null
    var tac: ProgramaTac? = null
    var omitidas: Map<Fase, String> = emptyMap()
    var vistaAst = true

    fun limpiar() {
        tokens = null
        sintactico = null
        tac = null
        omitidas = emptyMap()
    }

    // El analisis en vivo trae todo junto.
    fun desdeAnalisis(r: ResultadoAnalisis) {
        tokens = r.lexico.tokens
        sintactico = r.sintactico
        tac = r.tac?.programa
        omitidas = r.omitidas
    }

    // Una corrida trae los artefactos de a una fase.
    fun desdeArtefacto(a: Artefacto) {
        when (a) {
            is Artefacto.Lexico -> tokens = a.tokens
            is Artefacto.Sintactico -> sintactico = a
            is Artefacto.Tac -> tac = a.programa
            else -> {} // el semantico todavia no tiene panel propio
        }
    }

    fun omitir(fase: Fase, motivo: String) {
        omitidas = omitidas + (fase to motivo)
    }
}

// ----------------------------------------------------------------- helpers
private fun el(tag: String, clase: String? = null, texto: String? = null): HTMLElement {
    val e = document.createElement(tag) as HTMLElement
    if (clase != null) e.className = clase
    if (texto != null) e.textContent = texto
    return e
}

private fun contenedor(id: String): HTMLElement? = document.getElementById(id) as? HTMLElement

// El lexema se dibuja entre comillas y con los escapes re-armados, asi un
// salto de linea o un tab no rompen la fila.
private fun lexemaVisible(s: String): String = "\"" + s
    .replace("\\", "\\\\")
    .replace("\n", "\\n")
    .replace("\t", "\\t")
    .replace("\r", "\\r") + "\""

fun renderTodosLosPaneles(e: EstadoPaneles, saltar: (Posicion?) -> Unit) {
    renderTokens(e, saltar)
    renderArbol(e, saltar)
    renderTac(e, saltar)
}

// ------------------------------------------------------------------ tokens
private const val TOPE_FILAS_TOKENS = 3000

fun renderTokens(e: EstadoPaneles, saltar: (Posicion?) -> Unit) {
    val cont = contenedor("c-tokens") ?: return
    val info = contenedor("info-tokens")
    cont.textContent = ""
    val tokens = e.tokens
    if (tokens == null) {
        info?.textContent = ""
        cont.appendChild(el("div", "vacio", "Todavia no hay tokens: escribi algo en el editor."))
        return
    }
    info?.textContent = "${tokens.size} tokens"
    val tabla = el("table", "tabla")
    val cabecera = el("tr")
    listOf("#", "Lexema", "Token", "Categoria", "Lin:col").forEach { cabecera.appendChild(el("th", null, it)) }
    tabla.appendChild(cabecera)
    tokens.take(TOPE_FILAS_TOKENS).forEachIndexed { i, t ->
        val fila = el("tr", "fila")
        fila.appendChild(el("td", "num", (i + 1).toString()))
        fila.appendChild(el("td", "c-" + t.categoria.name.lowercase(), lexemaVisible(t.lexema)))
        fila.appendChild(el("td", null, t.tipo))
        fila.appendChild(el("td", null, t.categoria.name.lowercase().replace('_', ' ')))
        fila.appendChild(el("td", null, "${t.pos.linea}:${t.pos.columna}"))
        fila.addEventListener("click", { saltar(t.pos) })
        tabla.appendChild(fila)
    }
    cont.appendChild(tabla)
    if (tokens.size > TOPE_FILAS_TOKENS) {
        cont.appendChild(el("div", "vacio", "... y ${tokens.size - TOPE_FILAS_TOKENS} tokens mas (lista recortada para no trabar la pagina)."))
    }
}

// ------------------------------------------------------------------- arbol
// El arbol se construye PEREZOSO: los hijos de un nodo se crean recien la
// primera vez que se abre su <details>. Un arbol de parseo puede tener
// miles de nodos y armarlo entero de una trabaria la pagina. Cada nodo
// abierto guarda su funcion de llenado en el elemento para que "Expandir
// todo" pueda llamarla sin reconstruir nada.

private fun nodoADetalles(v: ElementoVista, saltar: (Posicion?) -> Unit, esRaiz: Boolean = false): HTMLElement {
    if (v.hijos.isEmpty()) {
        val hoja = el("div", "hoja" + if (v.esError) " nodo-error" else "", v.texto)
        hoja.addEventListener("click", { saltar(v.pos) })
        return hoja
    }
    val det = el("details", if (esRaiz) "raiz" else null)
    val sum = el("summary", if (v.esError) "nodo-error" else null, v.texto)
    det.appendChild(sum)
    sum.addEventListener("click", { saltar(v.pos) })
    var lleno = false
    val llenar: () -> Unit = {
        if (!lleno) {
            lleno = true
            v.hijos.forEach { det.appendChild(nodoADetalles(it, saltar)) }
        }
    }
    det.addEventListener("toggle", { if (det.asDynamic().open == true) llenar() })
    det.asDynamic()._llenar = llenar
    if (esRaiz) {
        llenar()
        det.asDynamic().open = true
    }
    return det
}

private fun raizActual(e: EstadoPaneles): ElementoVista? {
    val sin = e.sintactico ?: return null
    return if (e.vistaAst) sin.ast?.let(::vistaDeAst) else vistaDeParseo(sin.arbolParseo)
}

fun renderArbol(e: EstadoPaneles, saltar: (Posicion?) -> Unit) {
    val cont = contenedor("c-arbol") ?: return
    val info = contenedor("info-arbol")
    contenedor("vista-ast")?.classList?.toggle("activa", e.vistaAst)
    contenedor("vista-parseo")?.classList?.toggle("activa", !e.vistaAst)
    cont.textContent = ""
    if (e.sintactico == null) {
        info?.textContent = ""
        val motivo = e.omitidas[Fase.SINTACTICA]
        cont.appendChild(el("div", "vacio",
            if (motivo != null) "Sin arbol: $motivo." else "Todavia no hay arbol: escribi algo en el editor."))
        return
    }
    val raiz = raizActual(e)
    if (raiz == null) {
        info?.textContent = ""
        cont.appendChild(el("div", "vacio", "No hay AST: hubo errores de sintaxis. El arbol de parseo igual esta disponible."))
        return
    }
    info?.textContent = "${contarNodos(listOf(raiz))} nodos (${if (e.vistaAst) "AST" else "parseo"})"
    cont.appendChild(nodoADetalles(raiz, saltar, esRaiz = true))
}

// "Expandir todo" solo corre en arboles chicos: llenar miles de nodos de
// una vez congela la pagina.
private const val TOPE_NODOS_EXPANDIR = 4000

fun expandirArbol(e: EstadoPaneles) {
    val cont = contenedor("c-arbol") ?: return
    val raiz = raizActual(e) ?: return
    if (contarNodos(listOf(raiz)) > TOPE_NODOS_EXPANDIR) {
        contenedor("info-arbol")?.textContent = "arbol muy grande para expandir todo"
        return
    }
    // Cada pasada llena y abre los details conocidos; llenar puede agregar
    // details nuevos (cerrados), asi que se repite hasta no quedar ninguno.
    var pendientes = true
    var vueltas = 0
    while (pendientes && vueltas < 50) {
        pendientes = false
        vueltas++
        cont.querySelectorAll("details").asList().forEach { n ->
            val d = n.asDynamic()
            if (jsTypeOf(d._llenar) == "function") d._llenar()
            if (d.open != true) {
                d.open = true
                pendientes = true
            }
        }
    }
}

fun contraerArbol() {
    val cont = contenedor("c-arbol") ?: return
    cont.querySelectorAll("details").asList().forEach { n ->
        val d = n as HTMLElement
        if (!d.classList.contains("raiz")) d.asDynamic().open = false
    }
}

// --------------------------------------------------------------------- TAC
fun renderTac(e: EstadoPaneles, saltar: (Posicion?) -> Unit) {
    val cont = contenedor("c-tac") ?: return
    val info = contenedor("info-tac")
    cont.textContent = ""
    val p = e.tac
    if (p == null) {
        info?.textContent = ""
        val motivo = e.omitidas[Fase.GENERACION_TAC]
        cont.appendChild(el("div", "vacio",
            if (motivo != null) "Sin TAC: $motivo."
            else "Todavia no hay TAC: sale cuando el programa analiza sin errores."))
        return
    }
    info?.textContent = "${p.cuadruplas.size} cuadruplas"
    val tabla = el("table", "tabla")
    val cabecera = el("tr")
    listOf("#", "Operacion", "Arg 1", "Arg 2", "Resultado", "Linea").forEach { cabecera.appendChild(el("th", null, it)) }
    tabla.appendChild(cabecera)
    for (c in p.cuadruplas) {
        val clase = when (c.op) {
            Operacion.INICIO_FUNC -> "fila inicio"
            Operacion.FIN_FUNC -> "fila fin"
            else -> "fila"
        }
        val fila = el("tr", clase)
        fila.appendChild(el("td", "num", c.indice.toString()))
        fila.appendChild(el("td", null, c.op.simbolo))
        fila.appendChild(el("td", null, p.textoDe(c.arg1)))
        fila.appendChild(el("td", null, p.textoDe(c.arg2)))
        fila.appendChild(el("td", null, p.textoDe(c.resultado)))
        fila.appendChild(el("td", null, c.origen?.linea?.toString() ?: ""))
        if (c.origen != null) fila.addEventListener("click", { saltar(c.origen) })
        tabla.appendChild(fila)
    }
    cont.appendChild(tabla)
}

// Copia el listado alineado (el mismo comoTexto() que muestra la GUI de
// escritorio) al portapapeles.
fun copiarTac(programa: ProgramaTac?) {
    val texto = programa?.comoTexto() ?: return
    copiarTexto(texto)
}

// Copia cualquier texto al portapapeles, con alternativa para navegadores
// sin clipboard API. La usa tambien Main.kt para el link de Compartir.
fun copiarTexto(texto: String) {
    val nav = window.navigator.asDynamic()
    if (jsTypeOf(nav.clipboard) != "undefined" && jsTypeOf(nav.clipboard.writeText) == "function") {
        nav.clipboard.writeText(texto)
    } else {
        val area = document.createElement("textarea") as HTMLTextAreaElement
        area.value = texto
        document.body?.appendChild(area)
        area.select()
        document.execCommand("copy")
        document.body?.removeChild(area)
    }
}

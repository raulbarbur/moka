// ============================================================================
//  Main.kt — Playground web de Moka (editor + consola + paneles)
// ============================================================================
//  Todo corre en el cliente: el core compilado a JS procesa el programa y la
//  pagina consume el mismo Flow<EventoPipeline> que la GUI y la CLI.
//  DOM plano (sin Compose): cero dependencias extra, abre en cualquier
//  navegador y el zoom con dos dedos del telefono funciona de fabrica.
//
//  Entrega 04: pestañas Consola / Tokens / Arbol / TAC a la derecha. Los
//  paneles se alimentan solos: mientras se escribe, un analisis en vivo
//  (Moka.analizar, sincrono, ~600 ms despues de la ultima tecla) actualiza
//  tokens, arbol, TAC y la lista de problemas; Ejecutar y Analizar vuelven
//  a correr el pipeline y saltan a su pestaña (Consola y Arbol). Tocar un
//  token, nodo o cuadrupla selecciona su posicion en el editor.
//
//  Entrega 05: resaltado de sintaxis en el editor (Resaltado.kt): el
//  textarea queda transparente sobre un <pre> coloreado con los tokens
//  del lexer de verdad, en cada tecla. Y boton Compartir: codifica el
//  programa en la URL (base64url en el hash) y la copia al portapapeles;
//  quien abre ese link ve el mismo codigo cargado.
// ============================================================================
package ar.com.moka.web

import ar.com.moka.core.ast.Posicion
import ar.com.moka.core.ejecucion.Consola
import ar.com.moka.core.ejecucion.EventoEjecucion
import ar.com.moka.core.pipeline.EventoPipeline
import ar.com.moka.core.pipeline.Fase
import ar.com.moka.core.pipeline.Modo
import ar.com.moka.core.pipeline.Moka
import ar.com.moka.core.semantico.Diagnostico
import ar.com.moka.core.semantico.Severidad
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLInputElement
import org.w3c.dom.HTMLOptionElement
import org.w3c.dom.HTMLSelectElement
import org.w3c.dom.HTMLTextAreaElement
import org.w3c.dom.asList
import org.w3c.dom.events.KeyboardEvent

private const val CLAVE_FUENTE = "moka.fuente"
private const val CLAVE_TAMANO = "moka.tamanoFuente"
private const val TAMANO_MIN = 10
private const val TAMANO_MAX = 24

private val PROGRAMA_INICIAL = """// Bienvenido a Moka
imprimir("Hola, Moka!");
""".trimIndent()

// ---------------------------------------------------------------- elementos
private val editor = document.getElementById("editor") as HTMLTextAreaElement
private val gutter = document.getElementById("gutter") as HTMLElement
private val resaltadoPre = document.getElementById("resaltado") as HTMLElement
private val problemas = document.getElementById("problemas") as HTMLElement
private val consolaDiv = document.getElementById("consola") as HTMLElement
private val estado = document.getElementById("estado") as HTMLElement
private val btnEjecutar = document.getElementById("ejecutar") as HTMLButtonElement
private val btnDetener = document.getElementById("detener") as HTMLButtonElement
private val btnAnalizar = document.getElementById("analizar") as HTMLButtonElement
private val btnAbrir = document.getElementById("abrir") as HTMLButtonElement
private val btnGuardar = document.getElementById("guardar") as HTMLButtonElement
private val btnCompartir = document.getElementById("compartir") as HTMLButtonElement
private val btnLimpiar = document.getElementById("limpiar") as HTMLButtonElement
private val btnMenos = document.getElementById("menos") as HTMLButtonElement
private val btnMas = document.getElementById("mas") as HTMLButtonElement
private val selEjemplos = document.getElementById("ejemplos") as HTMLSelectElement
private val archivoInput = document.getElementById("archivo") as HTMLInputElement
private val entradaBarra = document.getElementById("entradaBarra") as HTMLElement
private val entradaCampo = document.getElementById("entrada") as HTMLInputElement
private val btnEnviar = document.getElementById("enviar") as HTMLButtonElement

private val scope = MainScope()
private var corrida = 0
private var trabajo: Job? = null
private var entradaPendiente: CompletableDeferred<String?>? = null
private var colorActual: String? = null
private val entradaVentana = ar.com.moka.core.ejecucion.EntradaVentana().also { VentanaWeb.conectar(it) }
private var ejecutando = false
private var temporizadorAnalisis: Int? = null
private var tamano = window.localStorage.getItem(CLAVE_TAMANO)?.toIntOrNull() ?: 14

private val paneles = EstadoPaneles()

// ------------------------------------------------------------------ consola
private object ConsolaWeb : Consola {
    override fun escribir(texto: String) = escribirConsola(texto)

    override suspend fun leerLinea(): String? {
        val pedido = CompletableDeferred<String?>()
        entradaPendiente = pedido
        entradaBarra.style.display = "flex"
        entradaCampo.focus()
        try {
            return pedido.await()
        } finally {
            if (entradaPendiente === pedido) entradaPendiente = null
            entradaBarra.style.display = "none"
        }
    }
}

private fun cssDe(nombre: String): String = when (nombre) {
    "rojo" -> "#ff6b68"
    "verde" -> "#6a9955"
    "amarillo" -> "#e0b341"
    "azul" -> "#5c9bd6"
    "magenta" -> "#c678dd"
    "celeste" -> "#56b6c2"
    "gris" -> "#808080"
    "blanco" -> "#ffffff"
    "naranja" -> "#d19a66"
    "rosa" -> "#e68fb5"
    else -> "#d4d4d4"
}

private fun escribirConsola(texto: String, color: String? = colorActual) {
    val span = document.createElement("span") as HTMLElement
    span.textContent = texto
    if (color != null) span.style.color = cssDe(color)
    consolaDiv.appendChild(span)
    // Tope para que un programa que imprime sin parar no congele la pagina.
    while (consolaDiv.childElementCount > 5000) {
        val primero = consolaDiv.firstChild ?: break
        consolaDiv.removeChild(primero)
    }
    consolaDiv.scrollTop = consolaDiv.scrollHeight.toDouble()
}

private fun limpiarConsola() {
    consolaDiv.textContent = ""
}

// ------------------------------------------------------------------ pestañas
private fun mostrarTab(nombre: String) {
    document.querySelectorAll("nav#tabs button[data-tab]").asList().forEach { n ->
        val b = n as HTMLElement
        b.classList.toggle("activa", b.asDynamic().dataset.tab == nombre)
    }
    listOf("consola", "ventana", "tokens", "arbol", "tac").forEach { t ->
        document.getElementById("p-$t")?.classList?.toggle("oculto", t != nombre)
    }
}

// ---------------------------------------------------------------- problemas
private fun limpiarProblemas() {
    problemas.textContent = ""
}

private fun agregarProblema(d: Diagnostico) {
    val esError = d.severidad == Severidad.ERROR
    val nivel = if (esError) "Error" else "Advertencia"
    val origen = d.pos.archivo?.let { "en $it, " } ?: ""
    val fila = document.createElement("div") as HTMLElement
    fila.className = if (esError) "error" else "advertencia"
    fila.textContent = "$nivel [${d.codigo}] ${origen}linea ${d.pos.linea}, columna ${d.pos.columna}: ${d.mensaje}"
    // Los errores de paquetes (archivo != null) viven en otro texto: no saltan.
    if (d.pos.archivo == null) fila.addEventListener("click", { _ -> irAPosicion(d.pos) })
    problemas.appendChild(fila)
    d.pista?.let { pista ->
        val p = document.createElement("div") as HTMLElement
        p.className = "pista"
        p.textContent = "Pista: $pista"
        problemas.appendChild(p)
    }
}

// Selecciona el rango exacto de la posicion (no solo la linea) y deja la
// linea a la vista: sirve para problemas, tokens, nodos y cuadruplas.
private fun irAPosicion(pos: Posicion?) {
    if (pos == null) return
    val lineas = editor.value.split("\n")
    fun indiceDe(linea: Int, columna: Int): Int {
        val l = linea.coerceIn(1, lineas.size)
        var i = 0
        for (n in 1 until l) i += lineas[n - 1].length + 1
        return i + columna.coerceIn(0, lineas[l - 1].length)
    }
    // finColumna es inclusivo: el fin de la seleccion va un caracter despues.
    val inicio = indiceDe(pos.linea, pos.columna)
    val fin = indiceDe(pos.finLinea, pos.finColumna + 1)
    editor.focus()
    editor.setSelectionRange(inicio, fin.coerceAtLeast(inicio))
    val altoLinea = window.getComputedStyle(editor).lineHeight
        .replace("px", "").toDoubleOrNull() ?: 20.0
    editor.scrollTop = ((pos.linea - 1) * altoLinea - editor.clientHeight / 3.0).coerceAtLeast(0.0)
    gutter.scrollTop = editor.scrollTop
    Resaltado.sincronizarScroll(editor, resaltadoPre)
}

// ------------------------------------------------------------------- estado
private fun ponerEstado(texto: String) {
    estado.textContent = texto
}

private fun ponerEjecutando(si: Boolean) {
    ejecutando = si
    btnEjecutar.disabled = si
    btnAnalizar.disabled = si
    btnDetener.disabled = !si
    if (si) ponerEstado("Ejecutando…")
}

private fun redibujarPaneles() = renderTodosLosPaneles(paneles, ::irAPosicion)

// ------------------------------------------------------------ analisis vivo
// Moka.analizar es sincrono y los programas del playground son chicos:
// corre completo ~600 ms despues de la ultima tecla y llena paneles y
// problemas sin tocar la consola.
private fun analizarEnVivo() {
    if (ejecutando) return
    try {
        val r = Moka().analizar(editor.value)
        paneles.desdeAnalisis(r)
        redibujarPaneles()
        limpiarProblemas()
        r.diagnosticos.forEach { agregarProblema(it) }
        ponerEstado(if (r.diagnosticos.any { it.severidad == Severidad.ERROR }) "Con errores" else "Listo")
    } catch (e: Throwable) {
        // Un error interno del analisis en vivo no pisa lo que ya se veia.
    }
}

// ---------------------------------------------------------------- ejecucion
private fun detener() {
    trabajo?.cancel()
    entradaPendiente?.complete(null)
}

private fun correr(modo: Modo) {
    detener()
    val id = ++corrida
    limpiarConsola()
    limpiarProblemas()
    paneles.limpiar()
    redibujarPaneles()
    colorActual = null
    entradaVentana.cerrada = false
    VentanaWeb.reiniciar()
    val fuente = editor.value
    mostrarTab(if (modo == Modo.EJECUTAR) "consola" else "arbol")
    ponerEjecutando(true)
    trabajo = scope.launch {
        var exito = false
        try {
            val moka = Moka(ar.com.moka.core.pipeline.Configuracion(ventana = entradaVentana))
            moka.procesar(fuente, ConsolaWeb, modo).collect { ev ->
                when (ev) {
                    is EventoPipeline.FaseCompletada -> {
                        ev.diagnosticos.forEach { agregarProblema(it) }
                        paneles.desdeArtefacto(ev.artefacto)
                        redibujarPaneles()
                    }
                    is EventoPipeline.FaseOmitida -> {
                        if (ev.fase != Fase.EJECUCION) {
                            paneles.omitir(ev.fase, ev.motivo)
                            redibujarPaneles()
                        }
                    }
                    is EventoPipeline.DeEjecucion -> when (val e = ev.evento) {
                        is EventoEjecucion.Salida -> escribirConsola(e.texto)
                        is EventoEjecucion.ErrorEjecucion -> {
                            agregarProblema(e.diagnostico)
                            escribirConsola("\n${e.diagnostico.mensaje}\n", "rojo")
                        }
                        EventoEjecucion.LimpiarConsola -> limpiarConsola()
                        is EventoEjecucion.ColorConsola -> colorActual = e.color
                        is EventoEjecucion.TituloConsola -> document.title = "Moka - ${e.titulo}"
                        is EventoEjecucion.VentanaAbierta -> { VentanaWeb.abrir(e.ancho, e.alto, e.titulo); mostrarTab("ventana") }
                        is EventoEjecucion.CuadroVentana -> VentanaWeb.cuadro(e.fondo, e.comandos)
                        EventoEjecucion.VentanaCerrada -> {}
                        else -> {}
                    }
                    is EventoPipeline.Terminado -> exito = ev.exito
                    else -> {}
                }
            }
            if (id == corrida) ponerEstado(if (exito) "Terminado" else "Terminado con errores")
        } catch (e: CancellationException) {
            if (id == corrida) ponerEstado("Detenido")
            throw e
        } catch (e: Throwable) {
            escribirConsola("\nError interno: ${e.message}\n", "rojo")
            if (id == corrida) ponerEstado("Error interno")
        } finally {
            if (id == corrida) ponerEjecutando(false)
        }
    }
}

// ------------------------------------------------------------------- editor
private fun actualizarGutter() {
    val n = editor.value.count { it == '\n' } + 1
    gutter.textContent = (1..n).joinToString("\n")
    gutter.scrollTop = editor.scrollTop
}

private fun insertar(texto: String) {
    // execCommand conserva el historial de deshacer del navegador.
    val ok = document.execCommand("insertText", false, texto)
    if (!ok) {
        val ini = editor.selectionStart ?: 0
        val fin = editor.selectionEnd ?: ini
        editor.value = editor.value.substring(0, ini) + texto + editor.value.substring(fin)
        editor.setSelectionRange(ini + texto.length, ini + texto.length)
    }
    alCambiar()
}

private fun alCambiar() {
    actualizarGutter()
    Resaltado.resaltar(editor, resaltadoPre)
    window.localStorage.setItem(CLAVE_FUENTE, editor.value)
    temporizadorAnalisis?.let { window.clearTimeout(it) }
    temporizadorAnalisis = window.setTimeout({ analizarEnVivo() }, 600)
}

private fun alTeclear(e: KeyboardEvent) {
    if (e.key == "Tab") {
        e.preventDefault()
        insertar("    ")
    } else if ((e.ctrlKey || e.metaKey) && e.key == "Enter") {
        e.preventDefault()
        if (!btnEjecutar.disabled) correr(Modo.EJECUTAR)
    } else if (e.key == "Enter" && !e.ctrlKey && !e.metaKey && !e.shiftKey) {
        // Autoindentado: copia la sangria de la linea y suma 4 tras una llave.
        val pos = editor.selectionStart ?: return
        val antes = editor.value.substring(0, pos)
        val linea = antes.substring(antes.lastIndexOf('\n') + 1)
        val sangria = linea.takeWhile { it == ' ' || it == '\t' }
        val extra = if (linea.trimEnd().endsWith("{")) "    " else ""
        e.preventDefault()
        insertar("\n" + sangria + extra)
    }
}

private fun cargarFuente(texto: String) {
    editor.value = texto
    alCambiar()
}

private fun guardar() {
    val blob = org.w3c.files.Blob(arrayOf<dynamic>(editor.value), org.w3c.files.BlobPropertyBag(type = "text/plain;charset=utf-8"))
    val url: String = js("URL").createObjectURL(blob) as String
    val a = document.createElement("a") as HTMLElement
    a.setAttribute("href", url)
    a.setAttribute("download", "programa.moka")
    document.body?.appendChild(a)
    a.click()
    document.body?.removeChild(a)
    js("URL").revokeObjectURL(url)
}

private fun alElegirArchivo() {
    val archivo = archivoInput.files?.item(0) ?: return
    archivo.asDynamic().text().then({ t: dynamic -> cargarFuente(t as String) })
    archivoInput.value = ""
}

// --------------------------------------------------------------- compartir
// El programa viaja en el hash de la URL (base64url del UTF-8): sin
// servidor ni acortador, el link ES el programa. Suficiente para programas
// de playground; uno enorme se comparte mejor con Guardar/Abrir .moka.
private fun base64UrlDe(texto: String): String {
    val bin: String = js("unescape(encodeURIComponent(texto))")
    return window.btoa(bin).replace("+", "-").replace("/", "_").trimEnd('=')
}

private fun textoDeBase64Url(codigo: String): String? = try {
    val b64 = codigo.replace("-", "+").replace("_", "/")
    val conPad = b64 + "=".repeat((4 - b64.length % 4) % 4)
    val bin = window.atob(conPad)
    js("decodeURIComponent(escape(bin))") as String
} catch (e: Throwable) {
    null
}

private fun compartir() {
    val codificado = base64UrlDe(editor.value)
    window.history.replaceState(null, "", "#$codificado")
    val url = window.location.origin + window.location.pathname + "#" + codificado
    copiarTexto(url)
    ponerEstado("Link copiado al portapapeles")
}

// Que fuente arranca la pagina: un link compartido (el hash) gana una sola
// vez y se consume; si no, lo ultimo editado; si no, el programa inicial.
private fun fuenteInicial(): String {
    val hash = window.location.hash
    if (hash.length > 1) {
        val decodificado = textoDeBase64Url(hash.substring(1))
        if (decodificado != null) {
            window.history.replaceState(null, "", window.location.pathname + window.location.search)
            ponerEstado("Programa cargado del link")
            return decodificado
        }
    }
    return window.localStorage.getItem(CLAVE_FUENTE) ?: PROGRAMA_INICIAL
}

// ------------------------------------------------------------------- tamaño
private fun aplicarTamano() {
    (document.documentElement as? HTMLElement)?.style?.setProperty("--fs", "${tamano}px")
    window.localStorage.setItem(CLAVE_TAMANO, tamano.toString())
    actualizarGutter()
}

private fun cambiarTamano(delta: Int) {
    tamano = (tamano + delta).coerceIn(TAMANO_MIN, TAMANO_MAX)
    aplicarTamano()
}

// --------------------------------------------------------------------- main
fun main() {
    EJEMPLOS.forEachIndexed { i, (nombre, _) ->
        val op = document.createElement("option") as HTMLOptionElement
        op.value = i.toString()
        op.text = nombre
        selEjemplos.appendChild(op)
    }

    btnEjecutar.addEventListener("click", { _ -> correr(Modo.EJECUTAR) })
    btnAnalizar.addEventListener("click", { _ -> correr(Modo.SOLO_ANALISIS) })
    btnDetener.addEventListener("click", { _ -> detener() })
    btnLimpiar.addEventListener("click", { _ -> limpiarConsola() })
    btnGuardar.addEventListener("click", { _ -> guardar() })
    btnCompartir.addEventListener("click", { _ -> compartir() })
    btnAbrir.addEventListener("click", { _ -> archivoInput.click() })
    btnMenos.addEventListener("click", { _ -> cambiarTamano(-1) })
    btnMas.addEventListener("click", { _ -> cambiarTamano(1) })
    archivoInput.addEventListener("change", { _ -> alElegirArchivo() })
    selEjemplos.addEventListener("change", { _ ->
        val i = selEjemplos.value.toIntOrNull()
        if (i != null) cargarFuente(EJEMPLOS[i].second)
        selEjemplos.value = ""
    })

    document.querySelectorAll("nav#tabs button[data-tab]").asList().forEach { n ->
        val b = n as HTMLElement
        b.addEventListener("click", { _ -> mostrarTab(b.asDynamic().dataset.tab as String) })
    }
    document.getElementById("cerrar-ventana")?.addEventListener("click", { _ -> entradaVentana.cerrada = true; VentanaWeb.cerrar() })
    document.getElementById("vista-ast")?.addEventListener("click", { _ ->
        paneles.vistaAst = true
        renderArbol(paneles, ::irAPosicion)
    })
    document.getElementById("vista-parseo")?.addEventListener("click", { _ ->
        paneles.vistaAst = false
        renderArbol(paneles, ::irAPosicion)
    })
    document.getElementById("expandir")?.addEventListener("click", { _ -> expandirArbol(paneles) })
    document.getElementById("contraer")?.addEventListener("click", { _ -> contraerArbol() })
    document.getElementById("copiar-tac")?.addEventListener("click", { _ -> copiarTac(paneles.tac) })

    editor.addEventListener("input", { _ -> alCambiar() })
    editor.addEventListener("scroll", { _ ->
        gutter.scrollTop = editor.scrollTop
        Resaltado.sincronizarScroll(editor, resaltadoPre)
    })
    editor.addEventListener("keydown", { e -> alTeclear(e as KeyboardEvent) })

    fun enviarEntrada() {
        val pedido = entradaPendiente ?: return
        val texto = entradaCampo.value
        entradaCampo.value = ""
        escribirConsola(texto + "\n", null)
        entradaPendiente = null
        pedido.complete(texto)
    }
    btnEnviar.addEventListener("click", { _ -> enviarEntrada() })
    entradaCampo.addEventListener("keydown", { e ->
        if ((e as KeyboardEvent).key == "Enter") {
            e.preventDefault()
            enviarEntrada()
        }
    })

    DivisorWeb.iniciar()
    aplicarTamano()
    editor.value = fuenteInicial()
    alCambiar()
    analizarEnVivo()
}

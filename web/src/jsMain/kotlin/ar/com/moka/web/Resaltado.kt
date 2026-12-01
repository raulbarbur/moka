// ============================================================================
//  Resaltado.kt — Coloreado de sintaxis del editor del playground
// ============================================================================
//  Un <textarea> no puede mostrar colores, asi que el texto visible lo
//  dibuja un <pre> que queda EXACTAMENTE debajo (misma fuente, padding y
//  tabulacion): el textarea queda transparente encima y solo aporta el
//  caret, la seleccion y la edicion. Es el mismo truco de los editores
//  web chicos (react-simple-code-editor y similares).
//
//  Los colores no salen de una regex: se usa el lexer de verdad
//  (AnalizadorLexico), asi el editor ve los mismos tokens que el panel
//  Tokens. Los comentarios el lexer los descarta: se detectan en los
//  huecos entre token y token (// hasta fin de linea, /* */ completo).
// ============================================================================
package ar.com.moka.web

import ar.com.moka.core.lexico.AnalizadorLexico
import kotlinx.browser.document
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLTextAreaElement

object Resaltado {

    // Recolorea el <pre> a partir del texto actual del editor. Corre en
    // cada tecla: lexear un programa de playground son milisegundos.
    fun resaltar(editor: HTMLTextAreaElement, pre: HTMLElement) {
        val fuente = editor.value
        pre.textContent = ""
        val tokens = try {
            AnalizadorLexico().analizar(fuente).tokens
        } catch (e: Throwable) {
            // Si el lexer falla feo, se muestra el texto sin colores.
            pre.appendChild(document.createTextNode(fuente))
            return
        }

        // Posiciones de inicio de cada linea: convierten (linea, columna)
        // de los tokens en indices del texto.
        val inicios = mutableListOf(0)
        fuente.forEachIndexed { i, c -> if (c == '\n') inicios.add(i + 1) }

        fun indiceDe(linea: Int, columna: Int): Int {
            val l = (linea - 1).coerceIn(0, inicios.size - 1)
            val finLinea = if (l + 1 < inicios.size) inicios[l + 1] - 1 else fuente.length
            return (inicios[l] + columna).coerceIn(inicios[l], finLinea)
        }

        var cursor = 0
        for (t in tokens) {
            val ini = indiceDe(t.pos.linea, t.pos.columna)
            // finColumna es inclusivo: el token termina un caracter despues.
            val fin = indiceDe(t.pos.finLinea, t.pos.finColumna + 1)
            if (fin <= cursor) continue
            val desde = maxOf(ini, cursor)
            agregarGap(pre, fuente.substring(cursor, desde))
            agregarSpan(pre, fuente.substring(desde, fin), "c-" + t.categoria.name.lowercase())
            cursor = fin
        }
        agregarGap(pre, fuente.substring(cursor))

        // El textarea muestra siempre un renglon mas tras un \n final; el
        // <pre> tambien lo necesita para que los dos scrolleen igual.
        if (fuente.isEmpty() || fuente.endsWith("\n")) {
            pre.appendChild(document.createTextNode("\n"))
        }
        sincronizarScroll(editor, pre)
    }

    // El <pre> no recibe eventos: su scroll copia al del editor.
    fun sincronizarScroll(editor: HTMLTextAreaElement, pre: HTMLElement) {
        pre.scrollTop = editor.scrollTop
        pre.scrollLeft = editor.scrollLeft
    }

    private fun textoPlano(pre: HTMLElement, texto: String) {
        if (texto.isNotEmpty()) pre.appendChild(document.createTextNode(texto))
    }

    private fun agregarSpan(pre: HTMLElement, texto: String, clase: String) {
        if (texto.isEmpty()) return
        val span = document.createElement("span") as HTMLElement
        span.className = clase
        span.textContent = texto
        pre.appendChild(span)
    }

    // Los huecos entre tokens son espacios y comentarios (el lexer los
    // descarta). Se colorean los comentarios: // hasta el fin de linea y
    // /* */ completo (puede cruzar renglones). Barrido de izquierda a
    // derecha: un // dentro de /* */ no confunde porque el comentario de
    // bloque se consume entero primero.
    private fun agregarGap(pre: HTMLElement, texto: String) {
        var i = 0
        var plano = 0
        while (i < texto.length) {
            if (texto.startsWith("//", i)) {
                val salto = texto.indexOf('\n', i)
                val fin = if (salto < 0) texto.length else salto
                textoPlano(pre, texto.substring(plano, i))
                agregarSpan(pre, texto.substring(i, fin), "c-comentario")
                i = fin
                plano = fin
            } else if (texto.startsWith("/*", i)) {
                val cierre = texto.indexOf("*/", i + 2)
                val fin = if (cierre < 0) texto.length else cierre + 2
                textoPlano(pre, texto.substring(plano, i))
                agregarSpan(pre, texto.substring(i, fin), "c-comentario")
                i = fin
                plano = fin
            } else {
                i++
            }
        }
        textoPlano(pre, texto.substring(plano))
    }
}

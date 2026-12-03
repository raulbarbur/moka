// =======================================================================
//  Grafico.kt - Libreria grafica de Moka, entrega G1 (lienzo)
// =======================================================================
//  La maquina NO dibuja: acumula comandos de dibujo y, cuando el
//  programa llama a mostrar(), emite un CuadroVentana con todos. Cada
//  frente (Compose en la app, <canvas> en la web) los pinta. Es el mismo
//  patron que la consola con estilo (limpiar/color/titulo).
//
//  Convenciones (valen para todos los frentes):
//    - origen (0, 0) arriba a la izquierda; x crece a la derecha, y hacia abajo;
//    - todas las medidas son enteros, en pixeles de la ventana;
//    - texto(x, y, ...) ancla la esquina superior izquierda del texto;
//    - la letra es monoespaciada y cada caracter mide 0.6 x tamano_texto
//      (ancho_texto(c) usa esa misma cuenta, asi se puede centrar).
// =======================================================================
package ar.com.moka.core.ejecucion

// Estado compartido con el frente: el frente marca `cerrada` cuando el
// usuario cierra la ventana y ventana_abierta() pasa a dar falso.
class EntradaVentana {
    var cerrada: Boolean = false

    // G2: entrada. El frente escribe (coordenadas en pixeles de la ventana
    // del programa) y la maquina lee con las funciones mouse_*/tecla_*.
    class Clic(val x: Int, val y: Int, val derecho: Boolean)

    var mouseX: Int = 0
    var mouseY: Int = 0
    val clics: MutableList<Clic> = mutableListOf()
    val teclas: MutableSet<String> = mutableSetOf()
    val escritas: StringBuilder = StringBuilder()

    fun mover(x: Int, y: Int) { mouseX = x; mouseY = y }

    fun clic(x: Int, y: Int, derecho: Boolean) {
        mouseX = x; mouseY = y
        if (clics.size < 32) clics.add(Clic(x, y, derecho))
    }

    fun teclaAbajo(nombre: String) { teclas.add(nombre) }
    fun teclaArriba(nombre: String) { teclas.remove(nombre) }

    fun escribir(texto: String) { if (escritas.length < 64) escritas.append(texto) }

    fun reiniciarEntrada() { clics.clear(); teclas.clear(); escritas.clear() }
}

sealed class ComandoGrafico {
    // Colores como 0xRRGGBB.
    data class Linea(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val color: Int, val grosor: Int) : ComandoGrafico()
    data class Rectangulo(val x: Int, val y: Int, val ancho: Int, val alto: Int, val color: Int, val grosor: Int, val relleno: Boolean) : ComandoGrafico()
    data class Circulo(val x: Int, val y: Int, val radio: Int, val color: Int, val grosor: Int, val relleno: Boolean) : ComandoGrafico()
    data class Triangulo(val x1: Int, val y1: Int, val x2: Int, val y2: Int, val x3: Int, val y3: Int, val color: Int) : ComandoGrafico()
    data class Texto(val x: Int, val y: Int, val texto: String, val color: Int, val tamano: Int) : ComandoGrafico()
}

object ColoresGrafico {
    // Los nombres de la consola mas "negro" (sobre fondo claro hace falta).
    val nombres: List<String> = ColoresConsola.nombres + "negro"
    val lista: String = nombres.joinToString(", ")

    private val tabla = mapOf(
        "rojo" to 0xE53935, "verde" to 0x43A047, "azul" to 0x1E63D6,
        "amarillo" to 0xFDD835, "celeste" to 0x4FC3F7, "magenta" to 0xD81B9B,
        "naranja" to 0xFB8C00, "rosa" to 0xF48FB1, "gris" to 0x808080,
        "blanco" to 0xFFFFFF, "negro" to 0x000000
    )

    fun normalizar(nombre: String): String? {
        val c = nombre.trim().lowercase()
        return if (c in tabla) c else null
    }

    fun rgb(nombre: String): Int? = tabla[nombre.trim().lowercase()]
}

// Firmas de las funciones graficas: n = entero, c = cadena. Las usan el
// semantico (tipos y cantidad de argumentos) y la maquina (nombres).
object FuncionesGraficas {
    enum class Ret { VACIO, BOOLEANO, ENTERO, CADENA }

    class Firma(val params: String, val ret: Ret = Ret.VACIO)

    val firmas: Map<String, Firma> = linkedMapOf(
        "abrir_ventana" to Firma("nnc"),
        "cerrar_ventana" to Firma(""),
        "ventana_abierta" to Firma("", Ret.BOOLEANO),
        "fondo_ventana" to Firma("c"),
        "pincel_color" to Firma("c"),
        "pincel_rgb" to Firma("nnn"),
        "pincel_grosor" to Firma("n"),
        "pincel_texto" to Firma("n"),
        "limpiar_ventana" to Firma(""),
        "dibujar_linea" to Firma("nnnn"),
        "dibujar_rectangulo" to Firma("nnnn"),
        "rellenar_rectangulo" to Firma("nnnn"),
        "dibujar_circulo" to Firma("nnn"),
        "rellenar_circulo" to Firma("nnn"),
        "rellenar_triangulo" to Firma("nnnnnn"),
        "dibujar_texto" to Firma("nnc"),
        "ancho_texto" to Firma("c", Ret.ENTERO),
        "mostrar_ventana" to Firma(""),
        // G2: entrada por consulta (polling).
        "mouse_x" to Firma("", Ret.ENTERO),
        "mouse_y" to Firma("", Ret.ENTERO),
        "mouse_clic_izquierdo" to Firma("", Ret.BOOLEANO),
        "mouse_clic_derecho" to Firma("", Ret.BOOLEANO),
        "ultimo_clic_x" to Firma("", Ret.ENTERO),
        "ultimo_clic_y" to Firma("", Ret.ENTERO),
        "tecla_presionada" to Firma("c", Ret.BOOLEANO),
        "tecla_escrita" to Firma("", Ret.CADENA),
        // G2: botones (se dibujan y se consultan por nombre).
        "dibujar_boton" to Firma("cnnnnc"),
        "boton_clic" to Firma("c", Ret.BOOLEANO)
    )

    // Funciones cuyo argumento (indice) es un nombre de color.
    val argumentoColor: Map<String, Int> = mapOf("fondo_ventana" to 0, "pincel_color" to 0)

    fun esGrafica(nombre: String): Boolean = nombre in firmas
}

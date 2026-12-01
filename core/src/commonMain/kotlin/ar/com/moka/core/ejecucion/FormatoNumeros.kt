// =======================================================================
//  FormatoNumeros.kt — Texto de un Double igual en JVM, Android y JS
// =======================================================================
//  Double.toString difiere entre plataformas: Java escribe "1.0E-5" y
//  "1.23456785E7"; JavaScript escribe "0.00001" y "12345678.5". Moka tiene
//  que mostrar lo mismo en todos lados, asi que se toman los digitos que
//  da la plataforma (el camino mas corto que reconstruye el numero) y se
//  les da el formato de Java: decimal plano entre 1e-3 y 1e7 (sin incluir
//  este), notacion cientifica "d.dddE±n" fuera de ese rango.
// =======================================================================
package ar.com.moka.core.ejecucion

fun textoDouble(d: Double): String {
    if (d.isNaN()) return "NaN"
    if (d.isInfinite()) return if (d > 0) "Infinity" else "-Infinity"
    if (d == 0.0) return if (1.0 / d < 0) "-0.0" else "0.0"

    val crudo = d.toString()
    val negativo = crudo.startsWith("-")
    val cuerpo = if (negativo) crudo.substring(1) else crudo
    val posE = cuerpo.indexOfFirst { it == 'E' || it == 'e' }
    val mantisa = if (posE >= 0) cuerpo.substring(0, posE) else cuerpo
    val exponente = if (posE >= 0) cuerpo.substring(posE + 1).removePrefix("+").toInt() else 0
    val punto = mantisa.indexOf('.')
    val parteEntera = if (punto >= 0) mantisa.substring(0, punto) else mantisa
    val parteFrac = if (punto >= 0) mantisa.substring(punto + 1) else ""

    // valor = 0.DIGITOS * 10^posPunto
    var digitos = parteEntera + parteFrac
    var posPunto = parteEntera.length + exponente
    while (digitos.length > 1 && digitos[0] == '0') {
        digitos = digitos.substring(1)
        posPunto--
    }
    digitos = digitos.trimEnd('0')
    if (digitos.isEmpty()) digitos = "0"

    val e10 = posPunto - 1
    val texto = if (e10 in -3..6) {
        when {
            posPunto <= 0 -> "0." + "0".repeat(-posPunto) + digitos
            posPunto >= digitos.length -> digitos + "0".repeat(posPunto - digitos.length) + ".0"
            else -> digitos.substring(0, posPunto) + "." + digitos.substring(posPunto)
        }
    } else {
        val resto = if (digitos.length > 1) digitos.substring(1) else "0"
        digitos.substring(0, 1) + "." + resto + "E" + e10
    }
    return if (negativo) "-$texto" else texto
}

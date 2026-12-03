// =======================================================================
//  VentanaGrafica.kt - La ventana de la libreria grafica de Moka (G1)
// =======================================================================
//  Cuando un programa llama a abrir_ventana(...), el taller muestra esta
//  ventana encima de todo, con barra de titulo y boton Cerrar. Pinta el
//  ultimo cuadro que emitio mostrar_ventana() (EstadoWorkbench.ventana).
//
//  Convenciones (las mismas que el playground web):
//    - origen (0, 0) arriba a la izquierda, medidas en pixeles de la
//      ventana; si la pantalla es mas chica, la ventana se achica entera
//      (proporcional) para que entre;
//    - la letra es monoespaciada y cada caracter ocupa 0.6 x tamano; se
//      dibuja caracter a caracter para coincidir con ancho_texto().
//  Cerrar la ventana hace falso a ventana_abierta() y el programa sale
//  de su bucle cuando quiere.
// =======================================================================
package ar.com.moka.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import ar.com.moka.app.estado.VentanaUi
import ar.com.moka.core.ejecucion.ComandoGrafico
import ar.com.moka.core.ejecucion.EntradaVentana
import androidx.compose.foundation.focusable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed

private fun colorDe(rgb: Int): Color = Color(0xFF000000.toInt() or (rgb and 0xFFFFFF))

@Composable
fun VentanaGrafica(ventana: VentanaUi, entrada: EntradaVentana, alCerrar: () -> Unit) {
    val foco = remember { FocusRequester() }
    // Pantalla completa: la ventana ocupa todo el espacio y se agranda (ademas de achicarse) para llenarlo.
    var completa by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(
        Modifier.fillMaxSize()
            .focusRequester(foco)
            .focusable()
            .onKeyEvent { ev -> teclado(entrada, ev) }
            .background(Color.Black.copy(alpha = 0.5f))
            // La ventana es modal: los toques fuera de ella no llegan al taller.
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(if (completa) 0.dp else 16.dp), contentAlignment = Alignment.Center) {
            val densidad = LocalDensity.current
            // Espacio para la barra de titulo (unos 48.dp).
            val libreAncho = maxWidth
            val libreAlto = maxHeight - 56.dp
            val escala = minOf(if (completa) 100f else 1f, libreAncho.value / ventana.ancho, libreAlto.value / ventana.alto).coerceAtLeast(0.05f)
            val ancho = (ventana.ancho * escala).dp
            val alto = (ventana.alto * escala).dp
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), MaterialTheme.shapes.small)
            ) {
                Column {
                    Row(
                        Modifier.size(width = ancho, height = 44.dp).padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            ventana.titulo + "  (" + ventana.ancho + " x " + ventana.alto + ")",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { completa = !completa }) { Text(if (completa) "Salir de pantalla completa" else "Pantalla completa") }
                        TextButton(onClick = alCerrar) { Text("Cerrar") }
                    }
                    Lienzo(ventana, escala * densidad.density, entrada, Modifier.size(ancho, alto))
                }
            }
        }
    }
}

// k = pixeles de pantalla por pixel de la ventana del programa.
@Composable
private fun Lienzo(ventana: VentanaUi, k: Float, entrada: EntradaVentana, modifier: Modifier) {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    // `cuadros` se lee para que Compose repinte cuando llega un cuadro nuevo.
    val cuadro = ventana.cuadros
    Canvas(modifier.pointerInput(k) { capturarPunteros(entrada, k) }) {
        drawRect(colorDe(ventana.fondo))
        for (c in ventana.comandos) pintar(c, k, medidor, densidad.run { { px: Float -> px.toSp() } })
        if (cuadro < 0) drawRect(Color.Transparent)
    }
}

// Mouse y toque -> EntradaVentana, en pixeles de la ventana del programa.
// Mouse: boton izquierdo / derecho al apretar. Toque: tap = clic izquierdo y
// pulsacion larga (mas de 400 ms) = clic derecho, para poner banderas.
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.capturarPunteros(entrada: EntradaVentana, k: Float) {
    awaitPointerEventScope {
        var tocoDesde = -1L
        while (true) {
            val ev = awaitPointerEvent()
            val cambio = ev.changes.firstOrNull() ?: continue
            val x = (cambio.position.x / k).toInt()
            val y = (cambio.position.y / k).toInt()
            entrada.mover(x, y)
            val esMouse = cambio.type == PointerType.Mouse
            when (ev.type) {
                PointerEventType.Press -> {
                    if (esMouse) entrada.clic(x, y, ev.buttons.isSecondaryPressed)
                    else tocoDesde = cambio.uptimeMillis
                }
                PointerEventType.Release -> if (!esMouse && tocoDesde >= 0) {
                    entrada.clic(x, y, cambio.uptimeMillis - tocoDesde >= 400)
                    tocoDesde = -1L
                }
                else -> {}
            }
        }
    }
}

private fun nombreTecla(tecla: Key): String? = when (tecla) {
    Key.DirectionLeft -> "izquierda"
    Key.DirectionRight -> "derecha"
    Key.DirectionUp -> "arriba"
    Key.DirectionDown -> "abajo"
    Key.Spacebar -> "espacio"
    Key.Enter -> "enter"
    Key.Escape -> "escape"
    Key.Backspace -> "borrar"
    else -> tecla.toString().substringAfter("Key: ", "").takeIf { it.length == 1 }?.lowercase()
}

private fun teclado(entrada: EntradaVentana, ev: KeyEvent): Boolean {
    val nombre = nombreTecla(ev.key) ?: return false
    when (ev.type) {
        KeyEventType.KeyDown -> {
            entrada.teclaAbajo(nombre)
            val cp = ev.utf16CodePoint
            if (cp >= 32 && cp != 127) entrada.escribir(cp.toChar().toString())
            else if (nombre == "borrar") entrada.escribir("\b")
        }
        KeyEventType.KeyUp -> entrada.teclaArriba(nombre)
    }
    return true
}

private fun DrawScope.pintar(
    c: ComandoGrafico, k: Float, medidor: TextMeasurer, aSp: (Float) -> androidx.compose.ui.unit.TextUnit
) {
    when (c) {
        is ComandoGrafico.Linea -> drawLine(
            colorDe(c.color), Offset(c.x1 * k, c.y1 * k), Offset(c.x2 * k, c.y2 * k), strokeWidth = c.grosor * k
        )
        is ComandoGrafico.Rectangulo -> drawRect(
            colorDe(c.color), Offset(c.x * k, c.y * k), Size(c.ancho * k, c.alto * k),
            style = if (c.relleno) Fill else Stroke(width = c.grosor * k)
        )
        is ComandoGrafico.Circulo -> drawCircle(
            colorDe(c.color), c.radio * k, Offset(c.x * k, c.y * k),
            style = if (c.relleno) Fill else Stroke(width = c.grosor * k)
        )
        is ComandoGrafico.Triangulo -> drawPath(
            Path().apply {
                moveTo(c.x1 * k, c.y1 * k); lineTo(c.x2 * k, c.y2 * k); lineTo(c.x3 * k, c.y3 * k); close()
            },
            colorDe(c.color)
        )
        is ComandoGrafico.Texto -> {
            val estilo = TextStyle(color = colorDe(c.color), fontFamily = FontFamily.Monospace, fontSize = aSp(c.tamano * k))
            val paso = c.tamano * 0.6f * k
            for (i in c.texto.indices) {
                val letra = c.texto[i].toString()
                val ancho = medidor.measure(letra, estilo).size.width
                drawText(medidor, letra, Offset(c.x * k + paso * i + (paso - ancho) / 2f, c.y * k), estilo)
            }
        }
    }
}

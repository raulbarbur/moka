@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
package ar.com.moka.app.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import ar.com.moka.app.estado.VentanaUi
import ar.com.moka.core.ejecucion.ComandoGrafico
import ar.com.moka.core.ejecucion.EntradaVentana
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VentanaEntradaTest {
    @Test
    fun clicsDeMouseLlegan() {
        val entrada = EntradaVentana()
        val v = VentanaUi(400, 300, "t", 0, listOf(ComandoGrafico.Rectangulo(10, 10, 100, 100, 0xFF0000, 1, true)), 1)
        val scene = ImageComposeScene(900, 700, Density(1f)) { androidx.compose.material3.MaterialTheme(colorScheme = esquemaOscuroMoka()) { VentanaGrafica(v, entrada) {} } }
        scene.render()
        // ventana 400x300 centrada: canvas empieza cerca de (250, ~...)
        scene.sendPointerEvent(PointerEventType.Move, Offset(450f, 300f))
        scene.sendPointerEvent(PointerEventType.Press, Offset(450f, 300f), buttons = androidx.compose.ui.input.pointer.PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Release, Offset(450f, 300f), button = PointerButton.Primary)
        scene.sendPointerEvent(PointerEventType.Press, Offset(460f, 310f), buttons = androidx.compose.ui.input.pointer.PointerButtons(isSecondaryPressed = true), button = PointerButton.Secondary)
        scene.sendPointerEvent(PointerEventType.Release, Offset(460f, 310f), button = PointerButton.Secondary)
        scene.render()
        assertEquals(2, entrada.clics.size)
        assertTrue(!entrada.clics[0].derecho && entrada.clics[1].derecho)
    }
}

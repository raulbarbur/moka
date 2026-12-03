// ============================================================================
//  GraficoTest.kt - Libreria grafica, entrega G1 (lienzo)
// ============================================================================
//  Cubre: eventos de ventana y cuadro, estado del pincel, ancho_texto,
//  ventana_abierta con cierre del usuario, errores EJE-011/012/013/014 y
//  los de compilacion SEM-007 / SEM-070 / SEM-071.
// ============================================================================
package ar.com.moka.core.ejecucion

import ar.com.moka.core.generado.MokaLexer
import ar.com.moka.core.generado.MokaParser
import ar.com.moka.core.semantico.AnalizadorSemantico
import ar.com.moka.core.semantico.Diagnostico
import ar.com.moka.core.semantico.Severidad
import ar.com.moka.core.sintactico.ConstructorAst
import ar.com.moka.core.tac.GeneradorTac
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.antlr.v4.kotlinruntime.CharStreams
import org.antlr.v4.kotlinruntime.CommonTokenStream

class GraficoTest {

    private fun ejecutar(fuente: String, config: ConfigEjecucion = ConfigEjecucion()): List<EventoEjecucion> {
        val ast = ConstructorAst.construir(MokaParser(CommonTokenStream(MokaLexer(CharStreams.fromString(fuente)))).programa())
        val sem = AnalizadorSemantico.analizar(ast)
        val errores = sem.diagnosticos.filter { it.severidad == Severidad.ERROR }
        assertTrue(errores.isEmpty(), "Errores semanticos inesperados: ${errores.map { it.codigo + ": " + it.mensaje }}")
        val tac = GeneradorTac.generar(ast, sem)
        return runBlocking { MaquinaTac(tac, ConsolaDePrueba(), config).ejecutar().toList() }
    }

    private fun diagnosticosDe(fuente: String): List<Diagnostico> {
        val ast = ConstructorAst.construir(MokaParser(CommonTokenStream(MokaLexer(CharStreams.fromString(fuente)))).programa())
        return AnalizadorSemantico.analizar(ast).diagnosticos
    }

    private fun error(eventos: List<EventoEjecucion>) =
        eventos.filterIsInstance<EventoEjecucion.ErrorEjecucion>().firstOrNull()

    @Test
    fun abrirVentanaYMostrarEmitenEventos() {
        val ev = ejecutar("""
            abrir_ventana(300, 200, "prueba");
            fondo_ventana("negro");
            pincel_color("rojo");
            rellenar_rectangulo(10, 20, 30, 40);
            pincel_rgb(0, 128, 255);
            pincel_grosor(3);
            dibujar_linea(0, 0, 100, 50);
            dibujar_circulo(50, 60, 10);
            dibujar_texto(5, 6, "hola");
            mostrar_ventana();
        """.trimIndent())
        val abierta = ev.filterIsInstance<EventoEjecucion.VentanaAbierta>().single()
        assertEquals(EventoEjecucion.VentanaAbierta(300, 200, "prueba"), abierta)
        val cuadro = ev.filterIsInstance<EventoEjecucion.CuadroVentana>().single()
        assertEquals(0x000000, cuadro.fondo)
        assertEquals(
            listOf(
                ComandoGrafico.Rectangulo(10, 20, 30, 40, 0xE53935, 1, true),
                ComandoGrafico.Linea(0, 0, 100, 50, 0x0080FF, 3),
                ComandoGrafico.Circulo(50, 60, 10, 0x0080FF, 3, false),
                ComandoGrafico.Texto(5, 6, "hola", 0x0080FF, 16)
            ),
            cuadro.comandos
        )
        assertIs<EventoEjecucion.Fin>(ev.last())
    }

    @Test
    fun limpiarVentanaVaciaElCuadro() {
        val ev = ejecutar("""
            abrir_ventana(100, 100, "x");
            dibujar_circulo(10, 10, 5);
            limpiar_ventana();
            dibujar_linea(0, 0, 1, 1);
            mostrar_ventana();
        """.trimIndent())
        val cuadro = ev.filterIsInstance<EventoEjecucion.CuadroVentana>().single()
        assertEquals(1, cuadro.comandos.size)
    }

    @Test
    fun anchoTextoUsaLaLetraMonoespaciada() {
        val ev = ejecutar("""
            abrir_ventana(100, 100, "x");
            pincel_texto(20);
            imprimir(a_cadena(ancho_texto("abcde")));
        """.trimIndent())
        // 5 caracteres * 20 * 0.6 = 60
        assertEquals("60\n", ev.filterIsInstance<EventoEjecucion.Salida>().joinToString("") { it.texto })
    }

    @Test
    fun ventanaAbiertaSeApagaCuandoElUsuarioLaCierra() {
        val config = ConfigEjecucion()
        val ev = ejecutar("""
            abrir_ventana(100, 100, "x");
            entero cuadros = 0;
            mientras (ventana_abierta() y cuadros < 3) {
                mostrar_ventana();
                cuadros = cuadros + 1;
            }
            imprimir(a_cadena(cuadros));
            cerrar_ventana();
        """.trimIndent(), config)
        assertEquals(3, ev.filterIsInstance<EventoEjecucion.CuadroVentana>().size)
        assertEquals("3\n", ev.filterIsInstance<EventoEjecucion.Salida>().joinToString("") { it.texto })
        assertTrue(ev.any { it is EventoEjecucion.VentanaCerrada })

    }

    @Test
    fun alCerrarElUsuarioElBucleTermina() {
        val config = ConfigEjecucion()
        val ast = ConstructorAst.construir(MokaParser(CommonTokenStream(MokaLexer(CharStreams.fromString("""
            abrir_ventana(100, 100, "x");
            mientras (ventana_abierta()) { mostrar_ventana(); }
            imprimir("fin");
        """.trimIndent())))).programa())
        val tac = GeneradorTac.generar(ast, AnalizadorSemantico.analizar(ast))
        val eventos = runBlocking {
            val acumulado = mutableListOf<EventoEjecucion>()
            MaquinaTac(tac, ConsolaDePrueba(), config).ejecutar().collect {
                acumulado.add(it)
                // El usuario cierra la ventana al ver el segundo cuadro.
                if (it is EventoEjecucion.CuadroVentana && acumulado.count { e -> e is EventoEjecucion.CuadroVentana } == 2) {
                    config.ventana.cerrada = true
                }
            }
            acumulado
        }
        assertEquals(2, eventos.count { it is EventoEjecucion.CuadroVentana })
        assertEquals("fin\n", eventos.filterIsInstance<EventoEjecucion.Salida>().joinToString("") { it.texto })
    }

    @Test
    fun dibujarSinVentanaDaEje011() {
        val e = error(ejecutar("""dibujar_linea(0, 0, 1, 1);"""))
        assertEquals("EJE-011", e?.diagnostico?.codigo)
    }

    @Test
    fun ventanaFueraDeRangoDaEje013() {
        val e = error(ejecutar("""abrir_ventana(10, 100, "x");"""))
        assertEquals("EJE-013", e?.diagnostico?.codigo)
    }

    @Test
    fun rgbFueraDeRangoDaEje014() {
        val e = error(ejecutar("""pincel_rgb(256, 0, 0);"""))
        assertEquals("EJE-014", e?.diagnostico?.codigo)
    }

    @Test
    fun colorDesconocidoEnEjecucionDaEje009() {
        val e = error(ejecutar("""
            cadena c = "fucsia";
            pincel_color(c);
        """.trimIndent()))
        assertEquals("EJE-009", e?.diagnostico?.codigo)
    }

    @Test
    fun demasiadasFigurasSinLimpiarDaEje012() {
        val e = error(ejecutar("""
            abrir_ventana(100, 100, "x");
            para (entero i = 0; i < 20001; i = i + 1) { punto(); }
        """.trimIndent().replace("punto();", "dibujar_linea(0, 0, 1, 1);")))
        assertEquals("EJE-012", e?.diagnostico?.codigo)
    }

    @Test
    fun errorDeCantidadDeArgumentos() {
        val d = diagnosticosDe("""dibujar_linea(1, 2, 3);""")
        assertTrue(d.any { it.codigo == "SEM-007" }, "$d")
    }

    @Test
    fun errorDeTipoDeArgumento() {
        val d = diagnosticosDe("""dibujar_circulo(10, 10, "grande");""")
        assertTrue(d.any { it.codigo == "SEM-070" }, "$d")
        val f = diagnosticosDe("""dibujar_circulo(10, 10, 2.5);""")
        assertTrue(f.any { it.codigo == "SEM-070" }, "$f")
    }

    @Test
    fun colorLiteralDesconocidoDaSem071() {
        val d = diagnosticosDe("""pincel_color("fucsia");""")
        assertTrue(d.any { it.codigo == "SEM-071" }, "$d")
        assertTrue(diagnosticosDe("""pincel_color("negro"); fondo_ventana("blanco");""").none { it.severidad == Severidad.ERROR })
    }

    // ---- ejemplos del repo ----

    private fun ejemplo(nombre: String): String {
        var dir = java.io.File(System.getProperty("user.dir"))
        while (!java.io.File(dir, "ejemplos/$nombre").exists()) dir = dir.parentFile ?: error("no se encontro ejemplos/$nombre")
        return java.io.File(dir, "ejemplos/$nombre").readText()
    }

    @Test
    fun ejemploFormasDibujaUnCuadro() {
        val ev = ejecutar(ejemplo("grafico-formas.moka"))
        val cuadro = ev.filterIsInstance<EventoEjecucion.CuadroVentana>().single()
        assertEquals(0x000000, cuadro.fondo)
        assertEquals(7, cuadro.comandos.size)
        assertIs<EventoEjecucion.Fin>(ev.last())
    }

    @Test
    fun ejemploTableroTiene64CasillasYRotulos() {
        val ev = ejecutar(ejemplo("grafico-tablero.moka"))
        val cuadro = ev.filterIsInstance<EventoEjecucion.CuadroVentana>().single()
        assertEquals(64, cuadro.comandos.count { it is ComandoGrafico.Rectangulo })
        assertEquals(16, cuadro.comandos.count { it is ComandoGrafico.Texto })
    }

    @Test
    fun ejemploPelotaAnimaYTerminaAlCerrar() {
        val config = ConfigEjecucion()
        val src = ejemplo("grafico-pelota.moka")
        val ast = ConstructorAst.construir(MokaParser(CommonTokenStream(MokaLexer(CharStreams.fromString(src)))).programa())
        val sem = AnalizadorSemantico.analizar(ast)
        assertTrue(sem.diagnosticos.none { it.severidad == Severidad.ERROR }, "${sem.diagnosticos}")
        val tac = GeneradorTac.generar(ast, sem)
        val eventos = runBlocking {
            val acc = mutableListOf<EventoEjecucion>()
            MaquinaTac(tac, ConsolaDePrueba(), config).ejecutar().collect {
                acc.add(it)
                if (it is EventoEjecucion.CuadroVentana && acc.count { e -> e is EventoEjecucion.CuadroVentana } == 200) config.ventana.cerrada = true
            }
            acc
        }
        val cuadros = eventos.filterIsInstance<EventoEjecucion.CuadroVentana>()
        assertEquals(200, cuadros.size)
        // la pelota rebota: nunca sale de la ventana
        for (c in cuadros) {
            val circ = c.comandos.filterIsInstance<ComandoGrafico.Circulo>().single()
            assertTrue(circ.x in 0..400 && circ.y in 0..300, "$circ")
        }
        assertTrue(eventos.filterIsInstance<EventoEjecucion.Salida>().joinToString("") { it.texto }.startsWith("Fin"))
    }

    // ---- G2: entrada ----

    // Corre un programa y, tras cada cuadro mostrado, deja que el guion
    // escriba en la entrada (como lo haria el frente). Cierra al llegar a `hasta`.
    private fun jugar(src: String, hasta: Int, guion: (Int, EntradaVentana) -> Unit): List<EventoEjecucion.CuadroVentana> {
        val config = ConfigEjecucion()
        val ast = ConstructorAst.construir(MokaParser(CommonTokenStream(MokaLexer(CharStreams.fromString(src)))).programa())
        val sem = AnalizadorSemantico.analizar(ast)
        assertTrue(sem.diagnosticos.none { it.severidad == Severidad.ERROR }, "${sem.diagnosticos}")
        val tac = GeneradorTac.generar(ast, sem)
        val cuadros = mutableListOf<EventoEjecucion.CuadroVentana>()
        runBlocking {
            MaquinaTac(tac, ConsolaDePrueba(), config).ejecutar().collect {
                if (it is EventoEjecucion.CuadroVentana) {
                    cuadros.add(it)
                    guion(cuadros.size, config.ventana)
                    if (cuadros.size >= hasta) config.ventana.cerrada = true
                }
            }
        }
        return cuadros
    }

    private fun textos(c: EventoEjecucion.CuadroVentana) = c.comandos.filterIsInstance<ComandoGrafico.Texto>().map { it.texto }

    @Test
    fun clicsSeGastanAlConsultarlos() {
        val cuadros = jugar("""
            abrir_ventana(200, 200, "t");
            mientras (ventana_abierta()) {
                limpiar_ventana();
                si (mouse_clic_izquierdo()) { dibujar_texto(ultimo_clic_x(), ultimo_clic_y(), "izq"); }
                si (mouse_clic_derecho()) { dibujar_texto(1, 1, "der"); }
                dibujar_texto(0, 0, a_cadena(mouse_x()) + "," + a_cadena(mouse_y()));
                mostrar_ventana();
            }
        """.trimIndent(), 4) { n, e ->
            if (n == 1) { e.clic(30, 40, false); e.clic(5, 6, true) }
            if (n == 2) e.mover(77, 88)
        }
        assertEquals(listOf("0,0"), textos(cuadros[0]))
        assertEquals(listOf("izq", "der", "5,6"), textos(cuadros[1]))
        assertEquals(30, cuadros[1].comandos.filterIsInstance<ComandoGrafico.Texto>().first().x)
        assertEquals(listOf("77,88"), textos(cuadros[2]))   // los clics ya se gastaron
    }

    @Test
    fun teclasYTextoEscrito() {
        val cuadros = jugar("""
            abrir_ventana(200, 200, "t");
            mientras (ventana_abierta()) {
                limpiar_ventana();
                si (tecla_presionada("izquierda")) { dibujar_texto(0, 0, "IZQ"); }
                si (tecla_presionada("A")) { dibujar_texto(0, 20, "A"); }
                dibujar_texto(0, 40, "[" + tecla_escrita() + "]");
                mostrar_ventana();
            }
        """.trimIndent(), 3) { n, e ->
            if (n == 1) { e.teclaAbajo("izquierda"); e.teclaAbajo("a"); e.escribir("ho"); e.escribir("la") }
            if (n == 2) e.teclaArriba("izquierda")
        }
        assertEquals(listOf("[]"), textos(cuadros[0]))
        assertEquals(listOf("IZQ", "A", "[hola]"), textos(cuadros[1]))
        assertEquals(listOf("A", "[]"), textos(cuadros[2]))
    }

    @Test
    fun botonSeDibujaYDetectaClicDentro() {
        val cuadros = jugar("""
            abrir_ventana(200, 200, "t");
            entero veces = 0;
            mientras (ventana_abierta()) {
                limpiar_ventana();
                dibujar_boton("ok", 10, 10, 80, 30, "OK");
                si (boton_clic("ok")) { veces++; }
                dibujar_texto(0, 100, a_cadena(veces));
                mostrar_ventana();
            }
        """.trimIndent(), 4) { n, e ->
            if (n == 1) e.clic(150, 150, false)      // fuera: no cuenta
            if (n == 2) e.clic(20, 20, true)         // derecho: no cuenta
            if (n == 3) e.clic(20, 20, false)        // dentro: cuenta
        }
        assertTrue(cuadros[0].comandos.count { it is ComandoGrafico.Rectangulo } == 2)
        assertEquals(listOf("OK", "0"), textos(cuadros[1]))
        assertEquals(listOf("OK", "0"), textos(cuadros[2]))
        assertEquals(listOf("OK", "1"), textos(cuadros[3]))
    }

    @Test
    fun faltaVentanaEnEntradaDaEje011() {
        val ev = ejecutar("dibujar_boton(\"a\", 1, 1, 10, 10, \"b\");")
        assertEquals("EJE-011", error(ev)?.diagnostico?.codigo)
    }

    @Test
    fun tipoErroneoEnTeclaDaSem070() {
        assertTrue(diagnosticosDe("abrir_ventana(100, 100, \"t\"); booleano b = tecla_presionada(5);").any { it.codigo == "SEM-070" })
    }

    @Test
    fun buscaminasGraficoJuegaHastaTerminar() {
        val src = ejemplo("grafico-buscaminas.moka")
        // Clic derecho (bandera) en la casilla (0,0), luego izquierdo en todas, una por cuadro.
        fun cx(c: Int) = 24 + c * 44 + 20
        fun cy(f: Int) = 96 + f * 44 + 20
        val cuadros = jugar(src, 90) { n, e ->
            if (n == 1) e.clic(cx(0), cy(0), true)
            if (n in 3..66) { val p = n - 3; e.clic(cx(p % 8), cy(p / 8), false) }
            if (n == 80) e.clic(300, 28, false)        // boton Nueva
        }
        assertTrue(cuadros[0].comandos.none { it is ComandoGrafico.Triangulo })
        assertTrue(cuadros[1].comandos.any { it is ComandoGrafico.Triangulo }, "la bandera no se dibujo")
        assertTrue(textos(cuadros[1]).any { it == "Banderas: 1 de 10" })
        val fin = cuadros[75]
        assertTrue(textos(fin).any { it.startsWith("Perdiste") || it.startsWith("Ganaste") }, "no termino: ${textos(fin)}")
        assertTrue(textos(cuadros.last()).none { it.startsWith("Perdiste") || it.startsWith("Ganaste") }, "Nueva no reinicio")
    }

    // Fix 11: el limite anti-bucles cuenta cuadruplas desde la ultima cesion
    // (mostrar_ventana), asi una partida larga no muere con EJE-007.
    @Test
    fun sesionLargaConVentanaNoTocaElLimite() {
        val ev = ejecutar("""
            abrir_ventana(100, 100, "juego");
            entero cuadros = 0;
            mientras (cuadros < 400) {
                pincel_color("rojo");
                rellenar_rectangulo(cuadros, 0, 10, 10);
                cuadros = cuadros + 1;
                mostrar_ventana();
            }
        """.trimIndent(), config = ConfigEjecucion(limiteCuadruplas = 500))
        assertTrue(error(ev) == null, "No debia haber error: ${error(ev)?.diagnostico?.mensaje}")
        val fin = ev.filterIsInstance<EventoEjecucion.Fin>().single()
        assertTrue(fin.cuadruplasEjecutadas > 500, "La sesion debia superar el limite en total: ${fin.cuadruplasEjecutadas}")
        assertEquals(400, ev.filterIsInstance<EventoEjecucion.CuadroVentana>().size)
    }

    @Test
    fun bucleSinCederConVentanaSigueCortando() {
        val ev = ejecutar("""
            abrir_ventana(100, 100, "colgado");
            mientras (verdadero) {
                entero x = 1;
            }
        """.trimIndent(), config = ConfigEjecucion(limiteCuadruplas = 500))
        assertEquals("EJE-007", error(ev)?.diagnostico?.codigo)
    }
}

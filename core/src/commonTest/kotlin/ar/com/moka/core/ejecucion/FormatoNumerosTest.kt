package ar.com.moka.core.ejecucion

import kotlin.test.Test
import kotlin.test.assertEquals

class FormatoNumerosTest {
    @Test fun decimalesPlanos() {
        assertEquals("0.5", textoDouble(0.5))
        assertEquals("1.5", textoDouble(1.5))
        assertEquals("-2.25", textoDouble(-2.25))
        assertEquals("3.14159", textoDouble(3.14159))
        assertEquals("0.001", textoDouble(0.001))
        assertEquals("1234567.5", textoDouble(1234567.5))
        assertEquals("100.25", textoDouble(100.25))
        assertEquals("0.30000000000000004", textoDouble(0.1 + 0.2))
    }

    @Test fun enterosExactosLlevanPuntoCero() {
        assertEquals("2.0", textoDouble(2.0))
        assertEquals("120.0", textoDouble(120.0))
        assertEquals("0.0", textoDouble(0.0))
    }

    @Test fun notacionCientificaComoJava() {
        assertEquals("1.0E-5", textoDouble(0.00001))
        assertEquals("1.5E-4", textoDouble(0.00015))
        assertEquals("1.23456785E7", textoDouble(12345678.5))
        assertEquals("1.0E7", textoDouble(1e7))
        assertEquals("1.0E21", textoDouble(1e21))
        assertEquals("-2.5E10", textoDouble(-2.5e10))
    }

    @Test fun especiales() {
        assertEquals("NaN", textoDouble(Double.NaN))
        assertEquals("Infinity", textoDouble(Double.POSITIVE_INFINITY))
        assertEquals("-Infinity", textoDouble(Double.NEGATIVE_INFINITY))
    }
}

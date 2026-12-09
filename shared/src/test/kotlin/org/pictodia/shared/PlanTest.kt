package org.pictodia.shared

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanTest {
    private val desayuno = Actividad("1", "Desayunar", 8 * 60, 8 * 60 + 30, imagenAsset = "img_1")
    private val cole = Actividad("2", "Cole", 9 * 60, 14 * 60, imagenAsset = "img_2")
    private val parque = Actividad("3", "Parque", 11 * 60, 12 * 60, imagenAsset = "img_3")
    private val medico = Actividad("4", "Médico", 10 * 60, 11 * 60, imagenAsset = "img_4")

    // 2026-12-07 es lunes; 2026-12-12 es sábado.
    private val lunes = LocalDate.of(2026, 12, 7)
    private val sabado = LocalDate.of(2026, 12, 12)

    private val agenda = Agenda()
        .conDia(Dia.LUNES, listOf(cole, desayuno))
        .conDia(Dia.SABADO, listOf(parque))
        .copy(excepciones = mapOf("2026-12-14" to listOf(medico)))

    @Test fun actualYSiguiente() {
        val plan = agenda.planPara(lunes)
        assertEquals("Desayunar", plan.actual(8 * 60 + 10)?.texto)
        assertEquals("Cole", plan.siguiente(8 * 60 + 10)?.texto)
        assertNull(plan.actual(8 * 60 + 45)) // hueco libre
    }

    @Test fun diaDeLaSemana() {
        assertEquals(Dia.LUNES, Dia.de(lunes))
        assertEquals(Dia.SABADO, Dia.de(sabado))
        assertEquals(listOf("Parque"), agenda.planPara(sabado).actividades.map { it.texto })
        assertTrue(agenda.planPara(lunes.plusDays(1)).actividades.isEmpty()) // martes vacío
    }

    @Test fun excepcionGanaAPlantilla() {
        val otroLunes = LocalDate.of(2026, 12, 14)
        assertEquals(listOf("Médico"), agenda.planPara(otroLunes).actividades.map { it.texto })
    }

    @Test fun limpiaExcepcionesPasadas() {
        assertTrue(agenda.sinExcepcionesAntiguas(LocalDate.of(2026, 12, 15)).excepciones.isEmpty())
        assertEquals(1, agenda.sinExcepcionesAntiguas(lunes).excepciones.size)
    }

    @Test fun idaYVueltaJson() {
        assertEquals(agenda, Agenda.desdeJson(agenda.aJson()))
    }

    @Test fun archivoConImagenes() {
        val imagenes = mapOf("img_1" to byteArrayOf(1, 2, 3), "img_99" to byteArrayOf(9))
        val archivo = ArchivoAgenda.desdeJson(ArchivoAgenda.crear(agenda, imagenes).aJson())
        assertEquals(agenda, archivo.agenda)
        assertEquals(setOf("img_1"), archivo.imagenes.keys) // img_99 no se usa: fuera
        assertContentEquals(byteArrayOf(1, 2, 3), archivo.imagenesEnBytes()["img_1"])
    }

    @Test fun rechazaFormatoFuturo() {
        val json = ArchivoAgenda(formato = 99, agenda = agenda).aJson()
        assertFailsWith<IllegalArgumentException> { ArchivoAgenda.desdeJson(json) }
    }

    @Test fun rechazaHorasInvalidas() {
        assertFailsWith<IllegalArgumentException> { Actividad("x", "Mal", 600, 500) }
    }
}

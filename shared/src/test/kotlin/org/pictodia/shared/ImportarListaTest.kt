package org.pictodia.shared

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImportarListaTest {
    private fun h(hh: Int, mm: Int = 0) = hh * 60 + mm

    @Test fun ejemploCompleto() {
        val lista = ImportarLista.leer(
            """
            Lunes a viernes
            08:00-08:30 Desayunar
            9 a 14 Cole
            17:30 Parque
            Sábado:
            10:00 - 12:00 piscina
            """.trimIndent()
        )
        assertEquals(setOf(Dia.LUNES, Dia.MARTES, Dia.MIERCOLES, Dia.JUEVES, Dia.VIERNES, Dia.SABADO), lista.dias.keys)
        val lunes = lista.dias.getValue(Dia.LUNES)
        assertEquals(listOf("Desayunar", "Cole", "Parque"), lunes.map { it.texto })
        assertEquals(ActividadLeida("Cole", h(9), h(14)), lunes[1])
        assertEquals(ActividadLeida("Parque", h(17, 30), h(18)), lunes[2]) // última sin fin: 30 min
        assertEquals(listOf(ActividadLeida("Piscina", h(10), h(12))), lista.dias[Dia.SABADO])
        assertTrue(lista.ignoradas.isEmpty())
    }

    @Test fun sinHoraDeFinDuraHastaLaSiguiente() {
        val lista = ImportarLista.leer("domingo\n10:00 Desayunar\n11:15 Paseo")
        assertEquals(h(11, 15), lista.dias.getValue(Dia.DOMINGO)[0].finMin)
    }

    @Test fun diaEnLaMismaLineaYFormatosDeHora() {
        val lista = ImportarLista.leer("Martes 8h30-9h Vestirse\nmiércoles: 16.00 a 17.00 - Logopeda")
        assertEquals(listOf(ActividadLeida("Vestirse", h(8, 30), h(9))), lista.dias[Dia.MARTES])
        assertEquals(listOf(ActividadLeida("Logopeda", h(16), h(17))), lista.dias[Dia.MIERCOLES])
    }

    @Test fun copiadoDeExcel() {
        val lista = ImportarLista.leer("Lunes\t08:00\t08:30\tDesayunar".replace("\t08:30", "-08:30"))
        assertEquals(listOf(ActividadLeida("Desayunar", h(8), h(8, 30))), lista.dias[Dia.LUNES])
    }

    @Test fun gruposDeDias() {
        assertEquals(listOf(Dia.SABADO, Dia.DOMINGO), ImportarLista.leerDias("Fin de semana"))
        assertEquals(listOf(Dia.LUNES, Dia.MIERCOLES, Dia.VIERNES), ImportarLista.leerDias("lunes, miércoles y viernes"))
        assertEquals(7, ImportarLista.leerDias("todos los días")?.size)
    }

    @Test fun lineasRarasSeIgnoranYSeAvisa() {
        val lista = ImportarLista.leer("Lunes\nhola qué tal\n08:00-08:30 Desayunar\n09:00 Cole sin dia")
        assertEquals(listOf("hola qué tal"), lista.ignoradas)
        assertEquals(2, lista.dias.getValue(Dia.LUNES).size)
    }

    @Test fun actividadSinDiaSeIgnora() {
        val lista = ImportarLista.leer("08:00-08:30 Desayunar")
        assertTrue(lista.dias.isEmpty())
        assertEquals(1, lista.ignoradas.size)
    }
}

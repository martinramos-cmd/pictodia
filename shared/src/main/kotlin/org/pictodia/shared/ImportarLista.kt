package org.pictodia.shared

import java.text.Normalizer

/** Una actividad leída de una lista de texto, todavía sin pictograma. */
data class ActividadLeida(val texto: String, val inicioMin: Int, val finMin: Int)

data class ListaLeida(
    val dias: Map<Dia, List<ActividadLeida>>,
    /** Líneas que no se entendieron, para avisar a quien importa. */
    val ignoradas: List<String>,
)

/**
 * Convierte una agenda escrita a mano en actividades por día. Acepta, por ejemplo:
 *
 *   Lunes a viernes
 *   08:00-08:30 Desayunar
 *   9 a 14 Cole
 *   17:30 Parque            (sin hora de fin: dura hasta la siguiente actividad)
 *   Sábado: 10:00-12:00 Piscina
 *
 * También líneas copiadas de Excel (separadas por tabuladores) y "fin de semana",
 * "entre semana", "todos los días" o listas como "lunes, miércoles y viernes".
 */
object ImportarLista {
    private const val DURACION_POR_DEFECTO = 30

    private val nombresDia = mapOf(
        "lunes" to Dia.LUNES, "martes" to Dia.MARTES, "miercoles" to Dia.MIERCOLES,
        "jueves" to Dia.JUEVES, "viernes" to Dia.VIERNES, "sabado" to Dia.SABADO, "domingo" to Dia.DOMINGO,
        "lun" to Dia.LUNES, "mar" to Dia.MARTES, "mie" to Dia.MIERCOLES, "jue" to Dia.JUEVES,
        "vie" to Dia.VIERNES, "sab" to Dia.SABADO, "dom" to Dia.DOMINGO,
    )
    private val grupos = mapOf(
        "todos los dias" to Dia.entries.toList(),
        "cada dia" to Dia.entries.toList(),
        "diario" to Dia.entries.toList(),
        "entre semana" to Dia.entries.take(5),
        "laborables" to Dia.entries.take(5),
        "fin de semana" to listOf(Dia.SABADO, Dia.DOMINGO),
        "finde" to listOf(Dia.SABADO, Dia.DOMINGO),
    )

    // 08:00 | 8:00 | 8.00 | 8h | 8h30 | 8
    // Ojo: no empezar una clase con "[:" (Android la toma por una propiedad POSIX y falla).
    private const val HORA = """(\d{1,2})(?:\s*[.:h]\s*(\d{2}))?\s*h?"""
    private val rango = Regex("""(?<![\d:])$HORA\s*(?:-|–|—|a|hasta|al)\s*$HORA(?![\d:])""")
    private val soloInicio = Regex("""(?<![\d:])$HORA(?![\d:])""")

    fun leer(texto: String): ListaLeida {
        val porDia = linkedMapOf<Dia, MutableList<Pendiente>>()
        val ignoradas = mutableListOf<String>()
        var diasActuales: List<Dia> = emptyList()

        for (original in texto.lines()) {
            val linea = original.replace('\t', ' ').trim()
            if (linea.isBlank()) continue

            // ¿La línea entera es un encabezado de días? ("Lunes a viernes:", "SÁBADO")
            val encabezado = leerDias(linea.trimEnd(':', '-', ' '))
            if (encabezado != null) {
                diasActuales = encabezado
                continue
            }

            // ¿Empieza por días? ("Sábado: 10-12 Piscina", "Lunes 9:00 Cole")
            var resto = linea
            var dias = diasActuales
            val prefijo = prefijoDias(linea)
            if (prefijo != null) {
                dias = prefijo.first
                resto = prefijo.second
            }

            val act = leerActividad(resto)
            if (act == null || dias.isEmpty()) { ignoradas += original.trim(); continue }
            dias.forEach { porDia.getOrPut(it) { mutableListOf() } += act }
        }

        val dias = porDia.mapValues { (_, lista) -> completarFines(lista) }.filterValues { it.isNotEmpty() }
        return ListaLeida(dias, ignoradas)
    }

    private class Pendiente(val texto: String, val inicio: Int, val fin: Int?)

    private fun leerActividad(linea: String): Pendiente? {
        rango.find(linea)?.let { m ->
            val ini = minutos(m.groupValues[1], m.groupValues[2]) ?: return null
            val fin = minutos(m.groupValues[3], m.groupValues[4]) ?: return null
            val texto = limpiar(linea.removeRange(m.range))
            return if (texto.isBlank() || fin <= ini) null else Pendiente(texto, ini, fin)
        }
        soloInicio.find(linea)?.let { m ->
            val ini = minutos(m.groupValues[1], m.groupValues[2]) ?: return null
            val texto = limpiar(linea.removeRange(m.range))
            return if (texto.isBlank()) null else Pendiente(texto, ini, null)
        }
        return null
    }

    /** Sin hora de fin: hasta la siguiente actividad, o 30 min si es la última. */
    private fun completarFines(lista: List<Pendiente>): List<ActividadLeida> {
        val orden = lista.sortedBy { it.inicio }
        return orden.mapIndexedNotNull { i, p ->
            val siguiente = orden.getOrNull(i + 1)?.inicio
            val fin = (p.fin ?: siguiente?.takeIf { it > p.inicio } ?: (p.inicio + DURACION_POR_DEFECTO))
                .coerceAtMost(24 * 60)
            if (fin > p.inicio) ActividadLeida(p.texto, p.inicio, fin) else null
        }
    }

    private fun minutos(h: String, m: String): Int? {
        val hora = h.toIntOrNull() ?: return null
        val min = m.ifEmpty { "0" }.toIntOrNull() ?: return null
        if (min > 59 || hora > 24 || (hora == 24 && min > 0)) return null
        return hora * 60 + min
    }

    /** Quita separadores sobrantes al principio y al final: "- Desayunar." -> "Desayunar". */
    private fun limpiar(s: String) =
        s.trim().trim('-', '–', '—', ':', ',', ';', '.', '|', '*', '•', ' ')
            .replace(Regex("""\s+"""), " ")
            .replaceFirstChar { it.uppercase() }

    private fun normalizar(s: String) =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{Mn}+"""), "").trim()

    /** "lunes a viernes", "lunes, miércoles y viernes", "fin de semana"… o null si no son días. */
    fun leerDias(texto: String): List<Dia>? {
        val t = normalizar(texto).replace(Regex("""\s+"""), " ")
        if (t.isEmpty()) return null
        grupos[t]?.let { return it }
        Regex("""^(\p{L}+)\s*(?:a|-|–|al|hasta)\s*(\p{L}+)$""").find(t)?.let { m ->
            val a = nombresDia[m.groupValues[1]]
            val b = nombresDia[m.groupValues[2]]
            if (a != null && b != null && a.ordinal <= b.ordinal) return Dia.entries.subList(a.ordinal, b.ordinal + 1)
        }
        val partes = t.split(Regex("""\s*(?:,|/|\sy\s|\se\s)\s*""")).filter { it.isNotBlank() }
        val dias = partes.map { nombresDia[it] ?: return null }
        return dias.distinct().ifEmpty { null }
    }

    /** Si la línea empieza por días seguidos de una hora, separa ambos. */
    private fun prefijoDias(linea: String): Pair<List<Dia>, String>? {
        val primerNumero = linea.indexOfFirst { it.isDigit() }
        if (primerNumero <= 0) return null
        val cabeza = linea.substring(0, primerNumero).trimEnd(':', '-', ' ', ',')
        val dias = leerDias(cabeza) ?: return null
        return dias to linea.substring(primerNumero)
    }
}

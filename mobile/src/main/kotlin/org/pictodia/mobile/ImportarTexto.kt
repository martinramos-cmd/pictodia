package org.pictodia.mobile

import org.pictodia.shared.Actividad
import org.pictodia.shared.Agenda
import org.pictodia.shared.ListaLeida
import org.pictodia.shared.Rutas
import java.util.UUID

/**
 * Convierte una lista leída de texto en actividades con pictograma: para cada actividad
 * busca en ARASAAC y usa el primer resultado. Si no hay internet o no encuentra nada,
 * la actividad se añade igual, sin dibujo.
 */
object ImportarTexto {
    private val COLORES = listOf(0xFF4CAF50, 0xFF2196F3, 0xFFFF9800, 0xFFE91E63, 0xFF9C27B0, 0xFF009688)

    class Resultado(val agenda: Agenda, val actividades: Int, val sinDibujo: List<String>)

    suspend fun aplicar(
        agenda: Agenda,
        lista: ListaLeida,
        imagenes: MutableMap<String, ByteArray>,
        progreso: (hechas: Int, total: Int) -> Unit,
    ): Resultado {
        val total = lista.dias.values.sumOf { it.size }
        var hechas = 0
        // Mismo texto en varios días ("Cole" de lunes a viernes): buscar y bajar una sola vez.
        val porTexto = mutableMapOf<String, Pair<Int?, ByteArray?>>()
        val sinDibujo = mutableSetOf<String>()
        var nueva = agenda

        for ((dia, leidas) in lista.dias) {
            val actividades = leidas.mapIndexed { i, leida ->
                val (arasaacId, bytes) = porTexto.getOrPut(leida.texto.lowercase()) { buscarDibujo(leida.texto) }
                val id = UUID.randomUUID().toString().take(8)
                var clave: String? = null
                if (bytes != null) {
                    clave = Rutas.PREFIJO_IMAGEN + id
                    imagenes[clave] = bytes
                } else {
                    sinDibujo += leida.texto
                }
                progreso(++hechas, total)
                Actividad(
                    id, leida.texto, leida.inicioMin, leida.finMin,
                    arasaacId = arasaacId, imagenAsset = clave, color = COLORES[i % COLORES.size],
                )
            }
            nueva = nueva.conDia(dia, actividades) // reemplaza ese día entero
        }
        return Resultado(nueva, total, sinDibujo.toList())
    }

    private suspend fun buscarDibujo(texto: String): Pair<Int?, ByteArray?> = runCatching {
        val picto = ClienteArasaac.buscar(texto).firstOrNull()
            ?: ClienteArasaac.buscar(texto.substringBefore(' ')).firstOrNull() // "Cole por la tarde" -> "Cole"
            ?: return null to null
        picto._id to ClienteArasaac.descargar(picto._id)
    }.getOrDefault(null to null)
}

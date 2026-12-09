package org.pictodia.wear

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.pictodia.shared.Actividad
import org.pictodia.shared.Agenda
import org.pictodia.shared.Arasaac
import org.pictodia.shared.Dia
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime

/**
 * Modo de prueba: carga una agenda de ejemplo alrededor de la hora actual, sin móvil.
 * Sirve para probar el reloj en el emulador o en un reloj sin emparejar.
 * "Cole" empieza dentro de 2 minutos para oír el aviso con voz.
 */
object Demo {
    private class Ejemplo(val texto: String, val busqueda: String, val desde: Int, val hasta: Int, val color: Long)

    suspend fun cargar(ctx: Context) = withContext(Dispatchers.IO) {
        val ahora = LocalTime.now().let { it.hour * 60 + it.minute }
        // Mantener el ejemplo dentro de la franja visible de la tarta (07:00–21:00).
        val m = ahora.coerceIn(7 * 60 + 45, 18 * 60 + 30)
        val ejemplos = listOf(
            Ejemplo("Desayunar", "desayunar", m - 45, m - 15, 0xFFFF9800),
            Ejemplo("Vestirse", "vestirse", m - 15, m + 2, 0xFF2196F3),
            Ejemplo("Cole", "colegio", m + 2, m + 60, 0xFF4CAF50),
            Ejemplo("Comer", "comer", m + 60, m + 90, 0xFFE91E63),
            Ejemplo("Parque", "parque", m + 90, m + 150, 0xFF9C27B0),
        )
        val actividades = ejemplos.mapIndexed { i, e ->
            val clave = "img_demo_$i"
            runCatching { descargarPictograma(e.busqueda, AlmacenAgenda.imagen(ctx, clave)) }
            Actividad("demo$i", e.texto, e.desde, e.hasta, imagenAsset = clave, color = e.color)
        }
        AlmacenAgenda.guardar(ctx, Agenda().conDia(Dia.de(LocalDate.now()), actividades))
        Avisos.programarHoy(ctx)
    }

    /** Busca en ARASAAC y guarda el primer resultado (PNG 300 px). Sin internet, sin imagen. */
    private fun descargarPictograma(busqueda: String, destino: java.io.File) {
        val url = Arasaac.buscar(URLEncoder.encode(busqueda, "UTF-8").replace("+", "%20"))
        val resultados = Json.parseToJsonElement(URL(url).readText()).jsonArray
        val id = resultados.first().jsonObject["_id"]!!.jsonPrimitive.int
        destino.writeBytes(URL(Arasaac.imagen(id, 300)).readBytes())
    }
}

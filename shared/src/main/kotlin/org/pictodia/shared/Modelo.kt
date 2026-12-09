package org.pictodia.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** Una actividad del día: "Desayunar de 08:00 a 08:30" con su pictograma. */
@Serializable
data class Actividad(
    val id: String,
    val texto: String,
    /** Minutos desde medianoche (08:00 -> 480). */
    val inicioMin: Int,
    val finMin: Int,
    /** Id de pictograma ARASAAC, o null si se usa una foto propia. */
    val arasaacId: Int? = null,
    /** Nombre del Asset de imagen enviado al reloj (foto o PNG de ARASAAC). */
    val imagenAsset: String? = null,
    /** Color de la porción en la tarta, ARGB. */
    val color: Long = 0xFF4CAF50,
    /** Avisar N minutos antes (0 = solo al empezar). */
    val avisoPrevioMin: Int = 0,
) {
    init {
        require(inicioMin in 0 until 24 * 60) { "inicio fuera de rango" }
        require(finMin in 1..24 * 60 && finMin > inicioMin) { "fin debe ser posterior al inicio" }
    }
    fun contiene(minuto: Int) = minuto in inicioMin until finMin
}

/** Plan de un día concreto. */
@Serializable
data class Plan(
    /** Fecha ISO, p. ej. "2026-12-09". */
    val fecha: String,
    val actividades: List<Actividad>,
) {
    val ordenadas get() = actividades.sortedBy { it.inicioMin }
    fun actual(minuto: Int) = ordenadas.firstOrNull { it.contiene(minuto) }
    fun siguiente(minuto: Int) = ordenadas.firstOrNull { it.inicioMin > minuto }

}

internal val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@Serializable
enum class Dia(val corto: String) {
    LUNES("Lun"), MARTES("Mar"), MIERCOLES("Mié"), JUEVES("Jue"),
    VIERNES("Vie"), SABADO("Sáb"), DOMINGO("Dom");

    companion object {
        /** LocalDate.dayOfWeek.value va de 1 (lunes) a 7 (domingo). */
        fun de(fecha: LocalDate) = entries[fecha.dayOfWeek.value - 1]
    }
}

/**
 * La agenda completa que vive en el reloj: una plantilla por día de la semana
 * y, opcionalmente, días concretos que se salen de lo normal (excursión, médico…).
 * Se envía entera, así el reloj funciona días seguidos sin conexión.
 */
@Serializable
data class Agenda(
    val plantillas: Map<Dia, List<Actividad>> = emptyMap(),
    /** Fecha ISO ("2026-12-24") -> actividades de ese día. Gana sobre la plantilla. */
    val excepciones: Map<String, List<Actividad>> = emptyMap(),
) {
    fun planPara(fecha: LocalDate): Plan = Plan(
        fecha = fecha.toString(),
        actividades = excepciones[fecha.toString()] ?: plantillas[Dia.de(fecha)].orEmpty(),
    )

    fun conDia(dia: Dia, actividades: List<Actividad>) =
        copy(plantillas = plantillas + (dia to actividades.sortedBy { it.inicioMin }))

    /** Borra excepciones de días ya pasados para que la agenda no crezca sin fin. */
    fun sinExcepcionesAntiguas(hoy: LocalDate) =
        copy(excepciones = excepciones.filterKeys { !LocalDate.parse(it).isBefore(hoy) })

    /** Todos los nombres de imagen que usa la agenda. */
    fun imagenesUsadas(): Set<String> =
        (plantillas.values + excepciones.values).flatten().mapNotNull { it.imagenAsset }.toSet()

    fun aJson(): String = JSON.encodeToString(serializer(), this)

    companion object {
        fun desdeJson(texto: String): Agenda = JSON.decodeFromString(serializer(), texto)
    }
}

/**
 * Archivo para compartir una agenda (p. ej. la terapeuta se la manda a la madre por
 * WhatsApp). Lleva las imágenes dentro en Base64 para que funcione sin internet
 * y con fotos propias.
 */
@Serializable
data class ArchivoAgenda(
    val formato: Int = VERSION_FORMATO,
    val agenda: Agenda,
    /** nombre del asset -> PNG/JPEG en Base64. */
    val imagenes: Map<String, String> = emptyMap(),
) {
    fun aJson(): String = JSON.encodeToString(serializer(), this)

    fun imagenesEnBytes(): Map<String, ByteArray> =
        imagenes.mapValues { java.util.Base64.getDecoder().decode(it.value) }

    companion object {
        const val VERSION_FORMATO = 1
        const val EXTENSION = ".pictodia.json"

        fun crear(agenda: Agenda, imagenes: Map<String, ByteArray>) = ArchivoAgenda(
            agenda = agenda,
            imagenes = imagenes.filterKeys { it in agenda.imagenesUsadas() }
                .mapValues { java.util.Base64.getEncoder().encodeToString(it.value) },
        )

        fun desdeJson(texto: String): ArchivoAgenda {
            val archivo = JSON.decodeFromString(serializer(), texto)
            require(archivo.formato <= VERSION_FORMATO) {
                "Este archivo es de una versión más nueva de PictoDía. Actualiza la app."
            }
            return archivo
        }
    }
}

/** Rutas compartidas del Wearable Data Layer. */
object Rutas {
    const val AGENDA = "/agenda"
    const val CLAVE_JSON = "agenda_json"
    const val PREFIJO_IMAGEN = "img_"
}

/** URLs de ARASAAC. Licencia CC BY-NC-SA 4.0: mostrar atribución en la app. */
object Arasaac {
    fun buscar(texto: String) = "https://api.arasaac.org/v1/pictograms/es/search/${texto.trim()}"
    fun imagen(id: Int, tam: Int = 500) = "https://static.arasaac.org/pictograms/$id/${id}_$tam.png"
    const val ATRIBUCION =
        "Pictogramas: Sergio Palao. Origen: ARASAAC (http://www.arasaac.org). " +
        "Licencia: CC BY-NC-SA 4.0. Propiedad: Gobierno de Aragón (España)."
}

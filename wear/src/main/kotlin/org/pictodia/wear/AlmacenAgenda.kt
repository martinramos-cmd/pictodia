package org.pictodia.wear

import android.content.Context
import org.pictodia.shared.Agenda
import org.pictodia.shared.Plan
import java.io.File
import java.time.LocalDate

/** Guarda la agenda semanal en el reloj para que funcione días seguidos sin conexión. */
object AlmacenAgenda {
    private fun archivo(ctx: Context) = File(ctx.filesDir, "agenda.json")

    fun guardar(ctx: Context, agenda: Agenda) {
        // Escribir en un temporal y renombrar: si se corta a mitad, no se pierde la agenda.
        val tmp = File(ctx.filesDir, "agenda.json.tmp")
        tmp.writeText(agenda.aJson())
        tmp.renameTo(archivo(ctx))
    }

    fun cargar(ctx: Context): Agenda? =
        archivo(ctx).takeIf { it.exists() }
            ?.let { runCatching { Agenda.desdeJson(it.readText()) }.getOrNull() }

    fun planDeHoy(ctx: Context): Plan? = cargar(ctx)?.planPara(LocalDate.now())

    fun imagen(ctx: Context, nombre: String) = File(ctx.filesDir, nombre)

    /** Borra imágenes que ya no usa ninguna actividad. */
    fun limpiarImagenes(ctx: Context, agenda: Agenda) {
        val usadas = agenda.imagenesUsadas()
        ctx.filesDir.listFiles { f -> f.name.startsWith("img_") && f.name !in usadas }
            ?.forEach { it.delete() }
    }
}

package org.pictodia.mobile

import android.content.Context
import org.pictodia.shared.Agenda
import java.io.File

/** Guarda la agenda y sus imágenes en el móvil para no perderlas al cerrar la app. */
object AlmacenMovil {
    private fun archivo(ctx: Context) = File(ctx.filesDir, "agenda.json")
    private fun carpetaImagenes(ctx: Context) = File(ctx.filesDir, "imagenes").apply { mkdirs() }

    fun guardar(ctx: Context, agenda: Agenda, imagenes: Map<String, ByteArray>) {
        val tmp = File(ctx.filesDir, "agenda.json.tmp")
        tmp.writeText(agenda.aJson())
        tmp.renameTo(archivo(ctx))
        val dir = carpetaImagenes(ctx)
        imagenes.forEach { (nombre, bytes) ->
            File(dir, nombre).takeIf { !it.exists() }?.writeBytes(bytes)
        }
        // Borrar imágenes que ya no usa ninguna actividad.
        val usadas = agenda.imagenesUsadas()
        dir.listFiles { f -> f.name !in usadas }?.forEach { it.delete() }
    }

    fun cargarAgenda(ctx: Context): Agenda =
        archivo(ctx).takeIf { it.exists() }
            ?.let { runCatching { Agenda.desdeJson(it.readText()) }.getOrNull() }
            ?: Agenda()

    fun cargarImagenes(ctx: Context): Map<String, ByteArray> =
        carpetaImagenes(ctx).listFiles().orEmpty().associate { it.name to it.readBytes() }
}

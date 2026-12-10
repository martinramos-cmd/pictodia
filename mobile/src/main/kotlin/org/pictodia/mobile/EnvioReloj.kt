package org.pictodia.mobile

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import org.pictodia.shared.Agenda
import org.pictodia.shared.Rutas

/**
 * Envía la agenda semanal completa y sus imágenes al reloj vinculado.
 * Google la entrega por Bluetooth si están cerca, o por internet si el reloj
 * tiene wifi; si el reloj está apagado, le llega cuando vuelva a conectarse.
 */
object EnvioReloj {
    /** @param imagenes nombre del asset (Rutas.PREFIJO_IMAGEN + id actividad) -> bytes. */
    /** Devuelve los nombres de los relojes conectados ahora mismo (vacío = le llegará al reconectar). */
    suspend fun enviar(ctx: Context, agenda: Agenda, imagenes: Map<String, ByteArray>): List<String> {
        val usadas = agenda.imagenesUsadas()
        val req = PutDataMapRequest.create(Rutas.AGENDA).apply {
            dataMap.putString(Rutas.CLAVE_JSON, agenda.aJson())
            imagenes.filterKeys { it in usadas }
                .forEach { (clave, bytes) -> dataMap.putAsset(clave, Asset.createFromBytes(bytes)) }
            // Fuerza el cambio aunque la agenda sea idéntica (reenvío manual).
            dataMap.putLong("enviado", System.currentTimeMillis())
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(ctx).putDataItem(req).await()
        val relojes = runCatching { Wearable.getNodeClient(ctx).connectedNodes.await() }.getOrDefault(emptyList())
        Log.i("PictoDia", "Móvil: agenda enviada; relojes conectados: ${relojes.map { it.displayName }}")
        return relojes.map { it.displayName }
    }
}

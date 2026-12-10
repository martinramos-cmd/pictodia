package org.pictodia.wear

import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import org.pictodia.shared.Agenda
import org.pictodia.shared.Rutas
import java.time.LocalDate

/**
 * Llega la agenda semanal desde el móvil (por Bluetooth o, si el reloj tiene wifi,
 * por internet a través de Google). Guardarla, bajar imágenes y reprogramar avisos.
 */
class AgendaListenerService : WearableListenerService() {

    override fun onDataChanged(eventos: DataEventBuffer) {
        Log.i("PictoDia", "Reloj: llegaron ${eventos.count} cambios del móvil")
        for (evento in eventos) {
            if (evento.type != DataEvent.TYPE_CHANGED) continue
            val item = evento.dataItem
            if (item.uri.path != Rutas.AGENDA) continue

            val mapa = DataMapItem.fromDataItem(item).dataMap
            val json = mapa.getString(Rutas.CLAVE_JSON) ?: continue
            val agenda = runCatching { Agenda.desdeJson(json) }
                .onFailure { Log.e("PictoDia", "Reloj: agenda ilegible", it) }
                .getOrNull() ?: continue

            // Este servicio corre en un hilo de fondo: se puede esperar con Tasks.await.
            val cliente = Wearable.getDataClient(this)
            for (clave in mapa.keySet().filter { it.startsWith(Rutas.PREFIJO_IMAGEN) }) {
                val asset = mapa.getAsset(clave) ?: continue
                runCatching {
                    Tasks.await(cliente.getFdForAsset(asset)).inputStream.use { entrada ->
                        AlmacenAgenda.imagen(this, clave).outputStream().use { entrada.copyTo(it) }
                    }
                }
            }

            AlmacenAgenda.guardar(this, agenda.sinExcepcionesAntiguas(LocalDate.now()))
            AlmacenAgenda.limpiarImagenes(this, agenda)
            Avisos.programarHoy(this)
            Log.i("PictoDia", "Reloj: agenda guardada (${agenda.plantillas.values.sumOf { it.size }} actividades)")
        }
    }
}

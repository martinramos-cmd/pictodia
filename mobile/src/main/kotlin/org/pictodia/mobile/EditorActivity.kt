package org.pictodia.mobile

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pictodia.shared.Actividad
import org.pictodia.shared.Agenda
import org.pictodia.shared.ArchivoAgenda
import org.pictodia.shared.Arasaac
import org.pictodia.shared.Dia
import org.pictodia.shared.ImportarLista
import org.pictodia.shared.Rutas
import java.time.LocalDate
import java.util.UUID

/**
 * Editor de la agenda semanal: una plantilla por día, enviar la semana entera al reloj,
 * y exportar/importar a un archivo para compartirla con otros cuidadores.
 * TODO fase 1: selector de hora real, elegir color, fotos propias, días especiales
 *              (excepciones por fecha), pantalla "Acerca de" con la atribución.
 */
class EditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Editor() } }
    }
}

private val COLORES = listOf(0xFF4CAF50, 0xFF2196F3, 0xFFFF9800, 0xFFE91E63, 0xFF9C27B0, 0xFF009688)
private val DIAS_DE_COLE = listOf(Dia.MARTES, Dia.MIERCOLES, Dia.JUEVES, Dia.VIERNES)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun Editor() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var agenda by remember { mutableStateOf(AlmacenMovil.cargarAgenda(ctx)) }
    val imagenes = remember { AlmacenMovil.cargarImagenes(ctx).toMutableMap() }
    var dia by remember { mutableStateOf(Dia.de(LocalDate.now())) }

    var texto by remember { mutableStateOf("") }
    var inicio by remember { mutableStateOf("08:00") }
    var fin by remember { mutableStateOf("08:30") }
    var resultados by remember { mutableStateOf(emptyList<PictoArasaac>()) }
    var estado by remember { mutableStateOf("") }
    var mostrarPegar by remember { mutableStateOf(false) }
    /** Minutos de aviso antes de cada actividad ("Pronto toca: …"). 0 = solo al empezar. */
    var avisoPrevio by remember { mutableStateOf(5) }
    var textoLista by remember { mutableStateOf("") }
    var importando by remember { mutableStateOf(false) }

    fun cambiar(nueva: Agenda) {
        agenda = nueva
        AlmacenMovil.guardar(ctx, nueva, imagenes)
    }

    /** Lee una lista de texto, busca los pictogramas y reemplaza los días que aparecen. */
    fun importarLista(texto: String) {
        // Si algo falla, mostrar el error en pantalla en vez de cerrar la app.
        val lista = runCatching { ImportarLista.leer(texto) }.getOrElse {
            estado = "Error al leer la lista: $it"
            Log.e("PictoDia", "Error al leer la lista", it)
            return
        }
        if (lista.dias.isEmpty()) {
            estado = "No encontré actividades. Formato: un día (\"Lunes\") y debajo \"08:00-08:30 Desayunar\"."
            return
        }
        importando = true
        scope.launch {
            try {
                val r = ImportarTexto.aplicar(agenda, lista, imagenes, avisoPrevio) { hechas, total ->
                    estado = "Buscando pictogramas… $hechas de $total"
                }
                cambiar(r.agenda)
                mostrarPegar = false
                textoLista = ""
                estado = buildString {
                    append("Importadas ${r.actividades} actividades en ${lista.dias.size} días ✔ — revisa y envía al reloj.")
                    if (r.sinDibujo.isNotEmpty()) append("\nSin pictograma: ${r.sinDibujo.joinToString()}.")
                    if (lista.ignoradas.isNotEmpty()) append("\nNo entendí: ${lista.ignoradas.joinToString(" | ")}")
                }
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.e("PictoDia", "Error al importar", e)
                mostrarPegar = false
                estado = "Error al importar: $e\n${e.stackTrace.take(3).joinToString("\n")}"
            } finally {
                importando = false
            }
        }
    }

    val exportar = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) scope.launch {
            estado = runCatching {
                escribir(ctx, uri, ArchivoAgenda.crear(agenda, imagenes).aJson()); "Agenda exportada ✔"
            }.getOrElse { "No se pudo exportar: ${it.message}" }
        }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val contenido = runCatching { leer(ctx, uri) }.getOrElse { estado = "No se pudo leer el archivo"; return@launch }
            if (!contenido.trimStart().startsWith("{")) {
                importarLista(contenido) // .txt / .csv con la agenda escrita como lista
                return@launch
            }
            estado = runCatching {
                val archivo = ArchivoAgenda.desdeJson(contenido)
                imagenes.putAll(archivo.imagenesEnBytes())
                cambiar(archivo.agenda)
                "Agenda importada ✔ — recuerda enviarla al reloj"
            }.getOrElse { "Archivo no válido: ${it.message}" }
        }
    }

    val actividadesDelDia = agenda.plantillas[dia].orEmpty()

    Scaffold(topBar = { TopAppBar(title = { Text("PictoDía — agenda semanal") }) }) { pad ->
        Column(
            Modifier.padding(pad).padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Selector de día
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Dia.entries.forEach { d ->
                    FilterChip(selected = d == dia, onClick = { dia = d }, label = { Text(d.corto) })
                }
            }

            OutlinedTextField(texto, { texto = it }, label = { Text("Actividad (p. ej. desayunar)") },
                modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(inicio, { inicio = it }, label = { Text("Empieza") }, modifier = Modifier.weight(1f))
                OutlinedTextField(fin, { fin = it }, label = { Text("Termina") }, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Avisar antes:", style = MaterialTheme.typography.labelMedium)
                listOf(0 to "No", 5 to "5 min", 10 to "10 min").forEach { (min, etiqueta) ->
                    FilterChip(selected = avisoPrevio == min, onClick = { avisoPrevio = min }, label = { Text(etiqueta) })
                }
            }
            Button(onClick = {
                scope.launch {
                    resultados = runCatching { ClienteArasaac.buscarFlexible(texto) }.getOrElse {
                        estado = "Sin conexión con ARASAAC"; emptyList()
                    }.take(12)
                }
            }) { Text("Buscar pictograma") }

            // Miniaturas: tocar la que encaje para añadir la actividad.
            if (resultados.isNotEmpty()) Text("Toca el pictograma que quieras:", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(resultados, key = { it._id }) { picto ->
                Miniatura(picto) {
                    val id = UUID.randomUUID().toString().take(8)
                    val clave = Rutas.PREFIJO_IMAGEN + "a" + picto._id // compartida entre actividades
                    val act = runCatching {
                        Actividad(id, texto.ifBlank { picto.nombre }, aMin(inicio), aMin(fin),
                            arasaacId = picto._id, imagenAsset = clave,
                            color = COLORES[actividadesDelDia.size % COLORES.size],
                            avisoPrevioMin = avisoPrevio)
                    }.getOrElse { estado = "Revisa las horas (formato 08:30)"; return@Miniatura }
                    scope.launch {
                        estado = runCatching {
                            imagenes[clave] = cacheMiniaturas[picto._id] ?: ClienteArasaac.descargar(picto._id)
                            cambiar(agenda.conDia(dia, actividadesDelDia + act))
                            resultados = emptyList(); texto = ""
                            "Añadido al ${dia.corto}"
                        }.getOrElse { "No se pudo bajar el pictograma" }
                    }
                }
              }
            }

            LazyColumn(Modifier.weight(1f)) {
                items(actividadesDelDia, key = { it.id }) { a ->
                    Row(
                        Modifier.fillMaxWidth().padding(4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dibujo(a.imagenAsset?.let { imagenes[it] }, a.texto, 44)
                            Text("  ${hhmm(a.inicioMin)}–${hhmm(a.finMin)}  ${a.texto}")
                        }
                        Text("✕", Modifier.clickable {
                            cambiar(agenda.conDia(dia, actividadesDelDia - a))
                        })
                    }
                }
            }

            if (dia == Dia.LUNES && actividadesDelDia.isNotEmpty()) {
                OutlinedButton(onClick = {
                    // Copia con ids nuevos para que cada día se pueda editar por separado.
                    var nueva = agenda
                    DIAS_DE_COLE.forEach { d ->
                        nueva = nueva.conDia(d, actividadesDelDia.map { it.copy(id = UUID.randomUUID().toString().take(8)) })
                    }
                    cambiar(nueva)
                    estado = "Lunes copiado de martes a viernes"
                }, modifier = Modifier.fillMaxWidth()) { Text("Copiar el lunes a martes–viernes") }
            }

            Button(onClick = {
                scope.launch {
                    estado = runCatching {
                        val relojes = EnvioReloj.enviar(ctx, agenda, imagenes)
                        if (relojes.isEmpty()) "Semana guardada para el reloj: le llegará cuando se conecte."
                        else "Semana enviada al reloj ✔ (${relojes.joinToString()})"
                    }.getOrElse { "No se pudo enviar: ${it.message}" }
                }
            }, enabled = agenda.plantillas.values.any { it.isNotEmpty() }, modifier = Modifier.fillMaxWidth()) {
                Text("Enviar la semana al reloj")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportar.launch("agenda${ArchivoAgenda.EXTENSION}") },
                    modifier = Modifier.weight(1f)) { Text("Exportar") }
                OutlinedButton(onClick = { importar.launch(arrayOf("application/json", "text/*", "*/*")) },
                    modifier = Modifier.weight(1f)) { Text("Importar") }
                OutlinedButton(onClick = { mostrarPegar = true }, modifier = Modifier.weight(1f)) { Text("Pegar lista") }
            }

            Text(estado)
            Text(Arasaac.ATRIBUCION, style = MaterialTheme.typography.labelSmall)
        }
    }

    if (mostrarPegar) {
        AlertDialog(
            onDismissRequest = { if (!importando) mostrarPegar = false },
            title = { Text("Pegar agenda") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Pega la agenda escrita (de WhatsApp, Notas, Excel…). Los días que aparezcan se reemplazan.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        textoLista, { textoLista = it },
                        placeholder = { Text("Lunes a viernes\n08:00-08:30 Desayunar\n09:00-14:00 Cole\n17:30 Parque\nSábado\n10:00-12:00 Piscina") },
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        enabled = !importando,
                    )
                    if (importando) Text(estado, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = { importarLista(textoLista) }, enabled = textoLista.isNotBlank() && !importando) {
                    Text(if (importando) "Importando…" else "Importar")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { mostrarPegar = false }, enabled = !importando) { Text("Cancelar") }
            },
        )
    }
}

/** Miniaturas ya descargadas: se reutilizan al añadir la actividad (no se baja dos veces). */
private val cacheMiniaturas = mutableMapOf<Int, ByteArray>()

@Composable
private fun Miniatura(picto: PictoArasaac, alTocar: () -> Unit) {
    var bytes by remember(picto._id) { mutableStateOf(cacheMiniaturas[picto._id]) }
    LaunchedEffect(picto._id) {
        if (bytes == null) {
            bytes = runCatching { ClienteArasaac.descargar(picto._id) }.getOrNull()
                ?.also { cacheMiniaturas[picto._id] = it }
        }
    }
    Column(
        Modifier.width(92.dp).clickable(onClick = alTocar).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Dibujo(bytes, picto.nombre, 84, cargando = bytes == null)
        Text(picto.nombre, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Pictograma sobre tarjeta blanca redondeada (o un indicador mientras se descarga). */
@Composable
private fun Dibujo(bytes: ByteArray?, descripcion: String, tamDp: Int, cargando: Boolean = false) {
    val bitmap = remember(bytes) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() } }
    val forma = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(tamDp.dp).background(Color.White, forma).border(1.dp, Color.LightGray, forma),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, descripcion, Modifier.size((tamDp - 8).dp))
        else if (cargando) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

private suspend fun escribir(ctx: Context, uri: Uri, texto: String) = withContext(Dispatchers.IO) {
    ctx.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(texto) }
}

private suspend fun leer(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
}

private fun aMin(hhmm: String): Int {
    val (h, m) = hhmm.trim().split(":").map { it.toInt() }
    return h * 60 + m
}

private fun hhmm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

package org.pictodia.mobile

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pictodia.shared.Actividad
import org.pictodia.shared.Agenda
import org.pictodia.shared.ArchivoAgenda
import org.pictodia.shared.Arasaac
import org.pictodia.shared.Dia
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

    fun cambiar(nueva: Agenda) {
        agenda = nueva
        AlmacenMovil.guardar(ctx, nueva, imagenes)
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
            estado = runCatching {
                val archivo = ArchivoAgenda.desdeJson(leer(ctx, uri))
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
            Button(onClick = {
                scope.launch {
                    resultados = runCatching { ClienteArasaac.buscar(texto) }.getOrElse {
                        estado = "Sin conexión con ARASAAC"; emptyList()
                    }.take(8)
                }
            }) { Text("Buscar pictograma") }

            // TODO: mostrar miniaturas en cuadrícula (Coil) en vez de una lista de nombres.
            resultados.forEach { picto ->
                Text("➕ ${picto.nombre}", Modifier.fillMaxWidth().clickable {
                    val id = UUID.randomUUID().toString().take(8)
                    val clave = Rutas.PREFIJO_IMAGEN + id
                    val act = runCatching {
                        Actividad(id, texto.ifBlank { picto.nombre }, aMin(inicio), aMin(fin),
                            arasaacId = picto._id, imagenAsset = clave,
                            color = COLORES[actividadesDelDia.size % COLORES.size])
                    }.getOrElse { estado = "Revisa las horas (formato 08:30)"; return@clickable }
                    scope.launch {
                        estado = runCatching {
                            imagenes[clave] = ClienteArasaac.descargar(picto._id)
                            cambiar(agenda.conDia(dia, actividadesDelDia + act))
                            resultados = emptyList(); texto = ""
                            "Añadido al ${dia.corto}"
                        }.getOrElse { "No se pudo bajar el pictograma" }
                    }
                }.padding(vertical = 6.dp))
            }

            LazyColumn(Modifier.weight(1f)) {
                items(actividadesDelDia, key = { it.id }) { a ->
                    Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${hhmm(a.inicioMin)}–${hhmm(a.finMin)}  ${a.texto}")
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
                        EnvioReloj.enviar(ctx, agenda, imagenes)
                        "Semana enviada al reloj ✔"
                    }.getOrElse { "No se pudo enviar: ${it.message}" }
                }
            }, enabled = agenda.plantillas.values.any { it.isNotEmpty() }, modifier = Modifier.fillMaxWidth()) {
                Text("Enviar la semana al reloj")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportar.launch("agenda${ArchivoAgenda.EXTENSION}") },
                    modifier = Modifier.weight(1f)) { Text("Exportar") }
                OutlinedButton(onClick = { importar.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.weight(1f)) { Text("Importar") }
            }

            Text(estado)
            Text(Arasaac.ATRIBUCION, style = MaterialTheme.typography.labelSmall)
        }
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

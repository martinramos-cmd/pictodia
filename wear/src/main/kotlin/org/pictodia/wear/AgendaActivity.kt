package org.pictodia.wear

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay
import org.pictodia.shared.Actividad
import org.pictodia.shared.Plan
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pantalla principal del reloj: la "tarta" del día con la actividad actual en grande.
 * TODO fase 1: ventana visible configurable (hoy, de 07:00 a 21:00).
 * TODO fase 3: convertir en esfera (WatchFaceService) y bloquear con Lock Task Mode.
 */
class AgendaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { PantallaAgenda() } }
    }
}

private const val INICIO_DIA = 7 * 60
private const val FIN_DIA = 21 * 60

@Composable
fun PantallaAgenda() {
    val ctx = LocalContext.current
    var minuto by remember { mutableIntStateOf(minutoActual()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); minuto = minutoActual() }
    }
    // Se relee en cada tic: recoge agendas nuevas y el cambio de día sin reiniciar la app.
    val plan = remember(minuto) { AlmacenAgenda.planDeHoy(ctx) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (plan == null) {
            Text("Esperando la agenda\ndel móvil…", textAlign = TextAlign.Center)
        } else {
            Tarta(plan, minuto, Modifier.fillMaxSize().padding(4.dp))
            Centro(plan.actual(minuto), plan.siguiente(minuto))
        }
    }
}

/** Anillo con una porción por actividad y una aguja en la hora actual. */
@Composable
private fun Tarta(plan: Plan, minuto: Int, modifier: Modifier) {
    val rango = (FIN_DIA - INICIO_DIA).toFloat()
    fun angulo(m: Int) = -90f + 360f * ((m - INICIO_DIA).coerceIn(0, FIN_DIA - INICIO_DIA) / rango)

    Canvas(modifier) {
        val grosor = size.minDimension * 0.14f
        // El trazo se dibuja centrado en el borde: meter el anillo hacia dentro para que no se corte.
        val margen = grosor * 1.3f / 2f
        val lado = size.minDimension - 2 * margen
        val esquina = Offset(center.x - lado / 2f, center.y - lado / 2f)
        plan.ordenadas.forEach { act ->
            val inicio = angulo(act.inicioMin)
            val barrido = angulo(act.finMin) - inicio
            if (barrido <= 0f) return@forEach // fuera de la franja visible (07:00–21:00)
            val esActual = act.contiene(minuto)
            drawArc(
                color = Color(act.color).copy(alpha = if (esActual) 1f else 0.45f),
                startAngle = inicio, sweepAngle = (barrido - 1f).coerceAtLeast(0.5f), useCenter = false,
                topLeft = esquina, size = Size(lado, lado),
                style = Stroke(width = if (esActual) grosor * 1.3f else grosor),
            )
        }
        // Aguja
        val rad = Math.toRadians(angulo(minuto).toDouble())
        val r = size.minDimension / 2f
        drawLine(
            Color.White, center,
            Offset(center.x + (r * cos(rad)).toFloat(), center.y + (r * sin(rad)).toFloat()),
            strokeWidth = 6f,
        )
    }
}

@Composable
private fun Centro(actual: Actividad?, siguiente: Actividad?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Pictograma(actual, 84)
        Text(
            actual?.texto ?: "Tiempo libre",
            fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        if (siguiente != null) {
            Text("Después: ${siguiente.texto}", fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Pictograma(act: Actividad?, tamDp: Int) {
    val ctx = LocalContext.current
    val bitmap = remember(act?.imagenAsset) {
        act?.imagenAsset?.let { AlmacenAgenda.imagen(ctx, it) }
            ?.takeIf { it.exists() }
            ?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }
    }
    if (bitmap != null) Image(bitmap, contentDescription = act?.texto, modifier = Modifier.size(tamDp.dp))
}

private fun minutoActual() = LocalTime.now().let { it.hour * 60 + it.minute }

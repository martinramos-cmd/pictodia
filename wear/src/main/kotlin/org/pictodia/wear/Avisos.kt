package org.pictodia.wear

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * Programa los avisos del día de hoy y una alarma a las 00:01 que vuelve a llamar
 * a programarHoy() para el día siguiente. Así el reloj recorre la semana solo.
 */
object Avisos {
    private const val EXTRA_TEXTO = "texto"
    private const val ACCION_AVISO = "org.pictodia.AVISO"
    private const val ACCION_NUEVO_DIA = "org.pictodia.NUEVO_DIA"
    private const val PREFS = "avisos"
    private const val CLAVE_N = "n_programados"
    private const val CODIGO_NUEVO_DIA = 99_999

    fun programarHoy(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        cancelarAnteriores(ctx, am)

        val hoy = LocalDate.now()
        val plan = AlmacenAgenda.cargar(ctx)?.planPara(hoy)
        val ahora = System.currentTimeMillis()
        var codigo = 0

        plan?.ordenadas?.forEach { act ->
            val avisos = buildList {
                if (act.avisoPrevioMin > 0)
                    add((act.inicioMin - act.avisoPrevioMin).coerceAtLeast(0) to "En ${act.avisoPrevioMin} minutos toca: ${act.texto}")
                add(act.inicioMin to "Ahora toca: ${act.texto}")
            }
            for ((minuto, frase) in avisos) {
                val cuando = enMillis(hoy, minuto)
                if (cuando <= ahora) continue
                val intent = Intent(ctx, AvisoReceiver::class.java)
                    .setAction(ACCION_AVISO).putExtra(EXTRA_TEXTO, frase)
                programar(am, cuando, pendiente(ctx, codigo++, intent))
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(CLAVE_N, codigo).apply()

        // Mañana a las 00:01: programar el día siguiente.
        val manana = enMillis(hoy.plusDays(1), 1)
        val nuevoDia = Intent(ctx, AvisoReceiver::class.java).setAction(ACCION_NUEVO_DIA)
        programar(am, manana, pendiente(ctx, CODIGO_NUEVO_DIA, nuevoDia))
    }

    /** Exacta si el sistema lo permite; si no, aproximada (unos minutos de margen) en vez de fallar. */
    private fun programar(am: AlarmManager, cuando: Long, pi: PendingIntent) {
        val exactaPermitida = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exactaPermitida) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando, pi)
    }

    private fun cancelarAnteriores(ctx: Context, am: AlarmManager) {
        val n = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(CLAVE_N, 0)
        repeat(n) { codigo ->
            val intent = Intent(ctx, AvisoReceiver::class.java).setAction(ACCION_AVISO)
            am.cancel(pendiente(ctx, codigo, intent))
        }
    }

    private fun pendiente(ctx: Context, codigo: Int, intent: Intent) = PendingIntent.getBroadcast(
        ctx, codigo, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun enMillis(dia: LocalDate, minuto: Int) =
        dia.atTime(LocalTime.of(minuto / 60, minuto % 60))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Repetir el aviso ahora mismo (al tocar el centro de la pantalla). */
    fun avisarAhora(ctx: Context, frase: String) {
        ctx.sendBroadcast(
            Intent(ctx, AvisoReceiver::class.java).setAction(ACCION_AVISO).putExtra(EXTRA_TEXTO, frase)
        )
    }

    internal fun esNuevoDia(intent: Intent) = intent.action == ACCION_NUEVO_DIA
    internal fun texto(intent: Intent) = intent.getStringExtra(EXTRA_TEXTO).orEmpty()
}

/** Al dispararse un aviso: vibrar, decirlo en voz alta y mostrar la agenda. */
class AvisoReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Avisos.esNuevoDia(intent)) {
            Avisos.programarHoy(ctx)
            return
        }
        val frase = Avisos.texto(intent)
        Log.i("PictoDia", "Aviso: $frase (vibración + voz)")
        ctx.getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))

        // goAsync da ~10 s para hablar antes de que el sistema pueda matar el proceso.
        val pendiente = goAsync()
        var tts: TextToSpeech? = null
        var terminado = false
        val terminar = {
            // Puede llamarse desde onDone, onError o el temporizador: solo la primera vez cuenta.
            synchronized(this) {
                if (!terminado) { terminado = true; tts?.shutdown(); pendiente.finish() }
            }
        }
        // Si el motor de voz no responde, liberar antes de que Android corte (~10 s).
        Handler(Looper.getMainLooper()).postDelayed({ terminar() }, 9_000)
        tts = TextToSpeech(ctx.applicationContext) { estado ->
            val motor = tts
            if (estado == TextToSpeech.SUCCESS && motor != null) {
                motor.language = Locale("es", "ES")
                motor.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { terminar() }
                    @Deprecated("API antigua") override fun onError(id: String?) { terminar() }
                })
                motor.speak(frase, TextToSpeech.QUEUE_FLUSH, null, "aviso")
            } else {
                terminar()
            }
        }

        // TODO fase 1: Android limita abrir pantallas desde segundo plano. Lo robusto es
        // una notificación con fullScreenIntent (USE_FULL_SCREEN_INTENT); en fase 3 la
        // agenda será la esfera y este paso sobrará. De momento, intentarlo sin romper nada.
        runCatching {
            ctx.startActivity(
                Intent(ctx, AgendaActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/** Tras reiniciar el reloj o cambiar la hora/zona, las alarmas se pierden o quedan mal. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = Avisos.programarHoy(ctx)
}

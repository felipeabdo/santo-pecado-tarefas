package br.bsp.tarefas

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.ZoneId

/** Sinal simples entre a notificação do "porquê" e a tela do app. */
object Nav {
    var abrirPorque by mutableStateOf(false)
    var abrirNova by mutableStateOf(false)
    var abrirListas by mutableStateOf(false)
    var localBruto by mutableStateOf<String?>(null)
    var localRecebido by mutableStateOf<String?>(null)
}

/**
 * Todo dia, no horário escolhido, se ficou algo sem fazer, o app pergunta o porquê.
 * As respostas alimentam as estatísticas e os insights da IA.
 */
object Porque {
    private const val CANAL = "bsp_porque"

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 7001, Intent(ctx, PorqueReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun alvo(dia: LocalDate): Long {
        val m = Store.porqueMin
        return dia.atTime(m / 60, m % 60).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    fun agendar(ctx: Context) {
        try {
            val am = ctx.getSystemService(AlarmManager::class.java)
            var t = alvo(LocalDate.now())
            if (t <= System.currentTimeMillis() + 5_000L) t = alvo(LocalDate.now().plusDays(1))
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(ctx))
        } catch (e: Exception) {
        }
    }

    fun mostrar(ctx: Context) {
        try {
            val hoje = LocalDate.now().toEpochDay()
            val faltam = Store.items.count { it.epochDay == hoje && !it.done }
            if (faltam == 0) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CANAL, "Pergunta do porquê", NotificationManager.IMPORTANCE_HIGH)
            )
            val abrir = PendingIntent.getActivity(
                ctx, 7002,
                Intent(ctx, MainActivity::class.java)
                    .putExtra("porque", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(if (faltam == 1) "Ficou 1 coisa sem fazer hoje" else "Ficaram $faltam coisas sem fazer hoje")
                .setContentText("Me conta o porquê? Leva 10 segundos e ajuda a achar um jeito de dar certo.")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Me conta o porquê? Leva 10 segundos e ajuda a achar um jeito de dar certo.")
                )
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            nm.notify(7003, n)
        } catch (e: Exception) {
        }
    }
}

class PorqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        Porque.mostrar(context)
        Porque.agendar(context)
    }
}

package br.bsp.tarefas

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Planejamento do dia: a partir das 8h, se não há NADA agendado para hoje, o app pergunta
 * "quais são as tarefas de hoje?" e repete a cada 5 minutos até existir pelo menos um item.
 */
object Planejar {
    private const val CANAL = "bsp_planejar"
    private const val NOTIF = 7010
    private fun hora(): LocalTime = LocalTime.of(Store.planejarMin / 60, Store.planejarMin % 60)
    private const val INTERVALO_MIN = 5L

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 7011, Intent(ctx, PlanejarReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun ms(dt: LocalDateTime): Long = dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun temHoje(): Boolean {
        val hoje = LocalDate.now().toEpochDay()
        return Store.items.any { it.epochDay == hoje }
    }

    /** Decide o próximo disparo conforme o estado atual do dia. */
    fun agendar(ctx: Context) {
        try {
            val agora = LocalDateTime.now()
            val hoje = LocalDate.now()
            val amanha8 = ms(hoje.plusDays(1).atTime(hora()))
            val alvo: Long = when {
                temHoje() -> {
                    ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF)
                    amanha8
                }
                agora.toLocalTime().isBefore(hora()) -> ms(hoje.atTime(hora()))
                agora.toLocalTime().isAfter(LocalTime.of(23, 30)) -> amanha8
                else -> System.currentTimeMillis() + INTERVALO_MIN * 60_000L
            }
            val am = ctx.getSystemService(AlarmManager::class.java)
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alvo, pi(ctx))
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alvo, pi(ctx))
            }
        } catch (e: Exception) {
        }
    }

    fun mostrar(ctx: Context) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val canal = NotificationChannel(CANAL, "Planejar o dia", NotificationManager.IMPORTANCE_HIGH)
            canal.enableVibration(true)
            nm.createNotificationChannel(canal)
            val abrir = PendingIntent.getActivity(
                ctx, 7012,
                Intent(ctx, MainActivity::class.java)
                    .putExtra("planejar", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle("Quais são as tarefas de hoje?")
                .setContentText("Você ainda não agendou nada para hoje. Adicione pelo menos uma.")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("Você ainda não agendou nada para hoje. Adicione pelo menos uma — eu continuo perguntando a cada 5 minutos até você fazer isso.")
                )
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setOnlyAlertOnce(false)
                .build()
            nm.notify(NOTIF, n)
        } catch (e: Exception) {
        }
    }
}

class PlanejarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        Store.garantirSeries(context)
        val hoje = LocalDate.now().toEpochDay()
        val vazio = Store.items.none { it.epochDay == hoje }
        if (vazio && !LocalTime.now().isBefore(LocalTime.of(Store.planejarMin / 60, Store.planejarMin % 60))) Planejar.mostrar(context)
        Planejar.agendar(context)
    }
}

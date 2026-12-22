package br.bsp.tarefas

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.ZoneId

/**
 * Usa AlarmManager.setAlarmClock: é a mesma prioridade do app de alarme do relógio
 * (exato, atravessa o modo soneca/Doze e não exige permissão de alarme exato).
 */
object Scheduler {
    private fun req(id: Long): Int = (id and 0x7fffffffL).toInt()

    private fun pi(ctx: Context, id: Long): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).putExtra("id", id)
        return PendingIntent.getBroadcast(
            ctx, req(id), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleAt(ctx: Context, item: Item, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi(ctx, item.id))
        } catch (e: Exception) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx, item.id))
            } catch (e2: Exception) {
            }
        }
    }

    private fun triggerOf(item: Item): Long {
        val m = if (item.minuteOfDay < 0) 9 * 60 else item.minuteOfDay
        return LocalDate.ofEpochDay(item.epochDay)
            .atTime(m / 60, m % 60)
            .atZone(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
    }

    private fun endOfDay(item: Item): Long =
        LocalDate.ofEpochDay(item.epochDay + 1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli()

    fun scheduleItem(ctx: Context, item: Item) {
        if (!item.remind || item.done) return
        val t = triggerOf(item)
        if (t > System.currentTimeMillis()) scheduleAt(ctx, item, t)
    }

    /** Próxima cobrança: só até o fim do dia da tarefa (depois conta como não feita). */
    fun nag(ctx: Context, item: Item) {
        val t = System.currentTimeMillis() + Store.nagMinutes * 60_000L
        if (t < endOfDay(item)) scheduleAt(ctx, item, t) else cancel(ctx, item.id)
    }

    /** "Me dê X minutos": o alarme desta tarefa volta a tocar depois desse prazo; depois dele segue a cobrança normal. */
    fun adiar(ctx: Context, item: Item, minutos: Int) {
        val limite = endOfDay(item) - 60_000L
        val t = minOf(System.currentTimeMillis() + minutos * 60_000L, limite)
        if (t > System.currentTimeMillis()) scheduleAt(ctx, item, t) else cancel(ctx, item.id)
        Store.contarAdiamento(item.id)
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        am.cancel(pi(ctx, id))
    }

    fun rescheduleAll(ctx: Context) {
        val now = System.currentTimeMillis()
        for (item in Store.items.toList()) {
            if (!item.remind || item.done) continue
            val t = triggerOf(item)
            when {
                t > now -> scheduleAt(ctx, item, t)
                now < endOfDay(item) -> scheduleAt(ctx, item, now + 60_000L)
            }
        }
    }
}

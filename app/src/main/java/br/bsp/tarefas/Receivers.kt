package br.bsp.tarefas

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val id = intent.getLongExtra("id", -1L)
        val item = Store.items.firstOrNull { it.id == id }
        if (item == null || item.done) return
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, AlarmService::class.java).putExtra("id", id)
            )
        } catch (e: Exception) {
            // Sem permissão para serviço em primeiro plano: usa notificação simples com tela cheia.
            Fallback.mostrar(context, item)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Store.init(context)
            Scheduler.rescheduleAll(context)
            Porque.agendar(context)
            Planejar.agendar(context)
            RotinaAgenda.todas(context)
            ViagemAviso.agendar(context)
        }
    }
}

/** Botão "Já fiz" da notificação: marca como feito sem abrir o app. */
class AcaoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val id = intent.getLongExtra("id", -1L)
        val item = Store.items.firstOrNull { it.id == id } ?: return
        Store.setDone(context, item, true)
        context.stopService(Intent(context, AlarmService::class.java))
        context.getSystemService(NotificationManager::class.java)
            .cancel((id and 0x7fffffffL).toInt())
    }
}

fun pendingFeito(ctx: Context, id: Long): PendingIntent =
    PendingIntent.getBroadcast(
        ctx,
        (id and 0x7fffffffL).toInt(),
        Intent(ctx, AcaoReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

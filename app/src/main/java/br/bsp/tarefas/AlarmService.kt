package br.bsp.tarefas

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

/**
 * Abre a tela do alarme direto, mesmo com o celular em uso. Precisa da permissão
 * "Aparecer sobre outros apps": com ela, uma janela minúscula e invisível mantém o app
 * "visível" para o Android liberar a abertura da tela em segundo plano.
 */
object Tela {
    fun abrir(ctx: Context, id: Long) {
        val app = ctx.applicationContext
        val handler = Handler(Looper.getMainLooper())
        var overlay: View? = null
        val wm = app.getSystemService(WindowManager::class.java)
        if (Settings.canDrawOverlays(app)) {
            try {
                val v = View(app)
                v.setBackgroundColor(0x01000000)
                val lp = WindowManager.LayoutParams(
                    1, 1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                )
                wm.addView(v, lp)
                overlay = v
            } catch (e: Exception) {
            }
        }
        try {
            app.startActivity(
                Intent(app, AlarmActivity::class.java)
                    .putExtra("id", id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            )
        } catch (e: Exception) {
        }
        val v = overlay
        if (v != null) {
            handler.postDelayed({
                try {
                    wm.removeView(v)
                } catch (e: Exception) {
                }
            }, 4000L)
        }
    }
}

/** Plano B: notificação de alarme com tela cheia, sem serviço em primeiro plano. */
object Fallback {
    private const val CANAL_SIMPLES = "bsp_alarme_simples"

    fun mostrar(ctx: Context, item: Item) {
        try {
            Store.registrarAlarme(item.id)
            Soando.add(item.id)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CANAL_SIMPLES, "Alarmes (modo simples)", NotificationManager.IMPORTANCE_HIGH
            )
            ch.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            ch.enableVibration(true)
            ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
            val abrir = PendingIntent.getActivity(
                ctx, 2,
                Intent(ctx, AlarmActivity::class.java)
                    .putExtra("id", item.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CANAL_SIMPLES)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(item.title)
                .setContentText("Você já fez? Toque para responder.")
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(abrir)
                .setFullScreenIntent(abrir, true)
                .addAction(android.R.drawable.checkbox_on_background, "Já fiz ✔", pendingFeito(ctx, item.id))
                .build()
            nm.notify((item.id and 0x7fffffffL).toInt(), n)
            Scheduler.nag(ctx, item)
            Tela.abrir(ctx, item.id)
        } catch (e: Exception) {
        }
    }
}

/** Tarefas cujo alarme está tocando agora: várias na mesma hora aparecem numa só tela. */
object Soando {
    val ids = androidx.compose.runtime.mutableStateListOf<Long>()

    fun add(id: Long) {
        if (id !in ids) ids.add(id)
    }

    fun remover(id: Long) {
        ids.remove(id)
    }

    fun limpar() {
        ids.clear()
    }
}

class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Store.init(this)
        val id = intent?.getLongExtra("id", -1L) ?: -1L
        val item = Store.items.firstOrNull { it.id == id }
        if (item != null && !item.done) {
            Store.registrarAlarme(id)
            Soando.add(id)
        }
        val varias = Soando.ids.count { x -> Store.items.any { it.id == x && !it.done } }

        criarCanal()
        val abrir = PendingIntent.getActivity(
            this, 1,
            Intent(this, AlarmActivity::class.java)
                .putExtra("id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (varias > 1) "$varias tarefas agora" else (item?.title ?: "Lembrete"))
            .setContentText(if (varias > 1) "Toque para ver a lista." else "Você já fez? Toque para responder.")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(abrir)
            .setFullScreenIntent(abrir, true)
            .addAction(android.R.drawable.checkbox_on_background, "Já fiz ✔", pendingFeito(this, id))
            .build()
        // Obrigatório chamar startForeground sempre que iniciado por startForegroundService.
        try {
            ServiceCompat.startForeground(
                this, NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } catch (e: Exception) {
            if (item != null && !item.done) Fallback.mostrar(this, item)
            stopSelf()
            return START_NOT_STICKY
        }

        if (item == null || item.done) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Garante a próxima cobrança mesmo que o usuário ignore este alarme.
        Scheduler.nag(this, item)

        tocar(item.som)
        vibrar()
        Tela.abrir(this, id)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ stopSelf() }, 10 * 60 * 1000L)
        return START_NOT_STICKY
    }

    private fun criarCanal() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CANAL, "Alarmes e cobranças", NotificationManager.IMPORTANCE_HIGH)
        ch.setSound(null, null)
        ch.enableVibration(false)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)
    }

    private fun tocar(som: String) {
        pararSom()
        try {
            val mp = Sons.criar(this, som, true)
            mp?.start()
            player = mp
        } catch (e: Exception) {
            player = null
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrar() {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
        } catch (e: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    private fun pararSom() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
    }

    @Suppress("DEPRECATION")
    override fun onDestroy() {
        pararSom()
        try {
            (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
        } catch (e: Exception) {
        }
        handler.removeCallbacksAndMessages(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val CANAL = "bsp_alarme"
        const val NOTIF_ID = 4242
    }
}

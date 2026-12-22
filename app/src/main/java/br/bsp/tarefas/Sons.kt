package br.bsp.tarefas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Som de um item: "" = alarme padrão do celular, "pre:<id>" = musiquinha do app, "uri:<uri>" = arquivo seu. */
object Sons {
    class Preset(val id: String, val nome: String, val notas: List<Pair<Int, Int>>, val decay: Double)

    private const val C5 = 523
    private const val D5 = 587
    private const val E5 = 659
    private const val F5 = 698
    private const val G5 = 784
    private const val A5 = 880
    private const val C6 = 1047
    private const val D6 = 1175
    private const val E6 = 1319

    val presets = listOf(
        Preset(
            "frevo", "Frevo",
            listOf(
                C5 to 120, E5 to 120, G5 to 120, C6 to 240, G5 to 120, E5 to 120, C5 to 120, 0 to 240,
                D5 to 120, F5 to 120, A5 to 120, D6 to 240, A5 to 120, F5 to 120, D5 to 120, 0 to 300
            ),
            1.5
        ),
        Preset(
            "sino", "Sino",
            listOf(A5 to 900, 0 to 100, E6 to 900, 0 to 100, A5 to 900, 0 to 600),
            4.0
        ),
        Preset(
            "fanfarra", "Fanfarra",
            listOf(
                C5 to 180, C5 to 180, C5 to 180, G5 to 700, 0 to 150,
                E5 to 180, E5 to 180, E5 to 180, C6 to 800, 0 to 400
            ),
            1.0
        ),
        Preset(
            "digital", "Digital",
            listOf(1000 to 150, 0 to 100, 1000 to 150, 0 to 100, 1000 to 150, 0 to 700),
            0.2
        ),
        Preset(
            "suave", "Suave",
            listOf(C5 to 500, E5 to 500, G5 to 500, A5 to 800, G5 to 500, E5 to 500, 0 to 600),
            2.0
        )
    )

    private fun wav(p: Preset): ByteArray {
        val sr = 22050
        val total = p.notas.sumOf { it.second } * sr / 1000
        val pcm = ShortArray(total)
        var pos = 0
        for ((f, ms) in p.notas) {
            val n = ms * sr / 1000
            if (f > 0) {
                for (i in 0 until n) {
                    if (pos + i >= total) break
                    val t = i.toDouble() / sr
                    val ataque = minOf(1.0, i / (0.008 * sr))
                    val saida = minOf(1.0, (n - i) / (0.01 * sr))
                    val env = ataque * saida * exp(-p.decay * i / n)
                    val v = sin(2 * PI * f * t) + 0.35 * sin(4 * PI * f * t) + 0.15 * sin(6 * PI * f * t)
                    pcm[pos + i] = (v / 1.5 * env * 0.8 * 32767).toInt().toShort()
                }
            }
            pos += n
        }
        val dados = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) dados.putShort(s)
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2)
        h.putShort(2).putShort(16)
        h.put("data".toByteArray()).putInt(pcm.size * 2)
        return h.array() + dados.array()
    }

    private fun arquivo(ctx: Context, p: Preset): File {
        val f = File(ctx.cacheDir, "som_${p.id}_v1.wav")
        if (!f.exists() || f.length() < 100) f.writeBytes(wav(p))
        return f
    }

    fun nome(som: String): String = when {
        som.startsWith("pre:") -> presets.firstOrNull { it.id == som.removePrefix("pre:") }?.nome ?: "Padrão"
        som.startsWith("uri:") -> "Do celular"
        else -> "Padrão"
    }

    private fun padrao(): Uri? =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    private fun tentar(ctx: Context, uri: Uri?, loop: Boolean): MediaPlayer? {
        if (uri == null) return null
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(ctx, uri)
            mp.isLooping = loop
            mp.prepare()
            mp
        } catch (e: Exception) {
            null
        }
    }

    /** Cria o player do som escolhido; se algo falhar, cai no alarme padrão do celular. */
    fun criar(ctx: Context, som: String, loop: Boolean): MediaPlayer? {
        val escolhido: Uri? = try {
            when {
                som.startsWith("pre:") -> {
                    val p = presets.firstOrNull { it.id == som.removePrefix("pre:") }
                    if (p != null) Uri.fromFile(arquivo(ctx, p)) else null
                }
                som.startsWith("uri:") -> Uri.parse(som.removePrefix("uri:"))
                else -> null
            }
        } catch (e: Exception) {
            null
        }
        return tentar(ctx, escolhido, loop) ?: tentar(ctx, padrao(), loop)
    }

    private var previa: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    fun pararPrevia() {
        handler.removeCallbacksAndMessages(null)
        try {
            previa?.stop()
        } catch (e: Exception) {
        }
        previa?.release()
        previa = null
    }

    /** Toca uns 4 segundos para o usuário ouvir a escolha. */
    fun prever(ctx: Context, som: String) {
        pararPrevia()
        previa = criar(ctx.applicationContext, som, false)
        try {
            previa?.start()
        } catch (e: Exception) {
        }
        handler.postDelayed({ pararPrevia() }, 4000)
    }
}

object Midia {
    fun ehVideo(ctx: Context, uri: Uri): Boolean =
        try {
            (ctx.contentResolver.getType(uri) ?: "").startsWith("video")
        } catch (e: Exception) {
            false
        }

    fun imagem(ctx: Context, uri: Uri, max: Int = 1200): Bitmap? =
        try {
            val b = BitmapFactory.Options()
            b.inJustDecodeBounds = true
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
            var amostra = 1
            while (b.outWidth / amostra > max || b.outHeight / amostra > max) amostra *= 2
            val o = BitmapFactory.Options()
            o.inSampleSize = amostra
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
        } catch (e: Exception) {
            null
        }
}

/** Foto ou vídeo (sem som, em loop) no lugar do tridente da tela do alarme. */
@Composable
fun MidiaAlarme(uriTexto: String, esc: Float) {
    val ctx = LocalContext.current
    val uri = remember(uriTexto) { Uri.parse(uriTexto) }
    val video = remember(uriTexto) { Midia.ehVideo(ctx, uri) }
    val img = remember(uriTexto) { if (video) null else Midia.imagem(ctx, uri) }
    Box(
        Modifier
            .size(260.dp)
            .scale(esc)
            .clip(RoundedCornerShape(32.dp))
            .background(Color.Black.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center
    ) {
        if (video) {
            AndroidView(
                factory = { c ->
                    VideoView(c).apply {
                        setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                        setVideoURI(uri)
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            mp.setVolume(0f, 0f)
                            start()
                        }
                        setOnErrorListener { _, _, _ -> true }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (img != null) {
            Image(img.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

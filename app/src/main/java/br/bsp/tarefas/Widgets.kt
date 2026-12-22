package br.bsp.tarefas

import android.content.Context
import android.graphics.Bitmap
import android.content.Intent
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.PathParser
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import kotlin.math.sqrt

private val PTW = Locale("pt", "BR")
private val IdKey = ActionParameters.Key<Long>("id")
private val DiaKey = ActionParameters.Key<Int>("dia")
private val DirKey = ActionParameters.Key<Int>("dir")

// ------------------------------------------------------------------ atualização

object Widgets {
    /** Pede para todos os widgets se redesenharem (chamado quando os dados ou o tema mudam). */
    fun atualizar(ctx: Context) {
        val app = ctx.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetHoje().updateAll(app)
                WidgetProgresso().updateAll(app)
                WidgetMes().updateAll(app)
                WidgetSemana().updateAll(app)
            } catch (e: Exception) {
            }
        }
    }
}

// ------------------------------------------------------------------ visual dos temas

private class Visual(
    val p: Paleta,
    val chave: String,
    val glass: Boolean,
    val corpo1: Color,
    val corpo2: Color,
    val banda1: Color,
    val banda2: Color,
    val bandaTexto: Color,
    val bandaArte: Color,
    val linha: Color
)

private fun visual(): Visual {
    val t = runCatching { Tema.valueOf(Store.themeName) }.getOrDefault(Tema.NORMAL)
    val p = paletaDe(t)
    val laranjaFundo = Color(0xFFE0642E)
    return when (t) {
        Tema.NORMAL -> Visual(
            p, "n", false, Creme, Color(0xFFF3F1DC),
            Laranja, Color(0xFFF0703A), Tinta, Creme.copy(alpha = 0.34f), Color.White
        )
        Tema.AZUL -> Visual(
            p, "a", false, Azul, AzulEscuro,
            Laranja, Color(0xFFF0703A), Tinta, Creme.copy(alpha = 0.34f), Color(0x24FFFFFF)
        )
        Tema.GLASS_LARANJA -> Visual(
            p, "gl", true, Laranja.copy(alpha = 0.80f), laranjaFundo.copy(alpha = 0.84f),
            AzulEscuro.copy(alpha = 0.88f), Azul.copy(alpha = 0.88f), Creme, Creme.copy(alpha = 0.20f),
            Color(0x52FFFFFF)
        )
        Tema.GLASS_AZUL -> Visual(
            p, "ga", true, Azul.copy(alpha = 0.78f), AzulEscuro.copy(alpha = 0.84f),
            Laranja.copy(alpha = 0.94f), laranjaFundo.copy(alpha = 0.94f), Tinta, Creme.copy(alpha = 0.34f),
            Color(0x2EFFFFFF)
        )
    }
}

// ------------------------------------------------------------------ bitmaps (desenhos do PDF)

private object Bmp {
    private val cache = HashMap<String, Bitmap>()

    private fun cabe() {
        if (cache.size > 48) cache.clear()
    }

    /** Desenha uma [Arte] do PDF com a largura (px) e a posição dadas. */
    fun desenhaArte(c: Canvas, arte: Arte, cor: Int, x: Float, y: Float, largura: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = cor
        paint.style = Paint.Style.FILL
        val s = largura / arte.w
        val m = Matrix()
        m.setTranslate(-arte.x, -arte.y)
        m.postScale(s, s)
        m.postTranslate(x, y)
        for (d in arte.caminhos) {
            val path = PathParser.createPathFromPathData(d)
            path.transform(m)
            c.drawPath(path, paint)
        }
    }

    fun arte(arte: Arte, cor: Int, largura: Int): Bitmap {
        cabe()
        return cache.getOrPut("a" + System.identityHashCode(arte) + "_" + cor + "_" + largura) {
            val h = (largura / arte.razao).toInt().coerceAtLeast(1)
            val bm = Bitmap.createBitmap(largura, h, Bitmap.Config.ARGB_8888)
            desenhaArte(Canvas(bm), arte, cor, 0f, 0f, largura.toFloat())
            bm
        }
    }

    /** Marcador redondo: anel vazio (pendente) ou círculo cheio com visto (feito). */
    fun marca(cor: Int, feito: Boolean): Bitmap {
        cabe()
        return cache.getOrPut("m_${cor}_$feito") {
            val t = 80
            val bm = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            if (feito) {
                p.style = Paint.Style.FILL
                p.color = cor
                c.drawCircle(40f, 40f, 34f, p)
                val v = Paint(Paint.ANTI_ALIAS_FLAG)
                v.style = Paint.Style.STROKE
                v.strokeWidth = 8f
                v.strokeCap = Paint.Cap.ROUND
                v.strokeJoin = Paint.Join.ROUND
                v.color = 0xFFFFFFFF.toInt()
                val path = Path()
                path.moveTo(26f, 41f)
                path.lineTo(36f, 51f)
                path.lineTo(55f, 30f)
                c.drawPath(path, v)
            } else {
                p.style = Paint.Style.FILL
                p.color = (cor and 0x00FFFFFF) or 0x26000000
                c.drawCircle(40f, 40f, 33f, p)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 8f
                p.color = cor
                c.drawCircle(40f, 40f, 33f, p)
            }
            bm
        }
    }

    fun anel(prog: Float, cor: Int, trilho: Int, corTexto: Int): Bitmap {
        val t = 240
        val bm = Bitmap.createBitmap(t, t, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val sw = 26f
        val rect = RectF(sw / 2f, sw / 2f, t - sw / 2f, t - sw / 2f)
        val p1 = Paint(Paint.ANTI_ALIAS_FLAG)
        p1.style = Paint.Style.STROKE
        p1.strokeWidth = sw
        p1.color = trilho
        c.drawArc(rect, 0f, 360f, false, p1)
        val p2 = Paint(Paint.ANTI_ALIAS_FLAG)
        p2.style = Paint.Style.STROKE
        p2.strokeWidth = sw
        p2.strokeCap = Paint.Cap.ROUND
        p2.color = cor
        if (prog > 0f) c.drawArc(rect, -90f, 360f * prog.coerceAtMost(1f), false, p2)
        val p3 = Paint(Paint.ANTI_ALIAS_FLAG)
        p3.color = corTexto
        p3.textAlign = Paint.Align.CENTER
        p3.isFakeBoldText = true
        p3.textSize = 62f
        c.drawText("${(prog * 100).toInt()}%", t / 2f, t / 2f + 22f, p3)
        return bm
    }

    /**
     * Fundo completo do widget: cantos arredondados, degradê do tema, espiral do PDF,
     * faixa de cabeçalho com tridente em marca-d'água, barra de progresso e a marca embaixo.
     */
    fun fundo(v: Visual, wDp: Float, hDp: Float, bandaDp: Float, prog: Float, rodape: Boolean): Bitmap {
        cabe()
        val chave = "f|${v.chave}|${wDp.toInt()}|${hDp.toInt()}|${bandaDp.toInt()}|${(prog * 100).toInt()}|$rodape"
        return cache.getOrPut(chave) {
            var s = 2.2f
            val maxPx = 450_000f
            if (wDp * hDp * s * s > maxPx) s = sqrt(maxPx / (wDp * hDp))
            val w = (wDp * s).toInt().coerceAtLeast(8)
            val h = (hDp * s).toInt().coerceAtLeast(8)
            val wf = w.toFloat()
            val hf = h.toFloat()
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val raio = 24f * s
            val clip = Path()
            clip.addRoundRect(RectF(0f, 0f, wf, hf), raio, raio, Path.Direction.CW)
            c.save()
            c.clipPath(clip)

            val pc = Paint(Paint.ANTI_ALIAS_FLAG)
            pc.shader = LinearGradient(0f, 0f, 0f, hf, v.corpo1.toArgb(), v.corpo2.toArgb(), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, wf, hf, pc)

            // espiral grande do PDF ao fundo
            desenhaArte(c, Logos.espiralFundo, v.p.espiral.toArgb(), 8f * s, (bandaDp + 6f) * s, 480f * s)

            // brilho de vidro
            if (v.glass) {
                val pg = Paint(Paint.ANTI_ALIAS_FLAG)
                pg.shader = LinearGradient(
                    0f, 0f, 260f * s, 260f * s,
                    0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP
                )
                c.drawRect(0f, 0f, wf, hf, pg)
            }

            // marca no rodapé
            if (rodape) {
                val corMarca = (v.p.texto.toArgb() and 0x00FFFFFF) or 0x38000000
                val lw = 160f * s
                val lh = lw / Logos.wmH.razao
                desenhaArte(c, Logos.wmH, corMarca, (wf - lw) / 2f, hf - lh - 7f * s, lw)
            }

            // faixa de cabeçalho
            if (bandaDp > 0f) {
                val bh = bandaDp * s
                val pb = Paint(Paint.ANTI_ALIAS_FLAG)
                pb.shader = LinearGradient(0f, 0f, wf, bh, v.banda1.toArgb(), v.banda2.toArgb(), Shader.TileMode.CLAMP)
                c.drawRect(0f, 0f, wf, bh, pb)
                c.save()
                c.clipRect(0f, 0f, wf, bh)
                // espiral sutil dentro da faixa
                desenhaArte(c, Logos.espiralFundo, 0x2BFFFFFF, -30f * s, -bh * 0.9f, 330f * s)
                // tridente grande em marca-d'água, à direita
                val tw = bh * 1.55f
                val th = tw / Logos.tridente.razao
                desenhaArte(c, Logos.tridente, v.bandaArte.toArgb(), wf - tw - 6f * s, (bh - th) / 2f, tw)
                c.restore()
                // fio de luz na base da faixa
                val pl = Paint(Paint.ANTI_ALIAS_FLAG)
                pl.color = 0x55FFFFFF
                c.drawRect(0f, bh - 1f * s, wf, bh, pl)

                // barra de progresso do dia
                if (prog >= 0f) {
                    val x0 = 14f * s
                    val x1 = wf - 14f * s
                    val y1 = bh - 8f * s
                    val y0 = y1 - 5f * s
                    val pt = Paint(Paint.ANTI_ALIAS_FLAG)
                    pt.color = (v.bandaTexto.toArgb() and 0x00FFFFFF) or 0x38000000
                    c.drawRoundRect(RectF(x0, y0, x1, y1), 3f * s, 3f * s, pt)
                    if (prog > 0f) {
                        val pf = Paint(Paint.ANTI_ALIAS_FLAG)
                        pf.color = v.bandaTexto.toArgb()
                        val xf = x0 + (x1 - x0) * prog.coerceAtMost(1f)
                        c.drawRoundRect(RectF(x0, y0, xf.coerceAtLeast(x0 + 6f * s), y1), 3f * s, 3f * s, pf)
                    }
                }
            }
            c.restore()

            // borda fina
            val pbd = Paint(Paint.ANTI_ALIAS_FLAG)
            pbd.style = Paint.Style.STROKE
            pbd.strokeWidth = 1.2f * s
            pbd.color = if (v.glass) 0x80FFFFFF.toInt() else v.p.borda.toArgb()
            c.drawRoundRect(
                RectF(0.6f * s, 0.6f * s, wf - 0.6f * s, hf - 0.6f * s),
                raio, raio, pbd
            )
            bm
        }
    }
}

// ------------------------------------------------------------------ peças de interface

private fun estilo(
    cor: Color, tam: Int, forte: Boolean = false, centro: Boolean = false, riscado: Boolean = false
): TextStyle =
    TextStyle(
        color = ColorProvider(cor),
        fontSize = (tam + 2).sp,
        fontWeight = if (forte) FontWeight.Bold else FontWeight.Medium,
        textAlign = if (centro) TextAlign.Center else TextAlign.Start,
        textDecoration = if (riscado) TextDecoration.LineThrough else null
    )

private fun dataCurta(d: LocalDate): String =
    d.dayOfWeek.getDisplayName(JTextStyle.SHORT, PTW).trimEnd('.').uppercase() + " · " +
        d.dayOfMonth + " " + d.month.getDisplayName(JTextStyle.SHORT, PTW).trimEnd('.').uppercase()

/** Moldura do widget: fundo desenhado + faixa de cabeçalho + corpo. */
@Composable
private fun Moldura(
    v: Visual,
    tam: DpSize,
    banda: Float,
    prog: Float,
    rodape: Boolean,
    cabecalho: @Composable () -> Unit,
    corpo: @Composable () -> Unit
) {
    val ctx = LocalContext.current
    Box(
        GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity(
                Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ))
    ) {
        Image(
            ImageProvider(Bmp.fundo(v, tam.width.value, tam.height.value, banda, prog, rodape)),
            null,
            GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
        Column(GlanceModifier.fillMaxSize()) {
            if (banda > 0f) {
                Box(
                    GlanceModifier
                        .fillMaxWidth()
                        .height(banda.dp)
                        .padding(start = 14.dp, end = 14.dp, bottom = if (prog >= 0f) 12.dp else 0.dp),
                    contentAlignment = Alignment.CenterStart
                ) { cabecalho() }
            }
            Box(
                GlanceModifier
                    .fillMaxSize()
                    .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = if (rodape) 24.dp else 8.dp)
            ) { corpo() }
        }
    }
}

@Composable
private fun Cabecalho(v: Visual, titulo: String, sub: String?, direita: String, grande: Boolean = false) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(Bmp.arte(Logos.tridente, v.bandaTexto.toArgb(), 140)),
            null,
            GlanceModifier.width(if (grande) 34.dp else 27.dp).height(if (grande) 28.dp else 22.dp)
        )
        Spacer(GlanceModifier.width(9.dp))
        Column {
            Text(titulo, style = estilo(v.bandaTexto, if (grande) 12 else 13, forte = true), maxLines = 1)
            if (sub != null) Text(sub, style = estilo(v.bandaTexto, if (grande) 17 else 12, forte = true), maxLines = 1)
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(direita, style = estilo(v.bandaTexto, if (grande) 22 else 15, forte = true), maxLines = 1)
    }
}

@Composable
private fun CabecalhoDia(v: Visual, off: Int, data: String, direita: String, grande: Boolean, setas: Boolean) {
    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!setas) {
            Image(
                ImageProvider(Bmp.arte(Logos.tridente, v.bandaTexto.toArgb(), 140)),
                null,
                GlanceModifier.width(if (grande) 34.dp else 27.dp).height(if (grande) 28.dp else 22.dp)
            )
            Spacer(GlanceModifier.width(9.dp))
        }
        Column {
            Row {
                PilulaDia(v, "HOJE", off == 0, 0)
                Spacer(GlanceModifier.width(5.dp))
                PilulaDia(v, "AMANHÃ", off == 1, 1)
            }
            if (grande) {
                Spacer(GlanceModifier.height(3.dp))
                Text(data, style = estilo(v.bandaTexto, 15, forte = true), maxLines = 1)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        if (setas) {
            SetaNav(v, "‹", -1, true)
            Spacer(GlanceModifier.width(5.dp))
            SetaNav(v, "›", 1, true)
        } else {
            Text(
                if (grande) direita else "$data · $direita",
                style = estilo(v.bandaTexto, if (grande) 22 else 13, forte = true), maxLines = 1
            )
        }
    }
}

private fun doDia(todos: List<Item>, dia: Long): List<Item> {
    val d = todos.filter { it.epochDay == dia }
    fun ordem(i: Item) = if (i.minuteOfDay < 0) 9999 else i.minuteOfDay
    return d.filter { !it.done }.sortedBy { ordem(it) } + d.filter { it.done }.sortedBy { ordem(it) }
}

private fun proximas(todos: List<Item>, dia: Long): List<Item> =
    todos.filter { it.epochDay == dia && !it.done }
        .sortedBy { if (it.minuteOfDay < 0) 9999 else it.minuteOfDay }

// ------------------------------------------------------------------ widget 1: tarefas do dia

class AlternarCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.init(context)
        val id = parameters[IdKey] ?: return
        val item = Store.items.firstOrNull { it.id == id } ?: return
        Store.confirmarId = -1L
        Store.setDone(context, item, !item.done)
    }
}

/** 1º toque no marcador: pede confirmação ali mesmo no widget. */
class PedirCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.init(context)
        Store.pedirConfirmacao(parameters[IdKey] ?: -1L)
    }
}

class CancelarCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.init(context)
        Store.pedirConfirmacao(-1L)
    }
}

/** Setas do widget: avançam/voltam de 5 em 5 tarefas e passam de hoje para amanhã. */
class NavCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.init(context)
        Store.navWidget(parameters[DirKey] ?: 1)
    }
}

class DiaCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Store.init(context)
        Store.mudarWidgetDia(parameters[DiaKey] ?: 0)
    }
}

@Composable
private fun PilulaDia(v: Visual, texto: String, ativa: Boolean, dia: Int) {
    Box(
        GlanceModifier
            .background(if (ativa) v.bandaTexto else v.bandaTexto.copy(alpha = 0.22f))
            .cornerRadius(11.dp)
            .padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 3.dp)
            .clickable(actionRunCallback<DiaCallback>(actionParametersOf(DiaKey to dia)))
    ) {
        Text(
            texto,
            style = estilo(if (ativa) v.banda1.copy(alpha = 1f) else v.bandaTexto, 11, forte = true),
            maxLines = 1
        )
    }
}

@Composable
private fun SetaNav(v: Visual, texto: String, dir: Int, naBanda: Boolean) {
    val fundo = if (naBanda) v.bandaTexto.copy(alpha = 0.22f) else v.linha
    val cor = if (naBanda) v.bandaTexto else v.p.texto
    Box(
        GlanceModifier
            .background(fundo)
            .cornerRadius(14.dp)
            .padding(start = if (naBanda) 11.dp else 16.dp, end = if (naBanda) 11.dp else 16.dp, top = 4.dp, bottom = 4.dp)
            .clickable(actionRunCallback<NavCallback>(actionParametersOf(DirKey to dir)))
    ) {
        Text(texto, style = estilo(cor, if (naBanda) 19 else 22, forte = true, centro = true), maxLines = 1)
    }
}

@Composable
private fun LinhaItem(v: Visual, item: Item, compacto: Boolean, pilula: Boolean, podeMarcar: Boolean) {
    val cor = if (item.isEvent) v.p.marca else v.p.destaque
    val sobre = if (item.isEvent) v.p.sobreMarca else v.p.sobreDestaque
    val txt = if (item.done) v.p.textoSuave.copy(alpha = 0.55f) else v.p.texto
    if (Store.confirmarId == item.id && !item.done) {
        // confirmação: "Marcar como feita?  Sim | Não"
        Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
            Row(
                GlanceModifier
                    .fillMaxWidth()
                    .background(v.linha)
                    .cornerRadius(16.dp)
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(item.title, style = estilo(v.p.textoSuave, 11), maxLines = 1)
                    Text("Marcar como feita?", style = estilo(v.p.texto, 14, forte = true), maxLines = 1)
                }
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    GlanceModifier
                        .background(v.p.destaque)
                        .cornerRadius(14.dp)
                        .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                        .clickable(actionRunCallback<AlternarCallback>(actionParametersOf(IdKey to item.id)))
                ) {
                    Text("Sim", style = estilo(v.p.sobreDestaque, 14, forte = true), maxLines = 1)
                }
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    GlanceModifier
                        .background(v.p.texto.copy(alpha = 0.18f))
                        .cornerRadius(14.dp)
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
                        .clickable(actionRunCallback<CancelarCallback>())
                ) {
                    Text("Não", style = estilo(v.p.texto, 14, forte = true), maxLines = 1)
                }
            }
        }
        return
    }
    Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(
            GlanceModifier
                .fillMaxWidth()
                .background(v.linha)
                .cornerRadius(16.dp)
                .padding(start = 8.dp, end = 8.dp, top = if (compacto) 5.dp else 8.dp, bottom = if (compacto) 5.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val marca = GlanceModifier.size(30.dp)
            Image(
                ImageProvider(Bmp.marca(if (podeMarcar || item.done) cor.toArgb() else cor.copy(alpha = 0.4f).toArgb(), item.done)),
                null,
                when {
                    item.done -> marca.clickable(actionRunCallback<AlternarCallback>(actionParametersOf(IdKey to item.id)))
                    podeMarcar -> marca.clickable(actionRunCallback<PedirCallback>(actionParametersOf(IdKey to item.id)))
                    else -> marca
                }
            )
            Column(GlanceModifier.defaultWeight().padding(start = 9.dp)) {
                Text(item.title, style = estilo(txt, 14, forte = true, riscado = item.done), maxLines = 1)
                if (!compacto) {
                    Text(
                        if (item.done) "Feito ✔" else if (item.isEvent) "Compromisso" else "Tarefa",
                        style = estilo(v.p.textoSuave, 11),
                        maxLines = 1
                    )
                }
            }
            if (pilula && item.minuteOfDay >= 0) {
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    GlanceModifier
                        .background(if (item.done) cor.copy(alpha = 0.45f) else cor)
                        .cornerRadius(11.dp)
                        .padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 3.dp)
                ) {
                    Text(fmtHora(item.minuteOfDay), style = estilo(sobre, 12, forte = true), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun VazioDia(v: Visual, total: Int) {
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (total == 0) "Dia livre" else "Tudo feito! 🎉",
                style = estilo(v.p.texto, 16, forte = true, centro = true)
            )
            Text(
                if (total == 0) "Nada marcado neste dia" else "Bom trabalho, Santo Pecado",
                style = estilo(v.p.textoSuave, 12, centro = true),
                maxLines = 2
            )
        }
    }
}

@Composable
private fun ConteudoHoje() {
    val v = visual()
    val tam = LocalSize.current
    val offDia = Store.widgetDia.coerceIn(0, 1)
    val hoje = LocalDate.now().plusDays(offDia.toLong())
    val dia = hoje.toEpochDay()
    val rotulo = if (offDia == 0) "HOJE" else "AMANHÃ"
    val todos = Store.items.toList()
    val lista = doDia(todos, dia)
    val pend = lista.count { !it.done }
    val feitas = lista.size - pend
    val prog = if (lista.isEmpty()) 0f else feitas.toFloat() / lista.size
    val largo = tam.width >= 200.dp
    val alto = tam.height >= 200.dp
    val paginas = lista.chunked(5)
    val nPag = maxOf(1, paginas.size)
    val pag = Store.widgetPag.coerceIn(0, nPag - 1)
    val naPagina = paginas.getOrElse(pag) { emptyList() }
    val podeMarcar = dia <= LocalDate.now().toEpochDay()

    if (!largo && !alto) {
        // 2x2: o essencial — quantas faltam e qual é a próxima
        val prox = lista.firstOrNull { !it.done }
        Moldura(v, tam, 38f, -1f, false,
            cabecalho = {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        ImageProvider(Bmp.arte(Logos.tridente, v.bandaTexto.toArgb(), 110)),
                        null, GlanceModifier.width(24.dp).height(20.dp)
                    )
                    Spacer(GlanceModifier.width(7.dp))
                    Text(
                        "$rotulo ›",
                        style = estilo(v.bandaTexto, 13, forte = true), maxLines = 1,
                        modifier = GlanceModifier.clickable(
                            actionRunCallback<DiaCallback>(actionParametersOf(DiaKey to (1 - offDia)))
                        )
                    )
                    Spacer(GlanceModifier.defaultWeight())
                    Text("$feitas/${lista.size}", style = estilo(v.bandaTexto, 13, forte = true), maxLines = 1)
                }
            },
            corpo = {
                if (prox == null) {
                    VazioDia(v, lista.size)
                } else {
                    Column(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("$pend", style = estilo(v.p.texto, 34, forte = true))
                            Spacer(GlanceModifier.width(5.dp))
                            Text(
                                if (pend == 1) "falta hoje" else "faltam hoje",
                                style = estilo(v.p.textoSuave, 12, forte = true), maxLines = 1
                            )
                        }
                        Spacer(GlanceModifier.height(3.dp))
                        Text(prox.title, style = estilo(v.p.texto, 13, forte = true), maxLines = 2)
                        if (prox.minuteOfDay >= 0) {
                            Text(fmtHora(prox.minuteOfDay), style = estilo(v.p.destaque, 12, forte = true))
                        }
                    }
                }
            }
        )
    } else {
        Moldura(v, tam, if (alto) 70f else 42f, if (alto) prog else -1f, alto,
            cabecalho = {
                CabecalhoDia(v, offDia, dataCurta(hoje), "$feitas/${lista.size}", alto, !alto)
            },
            corpo = {
                Column(GlanceModifier.fillMaxSize()) {
                    Box(GlanceModifier.fillMaxWidth().defaultWeight()) {
                        if (lista.isEmpty()) {
                            VazioDia(v, lista.size)
                        } else {
                            LazyColumn(GlanceModifier.fillMaxSize()) {
                                items(naPagina, itemId = { it.id }) {
                                    LinhaItem(v, it, !alto, largo, podeMarcar)
                                }
                            }
                        }
                    }
                    if (alto) {
                        Row(
                            GlanceModifier.fillMaxWidth().padding(top = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SetaNav(v, "‹", -1, false)
                            Spacer(GlanceModifier.defaultWeight())
                            Text(
                                "$rotulo · ${pag + 1}/$nPag",
                                style = estilo(v.p.textoSuave, 12, forte = true, centro = true),
                                maxLines = 1
                            )
                            Spacer(GlanceModifier.defaultWeight())
                            SetaNav(v, "›", 1, false)
                        }
                    }
                }
            }
        )
    }
}

class WidgetHoje : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Store.init(context)
        provideContent { ConteudoHoje() }
    }
}

class WidgetHojeReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetHoje()
}

// ------------------------------------------------------------------ widget 2: anel + próxima tarefa

@Composable
private fun ConteudoProgresso() {
    val v = visual()
    val tam = LocalSize.current
    val dia = LocalDate.now().toEpochDay()
    val todos = Store.items.toList()
    val total = todos.count { it.epochDay == dia }
    val pend = proximas(todos, dia)
    val feitas = total - pend.size
    val prog = if (total == 0) 0f else feitas.toFloat() / total
    val anel = ImageProvider(
        Bmp.anel(prog, v.p.destaque.toArgb(), v.p.texto.copy(alpha = 0.18f).toArgb(), v.p.texto.toArgb())
    )
    val prox = pend.firstOrNull()
    Moldura(v, tam, 0f, -1f, false, cabecalho = {}) {
        if (tam.width >= 200.dp) {
            Row(
                GlanceModifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(anel, null, GlanceModifier.size(84.dp))
                Spacer(GlanceModifier.width(14.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text("PRÓXIMA", style = estilo(v.p.textoSuave, 11, forte = true))
                    Text(
                        prox?.title ?: if (total == 0) "Nada marcado" else "Tudo feito! 🎉",
                        style = estilo(v.p.texto, 17, forte = true),
                        maxLines = 2
                    )
                    if (prox != null && prox.minuteOfDay >= 0) {
                        Spacer(GlanceModifier.height(3.dp))
                        Box(
                            GlanceModifier
                                .background(v.p.destaque)
                                .cornerRadius(11.dp)
                                .padding(start = 9.dp, end = 9.dp, top = 3.dp, bottom = 3.dp)
                        ) {
                            Text(fmtHora(prox.minuteOfDay), style = estilo(v.p.sobreDestaque, 12, forte = true))
                        }
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    Text("$feitas de $total feitas hoje", style = estilo(v.p.textoSuave, 12))
                }
            }
        } else {
            Column(
                GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(anel, null, GlanceModifier.size(72.dp))
                Spacer(GlanceModifier.height(6.dp))
                Text("$feitas de $total", style = estilo(v.p.texto, 13, forte = true, centro = true))
            }
        }
    }
}

class WidgetProgresso : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Store.init(context)
        provideContent { ConteudoProgresso() }
    }
}

class WidgetProgressoReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetProgresso()
}

// ------------------------------------------------------------------ widget 3: calendário do mês

@Composable
private fun ConteudoMes() {
    val v = visual()
    val tam = LocalSize.current
    val hoje = LocalDate.now()
    val ym = YearMonth.from(hoje)
    val todos = Store.items.toList()
    val offset = ym.atDay(1).dayOfWeek.value % 7
    val dias = ym.lengthOfMonth()
    val semanas = (offset + dias + 6) / 7
    val nome = ym.month.getDisplayName(JTextStyle.FULL, PTW).uppercase()
    Moldura(v, tam, 40f, -1f, false,
        cabecalho = { Cabecalho(v, nome, null, "${ym.year}") }
    ) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth()) {
                for (l in listOf("D", "S", "T", "Q", "Q", "S", "S")) {
                    Box(GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
                        Text(l, style = estilo(v.p.textoSuave, 11, forte = true, centro = true))
                    }
                }
            }
            for (w in 0 until semanas) {
                Row(GlanceModifier.fillMaxWidth().defaultWeight()) {
                    for (c in 0 until 7) {
                        val n = w * 7 + c - offset + 1
                        Box(
                            GlanceModifier.defaultWeight().fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (n in 1..dias) {
                                val d = ym.atDay(n)
                                val doD = todos.filter { it.epochDay == d.toEpochDay() }
                                if (d == hoje) {
                                    Box(
                                        GlanceModifier
                                            .size(27.dp)
                                            .background(v.p.destaque)
                                            .cornerRadius(14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "$n",
                                            style = estilo(v.p.sobreDestaque, 12, forte = true, centro = true)
                                        )
                                    }
                                } else {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("$n", style = estilo(v.p.texto, 12, centro = true))
                                        Text(
                                            if (doD.isEmpty()) " " else "•",
                                            style = estilo(
                                                if (doD.all { it.done }) Color(0xFF2E9E5B) else v.p.destaque,
                                                8, forte = true, centro = true
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class WidgetMes : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Store.init(context)
        provideContent { ConteudoMes() }
    }
}

class WidgetMesReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetMes()
}

// ------------------------------------------------------------------ widget 4: gráfico da semana

@Composable
private fun ConteudoSemana() {
    val v = visual()
    val tam = LocalSize.current
    val dia = LocalDate.now().toEpochDay()
    val todos = Store.items.toList()
    val dias = (dia - 6..dia).toList()
    val totais = dias.map { d -> todos.count { it.epochDay == d } }
    val feitos = dias.map { d -> todos.count { it.epochDay == d && it.done } }
    val maximo = maxOf(1, totais.maxOrNull() ?: 1)
    val somaT = totais.sum()
    val somaF = feitos.sum()
    val taxa = if (somaT == 0) 0 else somaF * 100 / somaT
    val altMax = (tam.height.value - 112f).coerceIn(36f, 170f)
    Moldura(v, tam, 40f, -1f, false,
        cabecalho = { Cabecalho(v, "SEMANA", null, "$taxa%") }
    ) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(
                GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.Bottom
            ) {
                for (i in dias.indices) {
                    val t = totais[i]
                    val f = feitos[i]
                    val letra = LocalDate.ofEpochDay(dias[i]).dayOfWeek
                        .getDisplayName(JTextStyle.NARROW, PTW).uppercase()
                    Column(
                        GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            GlanceModifier.height(altMax.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (t > 0) {
                                Box(
                                    GlanceModifier
                                        .width(16.dp)
                                        .height((altMax * t / maximo).dp)
                                        .background(v.p.texto.copy(alpha = 0.18f))
                                        .cornerRadius(5.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    if (f > 0) {
                                        Box(
                                            GlanceModifier
                                                .fillMaxWidth()
                                                .height((altMax * f / maximo).dp)
                                                .background(v.p.destaque)
                                                .cornerRadius(5.dp)
                                        ) {}
                                    }
                                }
                            }
                        }
                        Text(
                            letra,
                            style = estilo(
                                if (dias[i] == dia) v.p.texto else v.p.textoSuave, 11,
                                forte = dias[i] == dia, centro = true
                            )
                        )
                    }
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            Text("$somaF de $somaT feitas", style = estilo(v.p.textoSuave, 12))
        }
    }
}

class WidgetSemana : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Store.init(context)
        provideContent { ConteudoSemana() }
    }
}

class WidgetSemanaReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WidgetSemana()
}

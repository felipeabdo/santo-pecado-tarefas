package br.bsp.tarefas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import kotlin.math.cos
import kotlin.math.sin

/** Desenho vetorial (caminhos SVG) extraído do PDF de identidade visual do bloco. */
class Arte(val x: Float, val y: Float, val w: Float, val h: Float, val caminhos: List<String>) {
    val razao: Float get() = w / h
}

/** Desenha a arte esticando para caber em [modifier], mantendo a proporção e centralizando. */
@Composable
fun ArteImg(arte: Arte, cor: Color, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val paths = remember(arte) { arte.caminhos.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier) {
        val s = minOf(size.width / arte.w, size.height / arte.h)
        val dx = (size.width - arte.w * s) / 2f
        val dy = (size.height - arte.h * s) / 2f
        withTransform({
            translate(dx, dy)
            scale(s, s, Offset.Zero)
            translate(-arte.x, -arte.y)
        }) {
            for (p in paths) drawPath(p, cor, alpha)
        }
    }
}

/** Arte com altura fixa; a largura segue a proporção original. */
@Composable
fun ArteAltura(
    arte: Arte,
    cor: Color,
    altura: Dp,
    modifier: Modifier = Modifier,
    alpha: Float = 1f
) {
    ArteImg(arte, cor, modifier.size(altura * arte.razao, altura), alpha)
}

@Composable
fun IconeCalendario(cor: Color, tam: Dp) {
    Canvas(Modifier.size(tam)) {
        val w = size.width
        val sw = w * 0.09f
        drawRoundRect(
            color = cor,
            topLeft = Offset(sw / 2f, w * 0.16f),
            size = Size(w - sw, w * 0.78f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(sw)
        )
        drawLine(cor, Offset(sw / 2f, w * 0.40f), Offset(w - sw / 2f, w * 0.40f), strokeWidth = sw)
        drawLine(cor, Offset(w * 0.32f, w * 0.05f), Offset(w * 0.32f, w * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(cor, Offset(w * 0.68f, w * 0.05f), Offset(w * 0.68f, w * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
        drawCircle(cor, radius = sw * 0.9f, center = Offset(w * 0.34f, w * 0.64f))
        drawCircle(cor, radius = sw * 0.9f, center = Offset(w * 0.66f, w * 0.64f))
    }
}

/** Espiral simples, inspirada nos redemoinhos da identidade. */
@Composable
fun Espirinha(cor: Color, tam: Dp, voltas: Float = 2.5f) {
    Canvas(Modifier.size(tam)) {
        val c = center
        val max = size.minDimension / 2f - size.minDimension * 0.07f
        val path = Path()
        path.moveTo(c.x, c.y)
        val passos = 90
        for (i in 1..passos) {
            val t = i.toFloat() / passos
            val a = t * voltas * 6.2832f
            val r = max * t
            path.lineTo(c.x + r * cos(a), c.y + r * sin(a))
        }
        drawPath(path, cor, style = Stroke(width = size.minDimension * 0.13f, cap = StrokeCap.Round))
    }
}

package br.bsp.tarefas

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Paleta oficial do Bloco Santo Pecado
val Laranja = Color(0xFFF9834E)
val Azul = Color(0xFF28799F)
val Creme = Color(0xFFF9F9EA)

// Tons de apoio (acessibilidade): texto escuro sobre laranja e azul mais fechado
val Tinta = Color(0xFF0F3D56)
val AzulTexto = Color(0xFF1F6483)
val AzulEscuro = Color(0xFF14405A)

enum class Tema(val rotulo: String) {
    NORMAL("Creme"),
    AZUL("Azul"),
    GLASS_LARANJA("Glass laranja"),
    GLASS_AZUL("Glass azul")
}

class Paleta(
    val glass: Boolean,
    val fundo: Brush,
    val texto: Color,
    val textoSuave: Color,
    val cartao: Color,
    val borda: Color,
    val destaque: Color,
    val sobreDestaque: Color,
    val marca: Color,
    val sobreMarca: Color,
    val hero: Brush,
    val heroTexto: Color,
    val heroArte: Color,
    val solido: Color,
    val espiral: Color,
    val claro: Boolean
)

fun paletaDe(t: Tema): Paleta = when (t) {
    Tema.NORMAL -> Paleta(
        glass = false,
        fundo = SolidColor(Creme),
        texto = AzulTexto,
        textoSuave = AzulTexto.copy(alpha = 0.72f),
        cartao = Color.White,
        borda = Azul.copy(alpha = 0.14f),
        destaque = Laranja,
        sobreDestaque = Tinta,
        marca = Azul,
        sobreMarca = Creme,
        hero = SolidColor(Laranja),
        heroTexto = Tinta,
        heroArte = Creme,
        solido = Creme,
        espiral = Laranja.copy(alpha = 0.14f),
        claro = true
    )
    Tema.AZUL -> Paleta(
        glass = false,
        fundo = SolidColor(Azul),
        texto = Creme,
        textoSuave = Creme.copy(alpha = 0.78f),
        cartao = Color(0x24FFFFFF),
        borda = Color(0x33FFFFFF),
        destaque = Laranja,
        sobreDestaque = Tinta,
        marca = Creme,
        sobreMarca = AzulTexto,
        hero = SolidColor(Laranja),
        heroTexto = Tinta,
        heroArte = Creme,
        solido = AzulTexto,
        espiral = Creme.copy(alpha = 0.09f),
        claro = false
    )
    Tema.GLASS_LARANJA -> Paleta(
        glass = true,
        fundo = Brush.verticalGradient(listOf(Laranja, Color(0xFFE0642E))),
        texto = Tinta,
        textoSuave = Tinta.copy(alpha = 0.75f),
        cartao = Color(0x4DFFFFFF),
        borda = Color(0x80FFFFFF),
        destaque = Azul,
        sobreDestaque = Creme,
        marca = Creme,
        sobreMarca = Tinta,
        hero = Brush.linearGradient(listOf(Color(0x73FFFFFF), Color(0x26FFFFFF))),
        heroTexto = Tinta,
        heroArte = Creme,
        solido = Creme,
        espiral = Creme.copy(alpha = 0.24f),
        claro = true
    )
    Tema.GLASS_AZUL -> Paleta(
        glass = true,
        fundo = Brush.verticalGradient(listOf(Azul, AzulEscuro)),
        texto = Color.White,
        textoSuave = Color.White.copy(alpha = 0.76f),
        cartao = Color(0x29FFFFFF),
        borda = Color(0x4DFFFFFF),
        destaque = Laranja,
        sobreDestaque = Tinta,
        marca = Creme,
        sobreMarca = Tinta,
        hero = Brush.linearGradient(listOf(Laranja, Color(0xFFE0642E))),
        heroTexto = Tinta,
        heroArte = Creme,
        solido = AzulEscuro,
        espiral = Laranja.copy(alpha = 0.22f),
        claro = false
    )
}

val LocalPaleta = staticCompositionLocalOf { paletaDe(Tema.NORMAL) }

@Composable
fun BspTheme(content: @Composable () -> Unit) {
    val tema = runCatching { Tema.valueOf(Store.themeName) }.getOrDefault(Tema.NORMAL)
    val p = paletaDe(tema)
    val scheme = lightColorScheme(
        primary = p.destaque,
        onPrimary = p.sobreDestaque,
        surface = p.solido,
        onSurface = p.texto,
        background = p.solido,
        onBackground = p.texto,
        secondaryContainer = p.destaque.copy(alpha = 0.35f),
        onSecondaryContainer = p.texto,
        surfaceVariant = p.cartao,
        onSurfaceVariant = p.textoSuave,
        outline = p.texto.copy(alpha = 0.45f),
        outlineVariant = p.texto.copy(alpha = 0.2f)
    )
    // Ícones da barra de status/navegação legíveis: escuros nos fundos claros.
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, view)
            c.isAppearanceLightStatusBars = p.claro
            c.isAppearanceLightNavigationBars = p.claro
        }
    }
    CompositionLocalProvider(
        LocalPaleta provides p,
        LocalContentColor provides p.texto
    ) {
        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize().background(p.fundo)) {
                // Redemoinho grande da identidade, ao fundo
                ArteImg(
                    Logos.espiralFundo,
                    p.espiral,
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .aspectRatio(Logos.espiralFundo.razao)
                )
                ArteImg(
                    Logos.espiralFundo,
                    p.espiral.copy(alpha = p.espiral.alpha * 0.6f),
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .aspectRatio(Logos.espiralFundo.razao)
                        .graphicsLayer { rotationZ = 180f }
                )
                Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                    content()
                }
            }
        }
    }
}

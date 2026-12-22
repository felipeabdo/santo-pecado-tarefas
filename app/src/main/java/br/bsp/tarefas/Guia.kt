package br.bsp.tarefas

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Posições (na janela) dos elementos que o tour destaca. */
object GuiaAlvos {
    val mapa = mutableStateMapOf<String, Rect>()
}

fun Modifier.alvo(id: String): Modifier = this.onGloballyPositioned { GuiaAlvos.mapa[id] = it.boundsInRoot() }

private class Passo(
    val aba: Int,
    val alvo: String?,
    val icone: String,
    val titulo: String,
    val texto: String,
    val demo: @Composable () -> Unit
)

// ------------------------------------------------------------------ demonstrações animadas

@Composable
private fun Ciclo(n: Int, ms: Long = 900, conteudo: @Composable (Int) -> Unit) {
    var fase by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ms)
            fase = (fase + 1) % n
        }
    }
    conteudo(fase)
}

@Composable
private fun CaixaDemo(conteudo: @Composable () -> Unit) {
    val p = LocalPaleta.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(p.destaque.copy(alpha = 0.10f))
            .border(1.dp, p.borda, RoundedCornerShape(18.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { conteudo() }
}

@Composable
private fun Bolinha(marcada: Boolean) {
    val p = LocalPaleta.current
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (marcada) p.destaque else Color.Transparent)
            .border(2.dp, if (marcada) p.destaque else p.textoSuave, CircleShape),
        contentAlignment = Alignment.Center
    ) { if (marcada) Text("✓", color = p.sobreDestaque, fontSize = 13.sp, fontWeight = FontWeight.Black) }
}

@Composable
private fun DemoTarefa() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(4) { f ->
        val feito = f >= 2
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Bolinha(feito)
            Text(
                "Comprar pão", color = if (feito) p.textoSuave else p.texto, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                textDecoration = if (feito) TextDecoration.LineThrough else TextDecoration.None
            )
        }
        Text(if (feito) "✔ Concluída" else "👆 toque no círculo", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoArrastar() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(2, 1300) { f ->
        val x by animateDpAsState(if (f == 0) (-30).dp else 30.dp, tween(700), label = "x")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Hoje", color = if (f == 0) p.sobreDestaque else p.textoSuave, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (f == 0) p.destaque else Color.Transparent)
                    .border(1.dp, p.borda, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 5.dp)
            )
            Text(
                "Amanhã", color = if (f == 1) p.sobreDestaque else p.textoSuave, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (f == 1) p.destaque else Color.Transparent)
                    .border(1.dp, p.borda, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
        Box(Modifier.height(34.dp).fillMaxWidth()) {
            Text("👆", fontSize = 26.sp, modifier = Modifier.align(Alignment.Center).graphicsLayer { translationX = x.toPx() })
        }
        Text(if (f == 0) "3 tarefas de hoje" else "2 tarefas de amanhã", color = p.texto, fontSize = 14.sp)
    }
}

@Composable
private fun DemoDigitando(frase: String, resultado: String) = CaixaDemo {
    val p = LocalPaleta.current
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            n = 0
            while (n < frase.length) {
                delay(55)
                n++
            }
            delay(2200)
        }
    }
    Text(
        frase.take(n) + "▏", color = p.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.cartao).padding(10.dp)
    )
    Text(if (n >= frase.length) resultado else " ", color = p.destaque, fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun DemoChips(itens: List<String>) = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(itens.size + 1, 800) { f ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itens.take(3).forEachIndexed { k, t -> ChipDemo(t, k < f) }
        }
        if (itens.size > 3) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itens.drop(3).forEachIndexed { k, t -> ChipDemo(t, k + 3 < f) }
        }
    }
}

@Composable
private fun ChipDemo(t: String, ligado: Boolean) {
    val p = LocalPaleta.current
    val a by animateFloatAsState(if (ligado) 1f else 0.18f, tween(400), label = "chip")
    Text(
        t, color = p.texto, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.graphicsLayer { alpha = a }.clip(RoundedCornerShape(50))
            .background(p.destaque.copy(alpha = 0.25f)).border(1.dp, p.borda, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun DemoCalendario() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(4, 1000) { f ->
        val sel = 4 + f * 5
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (r in 0 until 3) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (c in 1..7) {
                        val d = r * 7 + c
                        val s = d == sel
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(if (s) p.destaque else Color.Transparent),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                d.toString(), fontSize = 12.sp, fontWeight = if (s) FontWeight.Black else FontWeight.Medium,
                                color = if (s) p.sobreDestaque else if (d % 4 == 0) p.destaque else p.texto
                            )
                        }
                    }
                }
            }
        }
        Text("Toque num dia para ver ou criar itens", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoRotina() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(5, 800) { f ->
        Text("💧 Beber água · das 8h às 20h", color = p.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("08:00", "09:30", "11:00", "12:30").forEachIndexed { k, h -> ChipDemo(h, k <= f) }
        }
        Text("Repete todo dia, para sempre", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoNumeros() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(2, 1400) { f ->
        val alturas = listOf(30, 50, 22, 58, 44, 36, 54)
        Row(Modifier.height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            alturas.forEach { h ->
                val a by animateDpAsState(if (f == 0) 6.dp else h.dp, tween(800), label = "barra")
                Box(Modifier.width(18.dp).height(a).clip(RoundedCornerShape(6.dp)).background(p.destaque))
            }
        }
        Text("Feitas x não feitas, últimos 7 dias", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoAjustes() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(3, 1000) { f ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Color(0xFFF9834E), Color(0xFF28799F), Color(0xFFF9F9EA)).forEachIndexed { k, c ->
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(c)
                        .border(if (k == f) 3.dp else 1.dp, if (k == f) p.texto else p.borda, CircleShape)
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = f != 1, onCheckedChange = null)
            Text("Opções liga/desliga", color = p.textoSuave, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DemoAlarme() = CaixaDemo {
    val p = LocalPaleta.current
    val t = rememberInfiniteTransition(label = "alarme")
    val esc by t.animateFloat(1f, 1.07f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "e")
    Ciclo(4, 900) { f ->
        Text("⏰ 15:00", fontSize = 26.sp, fontWeight = FontWeight.Black, color = p.texto, modifier = Modifier.scale(esc))
        Text("Ligar pro dentista", color = p.texto, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Fiz ✔", color = p.sobreDestaque, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(p.destaque).padding(horizontal = 16.dp, vertical = 6.dp)
                    .scale(if (f == 3) 1.12f else 1f)
            )
            Text(
                "Ainda não", color = p.textoSuave, fontSize = 14.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.borda, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        Text(if (f == 3) "Confirmado!" else "Sem resposta, ele insiste de novo", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoWidget() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(5, 800) { f ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.cartao).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Hoje", color = p.destaque, fontWeight = FontWeight.Black, fontSize = 15.sp)
            listOf("Treino", "Reunião", "Estudar").forEachIndexed { k, t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Bolinha(f > k)
                    Text(t, color = p.texto, fontSize = 14.sp)
                }
            }
        }
        Text("Marque direto no widget, com confirmação", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoLista() = CaixaDemo {
    val p = LocalPaleta.current
    Ciclo(5, 800) { f ->
        Text("🧳 Férias · faltam 12 dias", color = p.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        listOf("Passaporte", "Carregador", "Protetor solar").forEachIndexed { k, t ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Bolinha(f > k + 1)
                Text(t, color = p.texto, fontSize = 14.sp)
            }
        }
        Text("Marque o que já conferiu ou comprou", color = p.textoSuave, fontSize = 13.sp)
    }
}

@Composable
private fun DemoAviso(texto: String, legenda: String) = CaixaDemo {
    val p = LocalPaleta.current
    val t = rememberInfiniteTransition(label = "aviso")
    val a by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Text(
        texto, color = p.texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = Modifier.graphicsLayer { alpha = a }.clip(RoundedCornerShape(14.dp)).background(p.cartao).padding(12.dp)
    )
    Text(legenda, color = p.textoSuave, fontSize = 13.sp, textAlign = TextAlign.Center)
}

@Composable
private fun DemoNenhum() {}

// ------------------------------------------------------------------ roteiro

private val PASSOS = listOf(
    Passo(0, null, "👋", "Bem-vindo!",
        "Vou te mostrar cada parte do app, destacando e demonstrando. Você pode fechar o tour quando quiser.") { DemoNenhum() },
    Passo(0, "tab0", "🏠", "Aba Hoje",
        "Aqui ficam as tarefas e compromissos do dia, sempre em primeiro lugar. Toque no círculo para concluir.") { DemoTarefa() },
    Passo(0, "tab0", "↔️", "Hoje e Amanhã",
        "Na aba Hoje, arraste a tela para o lado para ver as tarefas de amanhã e arraste de volta para voltar.") { DemoArrastar() },
    Passo(0, "fab", "➕", "Criar um item",
        "O botão + cria tarefas e compromissos, com data, hora e quanto tempo antes quer ser lembrado.") {
        DemoDigitando("Ligar pro dentista", "✔ Criado para amanhã, 15:00")
    },
    Passo(0, "fab", "⭐", "Detalhes do item",
        "Ao criar, você pode marcar como importante, definir o local, escolher a categoria e repetir (todo dia, dias úteis, semana ou mês).") {
        DemoChips(listOf("⭐ Importante", "📍 Clínica", "🏷 Saúde", "🔁 Toda semana"))
    },
    Passo(0, "mic", "🎤", "Comando por voz ou texto",
        "Fale ou digite um pedido e o app cria ou conclui por você. Funciona com a IA (chave Gemini) ou no modo simples.") {
        DemoDigitando("lembrar de ligar pro dentista amanhã às 15h", "✔ Criado: Ligar pro dentista, amanhã 15:00")
    },
    Passo(0, "fab", "📍", "Local, mapa e transporte",
        "O campo de local completa o endereço enquanto você digita e mostra uma prévia do mapa. Você pode abrir no Google Maps ou no Waze (a escolha fica em Ajustes) e já deixar o Uber ou o 99 pronto para o endereço.") {
        DemoDigitando("Av. Paulista, 1578", "Prévia do mapa e botão do Uber ou 99")
    },
    Passo(1, "tab1", "🗓️", "Calendário",
        "Veja o mês inteiro, toque num dia para ver ou criar itens e filtre por categoria. Categorias novas são criadas em Ajustes.") { DemoCalendario() },
    Passo(2, "tab2", "💧", "Lembretes do dia",
        "Avisos periódicos que você escolhe, como beber água: horário inicial e final, intervalo, grupo e repetição (todo dia ou a cada N dias, meses ou anos).") { DemoRotina() },
    Passo(3, "tab3", "🛒", "Listas: compras e viagem",
        "Crie listas de compras e check-ups de viagem. Na viagem há um modelo pronto por categoria, contagem de dias e um aviso às 20h da véspera se ainda faltar algo.") { DemoLista() },
    Passo(4, "tab4", "📊", "Números e IA",
        "Estatísticas por categoria: constância, rapidez depois do alarme e pontualidade. Com a sua chave Gemini, a IA aponta suas maiores dificuldades e sugere como melhorar.") { DemoNumeros() },
    Passo(5, "tab5", "⚙️", "Ajustes",
        "Temas do Bloco Santo Pecado, categorias, hora do planejamento diário, IA, permissões e este guia.") { DemoAjustes() },
    Passo(0, null, "⏰", "Alarme insistente",
        "Na hora, o alarme ocupa a tela toda, com som, vibração e foto ou vídeo se você quiser. Ele pergunta se você fez e insiste até a confirmação. Você pode pedir mais tempo (5 a 60 min) e, se várias tarefas tocarem juntas, elas aparecem numa lista única para dispensar as já feitas.") { DemoAlarme() },
    Passo(0, null, "🌅", "Planejamento do dia",
        "Se na hora definida em Ajustes o dia estiver sem tarefas, o app pergunta quais serão e repete a cada 5 minutos até você criar uma.") {
        DemoAviso("🔔 Quais são as tarefas de hoje?", "Repete a cada 5 min")
    },
    Passo(0, null, "🧩", "Widgets",
        "Quatro widgets: Hoje, Progresso, Mês e Semana. No Hoje você marca tarefas e alterna Hoje/Amanhã sem abrir o app.") { DemoWidget() },
    Passo(0, null, "🎉", "Pronto!", "Agora é só usar. Para rever o tour, ative a opção em Ajustes.") { DemoNenhum() }
)

// ------------------------------------------------------------------ overlay do tour

@Composable
fun GuiaTour(onAba: (Int) -> Unit, onFechar: () -> Unit) {
    val p = LocalPaleta.current
    val dens = LocalDensity.current
    var i by remember { mutableIntStateOf(0) }
    val passo = PASSOS[i]
    val ultimo = i == PASSOS.lastIndex

    LaunchedEffect(i) { onAba(passo.aba) }

    // O overlay pode estar deslocado da raiz (barra de status); os alvos são medidos na raiz.
    var origem by remember { mutableStateOf(Offset.Zero) }
    val alvo = passo.alvo?.let { GuiaAlvos.mapa[it] }?.translate(Offset(-origem.x, -origem.y))
    val folga = with(dens) { 8.dp.toPx() }
    val pulso by rememberInfiniteTransition(label = "pulso")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p")
    val ex = with(dens) { 5.dp.toPx() } * pulso

    var ultimoRect by remember { mutableStateOf<Rect?>(null) }
    if (alvo != null) ultimoRect = alvo
    val alvoRect = ultimoRect
    val e = tween<Float>(450)
    val l by animateFloatAsState((alvoRect?.left ?: 0f) - folga, e, label = "l")
    val t by animateFloatAsState((alvoRect?.top ?: 0f) - folga, e, label = "t")
    val r by animateFloatAsState((alvoRect?.right ?: 0f) + folga, e, label = "r")
    val b by animateFloatAsState((alvoRect?.bottom ?: 0f) + folga, e, label = "b")

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origem = it.positionInRoot() }
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        val altura = with(dens) { maxHeight.toPx() }
        Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            drawRect(Color.Black.copy(alpha = 0.74f))
            if (alvo != null && alvoRect != null) {
                val tl = Offset(l - ex, t - ex)
                val tam = Size((r - l) + 2 * ex, (b - t) + 2 * ex)
                val raio = CornerRadius(22.dp.toPx())
                drawRoundRect(Color.Transparent, tl, tam, raio, blendMode = BlendMode.Clear)
                drawRoundRect(p.destaque, tl, tam, raio, style = Stroke(width = 3.dp.toPx()))
            }
        }

        val noTopo = alvo != null && alvo.center.y > altura * 0.45f
        val posicao = when {
            alvo == null -> Alignment.Center
            noTopo -> Alignment.TopCenter
            else -> Alignment.BottomCenter
        }
        Column(
            Modifier
                .align(posicao)
                .statusBarsPadding()
                .padding(16.dp)
                .padding(bottom = if (alvo != null && !noTopo) 110.dp else 0.dp)
                .fillMaxWidth()
                .heightIn(max = (maxHeight - 40.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(p.solido)
                .border(1.dp, p.borda, RoundedCornerShape(26.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(passo.icone, fontSize = 30.sp)
                Column(Modifier.weight(1f)) {
                    Text("${i + 1} de ${PASSOS.size}", color = p.textoSuave, fontSize = 12.sp)
                    Text(passo.titulo, color = p.texto, fontSize = 20.sp, fontWeight = FontWeight.Black)
                }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(passo.texto, color = p.texto, fontSize = 15.sp)
                key(i) { passo.demo() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onFechar) { Text(if (ultimo) "" else "Fechar") }
                Row {
                    if (i > 0) TextButton(onClick = { i-- }) { Text("Anterior") }
                    TextButton(onClick = { if (ultimo) onFechar() else i++ }) {
                        Text(if (ultimo) "Concluir" else "Próximo", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AjustesGuia() {
    val p = LocalPaleta.current
    Cartao {
        Text("Guia de uso", color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mostrar no próximo acesso (uma vez)", color = p.texto, fontSize = 15.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = Store.guiaProxima,
                onCheckedChange = { Store.guardarGuia(Store.guiaVisto, it, false) }
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mostrar sempre ao abrir o app", color = p.texto, fontSize = 15.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = Store.guiaSempre,
                onCheckedChange = { Store.guardarGuia(Store.guiaVisto, false, it) }
            )
        }
        Text("Com as duas desmarcadas, o guia não aparece mais.", color = p.textoSuave, fontSize = 13.sp)
    }
}

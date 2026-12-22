package br.bsp.tarefas

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private val PT = Locale("pt", "BR")
val Vermelho = Color(0xFFE5484D)
private val Verde = Color(0xFF2E9E5B)

fun fmtHora(min: Int): String = if (min < 0) "sem hora" else "%02d:%02d".format(min / 60, min % 60)

fun fmtData(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

private fun maiuscula(s: String): String = s.replaceFirstChar { it.uppercase() }

@Composable
fun rememberHoje(): LocalDate {
    var d by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            d = LocalDate.now()
        }
    }
    return d
}

/** Dias seguidos (até hoje/ontem) em que todos os itens do dia foram feitos. */
fun sequencia(todos: List<Item>, hoje: Long): Int {
    fun completo(dia: Long): Boolean {
        val l = todos.filter { it.epochDay == dia }
        return l.isNotEmpty() && l.all { it.done }
    }
    var dia = if (completo(hoje)) hoje else hoje - 1
    var s = 0
    while (s < 365 && completo(dia)) {
        s++
        dia--
    }
    return s
}

// ---------------------------------------------------------------- componentes base

@Composable
fun Cartao(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(24.dp)
    val clique = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Column(
        modifier
            .fillMaxWidth()
            .clip(forma)
            .background(p.cartao)
            .border(1.dp, p.borda, forma)
            .then(clique)
            .padding(padding),
        content = content
    )
}

@Composable
fun Secao(titulo: String, contagem: Int? = null) {
    val p = LocalPaleta.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Espirinha(p.destaque, 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            titulo.uppercase(),
            color = p.texto,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            letterSpacing = 1.4.sp
        )
        if (contagem != null) {
            Spacer(Modifier.width(8.dp))
            Text("$contagem", color = p.textoSuave, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
fun Rotulo(texto: String) {
    val p = LocalPaleta.current
    Text(
        texto.uppercase(),
        color = p.textoSuave,
        fontWeight = FontWeight.Black,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp
    )
}

@Composable
fun Pilula(texto: String, selecionado: Boolean, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(50)
    Box(
        Modifier
            .clip(forma)
            .background(if (selecionado) p.destaque else Color.Transparent)
            .border(1.5.dp, if (selecionado) p.destaque else p.texto.copy(alpha = 0.3f), forma)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            texto,
            color = if (selecionado) p.sobreDestaque else p.texto,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun Anel(progresso: Float, cor: Color, trilho: Color, texto: String, corTexto: Color, tam: Dp) {
    Box(Modifier.size(tam), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = size.minDimension * 0.13f
            val d = size.minDimension - sw
            val topo = Offset(sw / 2f, sw / 2f)
            val tamanho = Size(d, d)
            drawArc(trilho, 0f, 360f, false, topLeft = topo, size = tamanho, style = Stroke(sw))
            drawArc(
                cor, -90f, 360f * progresso, false,
                topLeft = topo, size = tamanho, style = Stroke(sw, cap = StrokeCap.Round)
            )
        }
        Text(texto, color = corTexto, fontWeight = FontWeight.Black, fontSize = 17.sp)
    }
}

@Composable
fun Vazio(texto: String, onNova: (() -> Unit)? = null) {
    val p = LocalPaleta.current
    Cartao {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ArteAltura(Logos.espirais, p.marca, 26.dp, alpha = 0.7f)
            Spacer(Modifier.height(10.dp))
            Text(texto, color = p.textoSuave, textAlign = TextAlign.Center, fontSize = 15.sp)
            if (onNova != null) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = onNova, shape = RoundedCornerShape(16.dp)) {
                    Text("+ Nova", fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- cartão de item

@Composable
fun ItemCard(item: Item, hoje: Long, onEditar: (Item) -> Unit, mostrarData: Boolean = false) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val naoFeita = !item.done && item.epochDay < hoje
    val podeMarcar = item.epochDay >= hoje
    val cor = if (item.isEvent) p.marca else p.destaque
    val sobre = if (item.isEvent) p.sobreMarca else p.sobreDestaque
    Cartao(padding = 14.dp, onClick = { onEditar(item) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (item.done) cor else Color.Transparent)
                    .border(2.5.dp, cor, CircleShape)
                    .clickable(enabled = podeMarcar) { Store.setDone(ctx, item, !item.done) },
                contentAlignment = Alignment.Center
            ) {
                if (item.done) {
                    Text("✓", color = sobre, fontWeight = FontWeight.Black, fontSize = 20.sp)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (item.importante) "⭐ " else "") + item.title,
                    color = if (item.done) p.textoSuave else p.texto,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(cor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        (if (mostrarData) fmtData(LocalDate.ofEpochDay(item.epochDay)) + "  ·  " else "") +
                            (if (item.isEvent) "Compromisso" else "Tarefa") + "  ·  " + fmtHora(item.minuteOfDay),
                        color = p.textoSuave,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (item.local.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "📍 " + item.local, color = p.textoSuave, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    BotoesLocal(item.local, item.transporte)
                }
                if (item.categoria.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    ChipCategoria(item.categoria)
                }
            }
            if (naoFeita) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Vermelho)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("NÃO FEITA", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- tela Hoje

@Composable
fun CabecalhoMarca() {
    val p = LocalPaleta.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ArteAltura(Logos.wmH, p.marca, 18.dp)
    }
}

@Composable
fun Hero(saudacao: String, hoje: LocalDate, feitas: Int, total: Int, pendentes: Int, seq: Int) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(32.dp)
    val alvo = if (total == 0) 0f else feitas.toFloat() / total
    val prog by animateFloatAsState(alvo, tween(800), label = "anel")
    val diaSemana = maiuscula(hoje.dayOfWeek.getDisplayName(JTextStyle.FULL, PT))
    val dataLonga = hoje.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT))
    val resumo = when {
        total == 0 -> "Dia livre por enquanto"
        pendentes == 0 -> "Tudo feito hoje! 🎉"
        pendentes == 1 -> "Falta 1 coisa hoje"
        else -> "Faltam $pendentes coisas hoje"
    }
    val sub = "$feitas de $total concluídas" + if (seq >= 2) "  ·  🔥 $seq dias seguidos" else ""
    Box(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(p.hero)
            .border(1.dp, p.borda, forma)
            .clipToBounds()
    ) {
        ArteImg(
            Logos.tridente,
            p.heroArte,
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 46.dp, y = 30.dp)
                .size(230.dp, 187.dp),
            alpha = 0.38f
        )
        Column(Modifier.padding(22.dp)) {
            Text(
                saudacao.uppercase(),
                color = p.heroTexto.copy(alpha = 0.8f),
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                letterSpacing = 1.6.sp
            )
            Text(diaSemana, color = p.heroTexto, fontWeight = FontWeight.Black, fontSize = 36.sp)
            Text(dataLonga, color = p.heroTexto, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Anel(
                    prog, p.heroTexto, p.heroTexto.copy(alpha = 0.2f),
                    "${(prog * 100).toInt()}%", p.heroTexto, 78.dp
                )
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(resumo, color = p.heroTexto, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text(sub, color = p.heroTexto.copy(alpha = 0.85f), fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun GraficoSemana(todos: List<Item>, dia: Long) {
    val p = LocalPaleta.current
    val dias = (dia - 6..dia).toList()
    val totais = dias.map { d -> todos.count { it.epochDay == d } }
    val feitos = dias.map { d -> todos.count { it.epochDay == d && it.done } }
    val maximo = maxOf(1, totais.maxOrNull() ?: 1)
    val somaTotal = totais.sum()
    val somaFeitos = feitos.sum()
    val taxa = if (somaTotal == 0) 0 else somaFeitos * 100 / somaTotal
    val naoFeitas = todos.count { !it.done && it.epochDay < dia && it.epochDay >= dia - 6 }
    Cartao {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            for (i in dias.indices) {
                val t = totais[i]
                val f = feitos[i]
                val letra = LocalDate.ofEpochDay(dias[i]).dayOfWeek
                    .getDisplayName(JTextStyle.NARROW, PT).uppercase()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(90.dp).width(20.dp), contentAlignment = Alignment.BottomCenter) {
                        if (t > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height((90f * t / maximo).dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(p.texto.copy(alpha = 0.16f))
                            ) {
                                if (f > 0) {
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .fillMaxHeight(f.toFloat() / t)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(p.destaque)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        letra,
                        color = if (dias[i] == dia) p.texto else p.textoSuave,
                        fontWeight = if (dias[i] == dia) FontWeight.Black else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "$somaFeitos de $somaTotal feitas ($taxa%)  ·  $naoFeitas não feitas",
            color = p.textoSuave,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PaginaHoje(onEditar: (Item) -> Unit, onNova: () -> Unit) {
    val hoje = rememberHoje()
    val dia = hoje.toEpochDay()
    val todos = Store.items.toList()
    val doDia = todos.filter { it.epochDay == dia }
        .sortedBy { if (it.minuteOfDay < 0) 9999 else it.minuteOfDay }
    val pendentes = doDia.filter { !it.done }
    val feitas = doDia.filter { it.done }
    val naoFeitas = todos
        .filter { !it.done && it.epochDay < dia && it.epochDay >= dia - 7 }
        .sortedByDescending { it.epochDay }
    val hora = LocalTime.now().hour
    val saudacao = when {
        hora < 12 -> "Bom dia"
        hora < 18 -> "Boa tarde"
        else -> "Boa noite"
    }
    val seq = sequencia(todos, dia)

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Hero(saudacao, hoje, feitas.size, doDia.size, pendentes.size, seq) }
        val importantes = todos
            .filter { it.importante && !it.done && it.epochDay >= dia }
            .sortedWith(compareBy({ it.epochDay }, { if (it.minuteOfDay < 0) 9999 else it.minuteOfDay }))
            .take(5)
        if (importantes.isNotEmpty()) {
            item { Secao("⭐ Importantes", importantes.size) }
            items(importantes, key = { "imp" + it.id }) { ItemCard(it, dia, onEditar, true) }
        }
        item { Secao("Pendentes de hoje", pendentes.size) }
        if (pendentes.isEmpty()) {
            item {
                Vazio(
                    if (doDia.isEmpty()) "Nada marcado para hoje. Toque em + para começar."
                    else "Tudo feito por hoje. Boa!",
                    if (doDia.isEmpty()) onNova else null
                )
            }
        }
        items(pendentes, key = { it.id }) { ItemCard(it, dia, onEditar) }
        if (naoFeitas.isNotEmpty()) {
            item { Secao("Não feitas · 7 dias", naoFeitas.size) }
            items(naoFeitas, key = { it.id }) { ItemCard(it, dia, onEditar) }
        }
        if (feitas.isNotEmpty()) {
            item { Secao("Feitas hoje", feitas.size) }
            items(feitas, key = { it.id }) { ItemCard(it, dia, onEditar) }
        }
        item { Secao("Últimos 7 dias") }
        item { GraficoSemana(todos, dia) }
    }
}

@Composable
private fun PaginaAmanha(onEditar: (Item) -> Unit, onNova: () -> Unit) {
    val hoje = rememberHoje()
    val amanha = hoje.plusDays(1)
    val dia = hoje.toEpochDay()
    val lista = Store.items.toList().filter { it.epochDay == dia + 1 }
        .sortedBy { if (it.minuteOfDay < 0) 9999 else it.minuteOfDay }
    val pend = lista.filter { !it.done }
    val titulo = maiuscula(amanha.dayOfWeek.getDisplayName(JTextStyle.FULL, PT)) +
        ", " + amanha.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT))
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Secao(titulo, lista.size) }
        if (lista.isEmpty()) {
            item { Vazio("Nada marcado para amanhã. Toque em + para planejar.", onNova) }
        }
        items(pend, key = { it.id }) { ItemCard(it, dia, onEditar) }
        items(lista.filter { it.done }, key = { it.id }) { ItemCard(it, dia, onEditar) }
    }
}

/** Carrossel: arraste para o lado (ou toque nas pílulas) para alternar entre hoje e amanhã. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HojeTela(onEditar: (Item) -> Unit, onNova: () -> Unit) {
    val estado = rememberPagerState(pageCount = { 2 })
    val escopo = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
            CabecalhoMarca()
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula("Hoje", estado.currentPage == 0) { escopo.launch { estado.animateScrollToPage(0) } }
                Pilula("Amanhã", estado.currentPage == 1) { escopo.launch { estado.animateScrollToPage(1) } }
            }
        }
        HorizontalPager(estado, Modifier.fillMaxSize()) { pg ->
            if (pg == 0) PaginaHoje(onEditar, onNova) else PaginaAmanha(onEditar, onNova)
        }
    }
}

// ---------------------------------------------------------------- tela Calendário

@Composable
fun CalendarioTela(onEditar: (Item) -> Unit, onNova: (LocalDate) -> Unit) {
    val p = LocalPaleta.current
    val hoje = rememberHoje()
    var mes by remember { mutableStateOf(YearMonth.from(hoje)) }
    var sel by remember { mutableStateOf(hoje) }
    var filtro by remember { mutableStateOf("") }
    val todos = Store.items.toList().filter { filtro.isBlank() || it.categoria == filtro }
    val doDia = todos.filter { it.epochDay == sel.toEpochDay() }
        .sortedBy { if (it.minuteOfDay < 0) 9999 else it.minuteOfDay }
    val nomeMes = maiuscula(mes.month.getDisplayName(JTextStyle.FULL, PT))
    val offset = mes.atDay(1).dayOfWeek.value % 7
    val dias = mes.lengthOfMonth()
    val semanas = (offset + dias + 6) / 7
    val tituloDia = maiuscula(sel.dayOfWeek.getDisplayName(JTextStyle.FULL, PT)) +
        ", " + sel.format(DateTimeFormatter.ofPattern("d 'de' MMMM", PT))

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { CabecalhoMarca() }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(nomeMes, color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black)
                    Text("${mes.year}", color = p.textoSuave, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                BotaoRedondo("‹") { mes = mes.minusMonths(1) }
                Spacer(Modifier.width(8.dp))
                BotaoRedondo("›") { mes = mes.plusMonths(1) }
            }
        }
        if (Store.categorias.isNotEmpty()) {
            item {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Pilula("Todas", filtro.isBlank()) { filtro = "" }
                    for (c in Store.categorias.toList()) Pilula(c, filtro == c) { filtro = c }
                }
            }
        }
        item {
            Cartao(padding = 12.dp) {
                Row(Modifier.fillMaxWidth()) {
                    for (l in listOf("D", "S", "T", "Q", "Q", "S", "S")) {
                        Text(
                            l, color = p.textoSuave, fontWeight = FontWeight.Black, fontSize = 12.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                for (w in 0 until semanas) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val n = w * 7 + c - offset + 1
                            if (n in 1..dias) {
                                val d = mes.atDay(n)
                                val doD = todos.filter { it.epochDay == d.toEpochDay() }
                                val selecionado = d == sel
                                val ehHoje = d == hoje
                                val fundo = if (selecionado) p.destaque else Color.Transparent
                                val corTexto = if (selecionado) p.sobreDestaque else p.texto
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(fundo)
                                        .then(
                                            if (ehHoje && !selecionado)
                                                Modifier.border(2.dp, p.destaque, CircleShape)
                                            else Modifier
                                        )
                                        .clickable { sel = d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "$n", color = corTexto,
                                            fontWeight = if (ehHoje || selecionado) FontWeight.Black else FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        )
                                        if (doD.isNotEmpty()) {
                                            val todasFeitas = doD.all { it.done }
                                            Box(
                                                Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when {
                                                            selecionado -> p.sobreDestaque
                                                            todasFeitas -> Verde
                                                            else -> p.destaque
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(Modifier.weight(1f).height(50.dp))
                            }
                        }
                    }
                }
            }
        }
        item { Secao(tituloDia, doDia.size) }
        if (doDia.isEmpty()) {
            item { Vazio("Nada neste dia.", { onNova(sel) }) }
        }
        items(doDia, key = { it.id }) { ItemCard(it, hoje.toEpochDay(), onEditar) }
    }
}

@Composable
fun BotaoRedondo(texto: String, onClick: () -> Unit) {
    val p = LocalPaleta.current
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(p.cartao)
            .border(1.dp, p.borda, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = p.texto, fontSize = 26.sp, fontWeight = FontWeight.Black)
    }
}

// ---------------------------------------------------------------- tela Ajustes

@Composable
fun AmostraTema(t: Tema, selecionado: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val q = paletaDe(t)
    val atual = LocalPaleta.current
    val forma = RoundedCornerShape(22.dp)
    Box(
        modifier
            .height(98.dp)
            .clip(forma)
            .background(q.fundo)
            .border(
                if (selecionado) 3.dp else 1.dp,
                if (selecionado) atual.destaque else q.borda,
                forma
            )
            .clickable(onClick = onClick)
    ) {
        ArteAltura(
            Logos.tridente, q.marca, 28.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(q.destaque)
        )
        Text(
            t.rotulo,
            color = q.texto,
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
        )
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .width(38.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(q.cartao)
        )
    }
}

@Composable
fun PermissaoLinha(ok: Boolean, titulo: String, desc: String, rotulo: String, onClick: () -> Unit) {
    val p = LocalPaleta.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(if (ok) Verde else Vermelho),
            contentAlignment = Alignment.Center
        ) {
            Text(if (ok) "✓" else "!", color = Color.White, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, color = p.texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(desc, color = p.textoSuave, fontSize = 12.sp)
        }
        if (!ok) {
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onClick,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text(rotulo, fontSize = 12.sp, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
fun AjustesTela() {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    var tick by remember { mutableIntStateOf(0) }
    val dono = LocalLifecycleOwner.current
    DisposableEffect(dono) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        dono.lifecycle.addObserver(obs)
        onDispose { dono.lifecycle.removeObserver(obs) }
    }
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val telaCheiaOk = tick >= 0 && (Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent())
    val notifOk = tick >= 0 && nm.areNotificationsEnabled()
    val sobreOk = tick >= 0 && Settings.canDrawOverlays(ctx)
    val clip = LocalClipboardManager.current
    val erro = remember(tick) {
        ctx.getSharedPreferences("bsp_crash", 0).getString("trace", null)
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 170.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { CabecalhoMarca() }
        item {
            Text("Ajustes", color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black)
        }
        item { Secao("Tema") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmostraTema(Tema.NORMAL, Store.themeName == Tema.NORMAL.name, Modifier.weight(1f)) {
                        Store.setTheme(Tema.NORMAL.name)
                    }
                    AmostraTema(Tema.AZUL, Store.themeName == Tema.AZUL.name, Modifier.weight(1f)) {
                        Store.setTheme(Tema.AZUL.name)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmostraTema(Tema.GLASS_LARANJA, Store.themeName == Tema.GLASS_LARANJA.name, Modifier.weight(1f)) {
                        Store.setTheme(Tema.GLASS_LARANJA.name)
                    }
                    AmostraTema(Tema.GLASS_AZUL, Store.themeName == Tema.GLASS_AZUL.name, Modifier.weight(1f)) {
                        Store.setTheme(Tema.GLASS_AZUL.name)
                    }
                }
            }
        }
        item { Secao("Cobrança") }
        item {
            Cartao {
                Text("Cobrar de novo a cada", color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Se você não confirmar que fez, o alarme volta nesse intervalo, até o fim do dia.",
                    color = p.textoSuave, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (m in listOf(2, 5, 10, 15, 30)) {
                        Pilula("$m min", Store.nagMinutes == m) { Store.setNag(m) }
                    }
                }
            }
        }
        item { Secao("Categorias") }
        item { AjustesMapa() }
        item { AjustesCategorias() }
        item { AjustesGuia() }
        item { Secao("IA e pergunta do porquê") }
        item { AjustesIa() }
        item { Secao("Permissões do alarme") }
        item {
            Cartao {
                PermissaoLinha(
                    telaCheiaOk, "Tela cheia no bloqueio",
                    "Abre o alarme sobre a tela bloqueada.", "Liberar"
                ) {
                    if (Build.VERSION.SDK_INT >= 34) {
                        ctx.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + ctx.packageName)
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                PermissaoLinha(
                    sobreOk, "Abrir com o celular em uso",
                    "Precisa de \"aparecer sobre outros apps\".", "Liberar"
                ) {
                    ctx.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + ctx.packageName)
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                PermissaoLinha(
                    notifOk, "Notificações",
                    "Mostra o aviso e o botão \"Já fiz\".", "Ligar"
                ) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
        item { Secao("Teste") }
        item {
            Cartao {
                Text(
                    "Toca o alarme em 10 segundos. Teste com o app aberto, em outro app e com a tela bloqueada.",
                    color = p.textoSuave, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val agora = System.currentTimeMillis()
                        val teste = Item(
                            id = agora, title = "Teste do alarme",
                            epochDay = LocalDate.now().toEpochDay(), minuteOfDay = -1,
                            isEvent = false, done = false, doneAtMillis = 0L, remind = false
                        )
                        Store.add(ctx, teste, agendar = false)
                        Scheduler.scheduleAt(ctx, teste, agora + 10_000L)
                    },
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Testar alarme em 10 s", fontWeight = FontWeight.Black) }
            }
        }
        if (erro != null) {
            item { Secao("Último erro do app") }
            item {
                Cartao {
                    Text(
                        erro.take(1800),
                        color = p.textoSuave,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { clip.setText(AnnotatedString(erro)) }) { Text("Copiar") }
                        OutlinedButton(onClick = {
                            ctx.getSharedPreferences("bsp_crash", 0).edit().remove("trace").commit()
                            tick++
                        }) { Text("Limpar") }
                    }
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArteAltura(Logos.wmStack, p.marca, 64.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Fase 3 · números e IA  ·  desde 2013",
                    color = p.textoSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ---------------------------------------------------------------- criar / editar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(diaInicial: LocalDate, editando: Item?, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var titulo by remember { mutableStateOf(editando?.title ?: "") }
    var data by remember {
        mutableStateOf(if (editando != null) LocalDate.ofEpochDay(editando.epochDay) else diaInicial)
    }
    var minutos by remember { mutableIntStateOf(editando?.minuteOfDay ?: -1) }
    var evento by remember { mutableStateOf(editando?.isEvent ?: false) }
    var lembrar by remember { mutableStateOf(editando?.remind ?: true) }
    var repete by remember { mutableStateOf("") }
    var local by remember { mutableStateOf(editando?.local ?: "") }
    var transporte by remember { mutableStateOf(editando?.transporte ?: "") }
    var importante by remember { mutableStateOf(editando?.importante ?: false) }
    var categoria by remember { mutableStateOf(editando?.categoria ?: "") }
    var som by remember { mutableStateOf(editando?.som ?: "") }
    var midia by remember { mutableStateOf(editando?.midia ?: "") }
    val pegarSom = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
            }
            som = "uri:$uri"
            Sons.prever(ctx, som)
        }
    }
    val pegarMidia = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
            }
            midia = uri.toString()
        }
    }
    DisposableEffect(Unit) { onDispose { Sons.pararPrevia() } }
    var mostraData by remember { mutableStateOf(false) }
    var mostraHora by remember { mutableStateOf(false) }
    val hoje = LocalDate.now()
    val atalhos = listOf(8 * 60, 12 * 60, 18 * 60, 21 * 60)

    ModalBottomSheet(
        onDismissRequest = onFechar,
        sheetState = estado,
        containerColor = p.solido,
        contentColor = p.texto
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                if (editando == null) "Nova" else "Editar",
                color = p.texto, fontSize = 26.sp, fontWeight = FontWeight.Black
            )
            OutlinedTextField(
                value = titulo,
                onValueChange = { titulo = it },
                placeholder = { Text("O que você precisa lembrar?") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3,
                shape = RoundedCornerShape(18.dp)
            )
            Rotulo("Tipo")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula("Tarefa", !evento) { evento = false }
                Pilula("Compromisso", evento) { evento = true }
            }
            LaunchedEffect(Nav.localRecebido) {
                val r = Nav.localRecebido
                if (r != null) {
                    local = r
                    Nav.localRecebido = null
                }
            }
            CampoLocal(local) { local = it }
            BotoesBuscaApp(local) { local = it }
            if (local.isNotBlank()) {
                PreviewMapa(local.trim())
                Text("Pedir transporte para este endereço", color = p.textoSuave, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pilula("Nenhum", transporte.isBlank()) { transporte = "" }
                    PilulaApp("Uber", "com.ubercab", transporte == "uber") { transporte = "uber" }
                    PilulaApp("99", "com.taxis99", transporte == "99") { transporte = "99" }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Importante ⭐", color = p.texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Aparece em destaque na tela Hoje.",
                        color = p.textoSuave, fontSize = 12.sp
                    )
                }
                Switch(checked = importante, onCheckedChange = { importante = it })
            }
            Rotulo("Categoria")
            SeletorCategoria(categoria) { categoria = it }
            Rotulo("Quando")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Pilula("Hoje", data == hoje) { data = hoje }
                Pilula("Amanhã", data == hoje.plusDays(1)) { data = hoje.plusDays(1) }
                val outro = data != hoje && data != hoje.plusDays(1)
                Pilula(if (outro) fmtData(data) else "Outro dia…", outro) { mostraData = true }
            }
            Rotulo("Hora")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Pilula("Sem hora", minutos < 0) { minutos = -1 }
                for (a in atalhos) {
                    Pilula(fmtHora(a), minutos == a) { minutos = a }
                }
                val outra = minutos >= 0 && minutos !in atalhos
                Pilula(if (outra) fmtHora(minutos) else "Outra…", outra) { mostraHora = true }
            }
            if (editando == null || editando.serie == 0L) {
                Rotulo("Repetir")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Pilula("Não", repete == "") { repete = "" }
                    Pilula("Todo dia", repete == "D") { repete = "D" }
                    Pilula("Dias úteis", repete == "U") { repete = "U" }
                    Pilula("Toda semana", repete == "W") { repete = "W" }
                    Pilula("Todo mês", repete == "M") { repete = "M" }
                }
            } else {
                val regra = Store.series[editando.serie]?.regra
                Rotulo(
                    "Repete: " + when (regra) {
                        "D" -> "todo dia"
                        "U" -> "dias úteis"
                        "W" -> "toda semana"
                        "M" -> "todo mês"
                        else -> "(série encerrada)"
                    }
                )
                if (regra != null) {
                    Pilula("Parar de repetir", false) {
                        Store.pararSerie(ctx, editando, false)
                        onFechar()
                    }
                }
            }
            Rotulo("Som do alarme (toque para ouvir)")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Pilula("Padrão", som.isBlank()) { som = ""; Sons.prever(ctx, "") }
                for (pr in Sons.presets) {
                    Pilula(pr.nome, som == "pre:" + pr.id) { som = "pre:" + pr.id; Sons.prever(ctx, som) }
                }
                Pilula(if (som.startsWith("uri:")) "Do celular ✔" else "Do celular…", som.startsWith("uri:")) {
                    pegarSom.launch(arrayOf("audio/*"))
                }
            }
            Rotulo("Foto ou vídeo no alarme")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Pilula("Nenhum", midia.isBlank()) { midia = "" }
                Pilula(if (midia.isBlank()) "Escolher…" else "Trocar…", midia.isNotBlank()) {
                    pegarMidia.launch(arrayOf("image/*", "video/*"))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lembrar e cobrar", color = p.texto, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Alarme em tela cheia, repetido até você confirmar.",
                        color = p.textoSuave, fontSize = 12.sp
                    )
                }
                Switch(checked = lembrar, onCheckedChange = { lembrar = it })
            }
            Button(
                onClick = {
                    if (editando == null) {
                        val novoId = Store.novoId()
                        val novo = Item(
                                id = novoId,
                                title = titulo.trim(),
                                epochDay = data.toEpochDay(),
                                minuteOfDay = minutos,
                                isEvent = evento,
                                done = false,
                                doneAtMillis = 0L,
                                remind = lembrar,
                                som = som,
                                midia = midia,
                                local = local.trim(),
                                importante = importante,
                                categoria = categoria,
                                transporte = if (local.isBlank()) "" else transporte
                            )
                        Store.add(ctx, novo)
                        if (repete.isNotEmpty()) Store.criarSerie(ctx, novo, repete)
                    } else {
                        val atual = editando.copy(
                            title = titulo.trim(),
                            epochDay = data.toEpochDay(),
                            minuteOfDay = minutos,
                            isEvent = evento,
                            remind = lembrar,
                            som = som,
                            midia = midia,
                            local = local.trim(),
                            importante = importante,
                            categoria = categoria,
                            transporte = if (local.isBlank()) "" else transporte
                        )
                        Store.update(ctx, atual)
                        if (repete.isNotEmpty() && editando.serie == 0L) Store.criarSerie(ctx, atual, repete)
                    }
                    onFechar()
                },
                enabled = titulo.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Text(
                    if (editando == null) "Salvar" else "Salvar alterações",
                    fontWeight = FontWeight.Black, fontSize = 17.sp
                )
            }
            if (editando != null) {
                TextButton(
                    onClick = {
                        Store.remove(ctx, editando.id)
                        onFechar()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (editando.serie != 0L) "Excluir só esta" else "Excluir", color = Vermelho, fontWeight = FontWeight.Bold) }
                if (editando.serie != 0L && Store.series.containsKey(editando.serie)) {
                    TextButton(
                        onClick = {
                            Store.pararSerie(ctx, editando, true)
                            onFechar()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Excluir esta e as próximas", color = Vermelho, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }

    if (mostraData) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = data.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { mostraData = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let {
                        data = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    mostraData = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = st) }
    }

    if (mostraHora) {
        val ini = if (minutos >= 0) minutos else 9 * 60
        val ts = rememberTimePickerState(initialHour = ini / 60, initialMinute = ini % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { mostraHora = false },
            confirmButton = {
                TextButton(onClick = {
                    minutos = ts.hour * 60 + ts.minute
                    mostraHora = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { mostraHora = false }) { Text("Cancelar") }
            },
            text = { TimePicker(state = ts) }
        )
    }
}

// ---------------------------------------------------------------- navegação

@Composable
fun IconeRelogio(cor: Color, tam: Dp) {
    Canvas(Modifier.size(tam)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.width * 0.42f
        drawCircle(cor, r, c, style = Stroke(width = size.width * 0.09f))
        drawLine(cor, c, Offset(c.x, c.y - r * 0.6f), strokeWidth = size.width * 0.09f)
        drawLine(cor, c, Offset(c.x + r * 0.45f, c.y + r * 0.2f), strokeWidth = size.width * 0.09f)
    }
}

@Composable
fun IconeBarras(cor: Color, tam: Dp) {
    Canvas(Modifier.size(tam)) {
        val w = size.width
        val larg = w * 0.2f
        val alturas = listOf(0.45f, 0.8f, 0.6f)
        for (i in 0..2) {
            val h = size.height * alturas[i]
            drawRoundRect(
                cor,
                topLeft = Offset(w * 0.08f + i * (larg + w * 0.1f), size.height - h),
                size = Size(larg, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(larg / 3f)
            )
        }
    }
}

@Composable
fun BarraAbas(aba: Int, onAba: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(32.dp)
    val nomes = listOf("Hoje", "Calendário", "Lembretes", "Listas", "Números", "Ajustes")
    Row(
        modifier
            .fillMaxWidth()
            .shadow(8.dp, forma)
            .clip(forma)
            .background(p.solido.copy(alpha = 0.97f))
            .border(1.dp, p.borda, forma)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        nomes.forEachIndexed { i, nome ->
            val sel = aba == i
            val cor = if (sel) p.destaque else p.textoSuave
            Column(
                Modifier
                    .weight(1f)
                    .alvo("tab$i")
                    .clip(RoundedCornerShape(26.dp))
                    .background(if (sel) p.destaque.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onAba(i) }
                    .padding(top = 9.dp, bottom = 9.dp, start = 2.dp, end = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(Modifier.height(26.dp), contentAlignment = Alignment.Center) {
                    when (i) {
                        0 -> ArteAltura(Logos.tridente, cor, 24.dp)
                        1 -> IconeCalendario(cor, 24.dp)
                        2 -> IconeRelogio(cor, 24.dp)
                        3 -> IconeLista(cor, 24.dp)
                        4 -> IconeBarras(cor, 24.dp)
                        else -> Espirinha(cor, 24.dp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    nome,
                    color = if (sel) p.texto else p.textoSuave,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun App() {
    val p = LocalPaleta.current
    var aba by remember { mutableIntStateOf(0) }
    var folha by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Item?>(null) }
    var diaNovo by remember { mutableStateOf(LocalDate.now()) }

    // Toque na notificação do "por quê?": abre a aba Números.
    LaunchedEffect(Nav.abrirPorque) {
        if (Nav.abrirPorque) {
            aba = 4
            Nav.abrirPorque = false
        }
    }

    // Toque na notificação "quais são as tarefas de hoje?": abre a criação de uma nova para hoje.
    // Endereço compartilhado pelo Google Maps ou Waze: vira o local de uma tarefa nova (ou da que está aberta).
    LaunchedEffect(Nav.localBruto) {
        val bruto = Nav.localBruto
        if (bruto != null) {
            Nav.localBruto = null
            val l = Geo.extrairLocal(bruto)
            if (l.isNotBlank()) {
                Nav.localRecebido = l
                if (!folha) {
                    editando = null
                    diaNovo = LocalDate.now()
                    folha = true
                }
            }
        }
    }

    LaunchedEffect(Nav.abrirListas) {
        if (Nav.abrirListas) {
            aba = 3
            Nav.abrirListas = false
        }
    }

    LaunchedEffect(Nav.abrirNova) {
        if (Nav.abrirNova) {
            aba = 0
            editando = null
            diaNovo = LocalDate.now()
            folha = true
            Nav.abrirNova = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (aba) {
            0 -> HojeTela(
                onEditar = { i -> editando = i; folha = true },
                onNova = { editando = null; diaNovo = LocalDate.now(); folha = true }
            )
            1 -> CalendarioTela(
                onEditar = { i -> editando = i; folha = true },
                onNova = { d -> editando = null; diaNovo = d; folha = true }
            )
            2 -> RotinasTela()
            3 -> ListasTela()
            4 -> EstatisticasTela()
            else -> AjustesTela()
        }
        if (aba < 2) {
            val ctxApp = androidx.compose.ui.platform.LocalContext.current
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 30.dp, bottom = 176.dp)
                    .shadow(8.dp, CircleShape)
                    .size(52.dp)
                    .alvo("mic")
                    .clip(CircleShape)
                    .background(p.cartao)
                    .clickable {
                        ctxApp.startActivity(
                            android.content.Intent(ctxApp, ComandoActivity::class.java)
                                .setAction(android.content.Intent.ACTION_VIEW)
                                .setData(android.net.Uri.parse("bsp://comando?voz=1"))
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("🎤", fontSize = 22.sp)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 22.dp, bottom = 100.dp)
                    .shadow(10.dp, CircleShape)
                    .size(64.dp)
                    .alvo("fab")
                    .clip(CircleShape)
                    .background(p.destaque)
                    .clickable {
                        editando = null
                        diaNovo = LocalDate.now()
                        folha = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = p.sobreDestaque, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
        }
        BarraAbas(
            aba, { aba = it },
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 10.dp, vertical = 12.dp)
        )
        // O guia é decidido uma vez por abertura do app (não some no meio ao fechar).
        var guiaAberto by remember { mutableStateOf(!Store.guiaVisto || Store.guiaProxima || Store.guiaSempre) }
        if (guiaAberto) {
            GuiaTour(onAba = { aba = it }) {
                guiaAberto = false
                aba = 0
                Store.guardarGuia(true, false, Store.guiaSempre)
            }
        }
    }
    if (folha) {
        ItemSheet(diaNovo, editando) { folha = false }
    }
}

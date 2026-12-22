package br.bsp.tarefas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

private val PTE = Locale("pt", "BR")

private val MOTIVOS = listOf(
    "Esqueci", "Sem tempo", "Sem energia/foco", "Era difícil começar",
    "Não era prioridade", "Imprevisto"
)

@Composable
fun BotaoIa(texto: String, ativo: Boolean = true, onClick: () -> Unit) {
    val p = LocalPaleta.current
    Text(
        texto,
        color = p.sobreDestaque,
        fontWeight = FontWeight.Black,
        fontSize = 14.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (ativo) p.destaque else p.destaque.copy(alpha = 0.45f))
            .clickable(enabled = ativo) { onClick() }
            .padding(horizontal = 18.dp, vertical = 11.dp)
    )
}

@Composable
private fun Numero(modifier: Modifier, valor: String, rotulo: String) {
    val p = LocalPaleta.current
    Cartao(modifier, padding = 12.dp) {
        Text(valor, color = p.texto, fontWeight = FontWeight.Black, fontSize = 28.sp)
        Text(rotulo, color = p.textoSuave, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun EstatisticasTela() {
    val p = LocalPaleta.current
    val hojeData = rememberHoje()
    val hoje = hojeData.toEpochDay()
    val todos = Store.items.toList()
    val e = Estatisticas.calcular(todos, hoje)
    val escopo = rememberCoroutineScope()
    var carregando by remember { mutableStateOf(false) }
    var carregandoDif by remember { mutableStateOf(false) }
    var avisoDif by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val agora = LocalTime.now().let { it.hour * 60 + it.minute }
    val perguntar = todos
        .filter {
            !it.done && Store.motivos[it.id] == null &&
                (it.epochDay in (hoje - 3)..(hoje - 1) || (it.epochDay == hoje && agora >= Store.porqueMin))
        }
        .sortedByDescending { it.epochDay }

    val (geral, porCategoria) = Desempenho.calcular(todos, hoje)
    val dificeis = Desempenho.maisDificeis(porCategoria).map { it.nome }

    fun analisarDif() {
        escopo.launch {
            carregandoDif = true
            avisoDif = null
            if (Store.apiKey.isBlank()) {
                Store.guardarInsightDif(Desempenho.offline(geral, porCategoria))
                avisoDif = "Sem chave do Gemini: mostrei a análise offline. Coloque a chave em Ajustes."
            } else {
                val r = Ia.gerar(Desempenho.prompt(geral, porCategoria))
                r.onSuccess { Store.guardarInsightDif(it) }
                r.onFailure {
                    Store.guardarInsightDif(Desempenho.offline(geral, porCategoria))
                    avisoDif = "Não consegui falar com o Gemini (${it.message}). Mostrei a análise offline."
                }
            }
            carregandoDif = false
        }
    }

    fun gerar() {
        escopo.launch {
            carregando = true
            aviso = null
            if (Store.apiKey.isBlank()) {
                Store.guardarInsight(Ia.offline(e))
                aviso = "Sem chave do Gemini: mostrei insights offline. Coloque a chave em Ajustes."
            } else {
                val r = Ia.gerar(Ia.prompt(e, todos, hoje))
                r.onSuccess { Store.guardarInsight(it) }
                r.onFailure {
                    Store.guardarInsight(Ia.offline(e))
                    aviso = "Não consegui falar com o Gemini (${it.message}). Mostrei insights offline."
                }
            }
            carregando = false
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { CabecalhoMarca() }
        item { Text("Seus números", color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Numero(Modifier.weight(1f), e.taxa7?.let { "$it%" } ?: "—", "últimos 7 dias")
                Numero(Modifier.weight(1f), e.taxa30?.let { "$it%" } ?: "—", "últimos 30 dias")
                Numero(Modifier.weight(1f), "${e.seq}", if (e.seq == 1) "dia seguido" else "dias seguidos")
            }
        }

        if (perguntar.isNotEmpty()) {
            item { Secao("Me conta por quê", perguntar.size) }
            items(perguntar, key = { it.id }) { tarefa ->
                Cartao {
                    Text(tarefa.title, color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    val d = LocalDate.ofEpochDay(tarefa.epochDay)
                    Text(
                        (if (tarefa.epochDay == hoje) "Hoje" else d.dayOfWeek.getDisplayName(JTextStyle.FULL, PTE)) +
                            (if (tarefa.minuteOfDay >= 0) " · " + fmtHora(tarefa.minuteOfDay) else ""),
                        color = p.textoSuave, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (m in MOTIVOS) Pilula(m, false) { Store.setMotivo(tarefa.id, m) }
                    }
                }
            }
        }

        item { Secao("Insights") }
        item {
            Cartao {
                Text(
                    if (Store.insight.isBlank())
                        "Toque em gerar para a IA olhar o que ficou sem fazer, as suas estatísticas e os motivos que você deu."
                    else Store.insight,
                    color = p.texto, fontSize = 15.sp
                )
                aviso?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = p.textoSuave, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                BotaoIa(if (carregando) "Pensando…" else "✨ Gerar insights", !carregando) { gerar() }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (Store.apiKey.isBlank()) "Modo offline (sem chave do Gemini)"
                    else "Gemini · ${Store.modelo} · envia títulos e horários das tarefas ao Google",
                    color = p.textoSuave, fontSize = 11.sp
                )
            }
        }

        item { Secao("Desempenho por categoria") }
        item {
            Cartao {
                Text("Últimos 30 dias, geral", color = p.textoSuave, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Numero(Modifier.weight(1f), "${geral.pctNoDia}%", "feitas no dia")
                    Numero(Modifier.weight(1f), if (geral.medidas > 0) "${geral.pctPrimeiraHora}%" else "—", "na 1ª hora")
                    Numero(Modifier.weight(1f), if (geral.medidas > 0) "${geral.pctImediatas}%" else "—", "em até 5 min")
                }
                if (geral.medidas == 0) {
                    Spacer(Modifier.height(6.dp))
                    Text("A rapidez após o alarme começa a ser medida a partir de agora.", color = p.textoSuave, fontSize = 12.sp)
                }
            }
        }
        if (porCategoria.isEmpty()) {
            item { Cartao { Text("Ainda não há dias passados para avaliar.", color = p.textoSuave, fontSize = 14.sp) } }
        }
        items(porCategoria, key = { "des_" + it.nome }) { c ->
            Cartao {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.nome, color = p.texto, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (c.nome in dificeis) Text("⚠ mais difícil", color = Vermelho, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text(
                    "${c.pctFeitas}% feitas (${c.feitas} de ${c.total}) · ${c.pctNoDia}% no próprio dia",
                    color = p.texto, fontSize = 14.sp
                )
                if (c.medidas > 0) {
                    Text(
                        "Após o alarme: ${c.pctImediatas}% em até 5 min · ${c.pctPrimeiraHora}% na 1ª hora · mediana ${c.medianaMin} min",
                        color = p.textoSuave, fontSize = 13.sp
                    )
                }
                val extra = ArrayList<String>()
                c.consistencia?.let { extra.add("constância: $it% dos dias completos") }
                if (c.adiamentos > 0) extra.add("pediu mais tempo ${"%.1f".format(c.adiamentos)}× por item")
                if (extra.isNotEmpty()) Text(extra.joinToString(" · "), color = p.textoSuave, fontSize = 13.sp)
            }
        }
        item { Secao("Dificuldades e como melhorar") }
        item {
            Cartao {
                Text(
                    if (Store.insightDif.isBlank())
                        "A IA olha constância, rapidez depois do alarme e pontualidade de cada categoria, aponta as maiores dificuldades e sugere como melhorar."
                    else Store.insightDif,
                    color = p.texto, fontSize = 15.sp
                )
                avisoDif?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = p.textoSuave, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                BotaoIa(if (carregandoDif) "Pensando…" else "🔍 Analisar dificuldades", !carregandoDif) { analisarDif() }
            }
        }

        item { Secao("Padrões") }
        item {
            Cartao {
                val linhas = ArrayList<String>()
                e.melhorDia?.let { linhas.add("Melhor dia: ${it.first} (${it.second}%)") }
                e.piorDia?.let { linhas.add("Dia mais difícil: ${it.first} (${it.second}%)") }
                for (pe in e.periodos) linhas.add("De ${pe.first}: ${pe.second}% feitas")
                e.taxaTarefa?.let { linhas.add("Tarefas: $it% feitas") }
                e.taxaEvento?.let { linhas.add("Compromissos: $it% feitos") }
                e.motivoTop?.let { linhas.add("Motivo mais comum: $it") }
                if (linhas.isEmpty()) {
                    Text("Os padrões aparecem depois de alguns dias de uso.", color = p.textoSuave, fontSize = 14.sp)
                } else {
                    for (l in linhas) {
                        Text("• $l", color = p.texto, fontSize = 15.sp, modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }

        item { Secao("Últimos 7 dias") }
        item { GraficoSemana(todos, hoje) }
    }
}

/** Cartões de Ajustes: chave do Gemini e horário da pergunta do porquê. */
@Composable
fun AjustesIa() {
    val p = LocalPaleta.current
    val escopo = rememberCoroutineScope()
    val ctx = LocalContext.current
    var chave by remember { mutableStateOf(Store.apiKey) }
    var modelo by remember { mutableStateOf(Store.modelo) }
    var estado by remember { mutableStateOf<String?>(null) }
    var testando by remember { mutableStateOf(false) }
    val cores = OutlinedTextFieldDefaults.colors(
        focusedTextColor = p.texto,
        unfocusedTextColor = p.texto,
        cursorColor = p.destaque,
        focusedBorderColor = p.destaque,
        unfocusedBorderColor = p.textoSuave,
        focusedLabelColor = p.texto,
        unfocusedLabelColor = p.textoSuave
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Cartao {
            Text("Chave do Gemini", color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "Crie grátis em aistudio.google.com (entre com a conta Google → Get API key). Fica só neste celular.",
                color = p.textoSuave, fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = chave,
                onValueChange = { chave = it },
                label = { Text("Chave da API") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = cores
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = modelo,
                onValueChange = { modelo = it },
                label = { Text("Modelo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = cores
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                BotaoIa("Salvar") {
                    Store.setIa(chave, modelo)
                    estado = "Salvo."
                }
                BotaoIa(if (testando) "Testando…" else "Testar", !testando) {
                    Store.setIa(chave, modelo)
                    escopo.launch {
                        testando = true
                        val r = Ia.gerar("Responda só com a palavra: ok")
                        estado = r.fold({ "Funcionou! Resposta: ${it.take(40)}" }, { "Falhou: ${it.message}" })
                        testando = false
                    }
                }
            }
            estado?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = p.textoSuave, fontSize = 13.sp)
            }
        }
        Cartao {
            Text("Planejar o dia", color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "A partir desse horário, se não houver nada agendado para hoje, o app pergunta quais são as tarefas e insiste a cada 5 minutos.",
                color = p.textoSuave, fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (m in listOf(6 * 60, 7 * 60, 8 * 60, 9 * 60, 10 * 60, 12 * 60)) {
                    Pilula(fmtHora(m), Store.planejarMin == m) {
                        Store.guardarPlanejar(m)
                        Planejar.agendar(ctx)
                    }
                }
            }
        }
        Cartao {
            Text("Hora do \"por quê?\"", color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                "Nesse horário, se ficou algo sem fazer, o app pergunta o motivo.",
                color = p.textoSuave, fontSize = 13.sp
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (m in listOf(19 * 60, 20 * 60 + 30, 21 * 60 + 30, 22 * 60 + 30)) {
                    Pilula(fmtHora(m), Store.porqueMin == m) {
                        Store.setPorque(m)
                        Porque.agendar(ctx)
                    }
                }
            }
        }
    }
}

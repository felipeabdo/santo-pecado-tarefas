package br.bsp.tarefas

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun IconeLista(cor: Color, tam: Dp) {
    Canvas(Modifier.size(tam)) {
        val w = size.width
        val h = size.height
        for (i in 0..2) {
            val y = h * (0.2f + i * 0.3f)
            drawRoundRect(cor, Offset(w * 0.08f, y - h * 0.07f), Size(w * 0.17f, h * 0.14f), CornerRadius(w * 0.04f))
            drawRoundRect(cor, Offset(w * 0.36f, y - h * 0.05f), Size(w * 0.56f, h * 0.1f), CornerRadius(w * 0.05f))
        }
    }
}

@Composable
private fun Marca(feito: Boolean, onClick: () -> Unit) {
    val p = LocalPaleta.current
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (feito) p.destaque else Color.Transparent)
            .border(2.dp, if (feito) p.destaque else p.textoSuave, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { if (feito) Text("✓", color = p.sobreDestaque, fontSize = 16.sp, fontWeight = FontWeight.Black) }
}

@Composable
private fun Progresso(feitos: Int, total: Int) {
    val p = LocalPaleta.current
    val f = if (total == 0) 0f else feitos.toFloat() / total
    Box(
        Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(p.textoSuave.copy(alpha = 0.25f))
    ) {
        Box(Modifier.fillMaxWidth(f).height(10.dp).clip(RoundedCornerShape(50)).background(p.destaque))
    }
}

private fun faltam(l: Lista): String {
    if (l.data < 0) return ""
    val d = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.ofEpochDay(l.data))
    return when {
        d > 1 -> "faltam $d dias"
        d == 1L -> "viagem amanhã"
        d == 0L -> "viagem hoje"
        else -> "viagem passada"
    }
}

@Composable
fun ListasTela() {
    val p = LocalPaleta.current
    var tipo by remember { mutableStateOf("C") }
    var aberta by remember { mutableStateOf(0L) }
    var criando by remember { mutableStateOf(false) }
    val atual = Store.listas.firstOrNull { it.id == aberta }
    if (atual != null) BackHandler { aberta = 0L }

    if (atual != null) {
        ListaDetalhe(atual) { aberta = 0L }
        return
    }

    val daqui = Store.listas.filter { it.tipo == tipo }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { CabecalhoMarca() }
        item { Text("Listas", color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula("🛒 Compras", tipo == "C") { tipo = "C" }
                Pilula("🧳 Viagem", tipo == "V") { tipo = "V" }
            }
        }
        item {
            Text(
                if (tipo == "C") "Listas de compras: mercado, farmácia, o que precisar."
                else "Check-up de viagem: confira tudo antes de sair, por categoria.",
                color = p.textoSuave, fontSize = 14.sp
            )
        }
        item { BotaoIa(if (tipo == "C") "＋ Nova lista de compras" else "＋ Nova viagem") { criando = true } }
        if (daqui.isEmpty()) {
            item { Vazio(if (tipo == "C") "Nenhuma lista ainda. Crie a primeira, por exemplo \"Mercado\"." else "Nenhuma viagem ainda. Crie uma e use o modelo pronto de check-up.") }
        }
        items(daqui.size, key = { "l_" + daqui[it].id }) { i ->
            val l = daqui[i]
            val feitos = l.itens.count { it.feito }
            Cartao(onClick = { aberta = l.id }) {
                Text(l.nome, color = p.texto, fontWeight = FontWeight.Black, fontSize = 19.sp)
                if (l.tipo == "V") {
                    val sub = listOf(l.destino, faltam(l)).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) Text(sub, color = p.textoSuave, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Progresso(feitos, l.itens.size)
                Text("$feitos de ${l.itens.size} " + if (l.tipo == "C") "comprados" else "conferidos", color = p.textoSuave, fontSize = 13.sp)
            }
        }
    }
    if (criando) NovaListaDialog(tipo, onFechar = { criando = false }) { id -> criando = false; aberta = id }
}

@Composable
private fun NovaListaDialog(tipo: String, onFechar: () -> Unit, onCriada: (Long) -> Unit) {
    val p = LocalPaleta.current
    var nome by remember { mutableStateOf("") }
    var destino by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<LocalDate?>(null) }
    var modelo by remember { mutableStateOf(true) }
    var dataDlg by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (tipo == "C") "Nova lista de compras" else "Nova viagem") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(nome, { nome = it }, label = { Text(if (tipo == "C") "Nome (ex.: Mercado)" else "Nome (ex.: Férias de julho)") }, singleLine = true)
                if (tipo == "V") {
                    OutlinedTextField(destino, { destino = it }, label = { Text("Destino (opcional)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pilula(data?.let { fmtData(it) } ?: "Data de ida (opcional)", data != null) { dataDlg = true }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pilula("Começar com o modelo pronto", modelo) { modelo = !modelo }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (nome.isNotBlank()) {
                    val id = if (tipo == "C") {
                        val novo = Store.novoId()
                        Store.addLista(Lista(novo, "C", nome.trim()))
                        novo
                    } else Store.novaViagem(nome.trim(), destino.trim(), data?.toEpochDay() ?: -1L, modelo)
                    onCriada(id)
                }
            }) { Text("Criar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } }
    )
    if (dataDlg) DataDialog(data ?: LocalDate.now(), { data = it; dataDlg = false }) { dataDlg = false }
}

@Composable
private fun ListaDetalhe(lista: Lista, onVoltar: () -> Unit) {
    val p = LocalPaleta.current
    var texto by remember { mutableStateOf("") }
    var qtd by remember { mutableStateOf("") }
    var grupo by remember { mutableStateOf(Store.gruposViagem.first()) }
    var excluir by remember { mutableStateOf(false) }
    val viagem = lista.tipo == "V"
    val feitos = lista.itens.count { it.feito }

    fun adicionar() {
        Store.addItemLista(lista.id, texto, qtd, if (viagem) grupo else "")
        texto = ""
        qtd = ""
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { TextButton(onClick = onVoltar) { Text("‹ Listas", fontWeight = FontWeight.Bold) } }
        item {
            Text((if (viagem) "🧳 " else "🛒 ") + lista.nome, color = p.texto, fontSize = 28.sp, fontWeight = FontWeight.Black)
            if (viagem) {
                val sub = listOf(lista.destino, if (lista.data >= 0) fmtData(LocalDate.ofEpochDay(lista.data)) else "", faltam(lista)).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, color = p.textoSuave, fontSize = 14.sp)
            }
        }
        item {
            Progresso(feitos, lista.itens.size)
            Text("$feitos de ${lista.itens.size} " + if (viagem) "conferidos" else "comprados", color = p.textoSuave, fontSize = 13.sp)
        }
        if (feitos == lista.itens.size && lista.itens.isNotEmpty()) {
            item { Text(if (viagem) "✔ Tudo conferido. Boa viagem!" else "✔ Tudo comprado!", color = p.destaque, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
        }
        item {
            Cartao {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        texto, { texto = it }, placeholder = { Text("Novo item") }, singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (!viagem) OutlinedTextField(
                        qtd, { qtd = it }, placeholder = { Text("Qtd") }, singleLine = true,
                        modifier = Modifier.width(80.dp)
                    )
                }
                if (viagem) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (g in Store.gruposViagem) Pilula(g, grupo == g) { grupo = g }
                    }
                }
                Spacer(Modifier.height(8.dp))
                BotaoIa("＋ Adicionar", texto.isNotBlank()) { adicionar() }
            }
        }
        if (viagem) {
            val grupos = (Store.gruposViagem + lista.itens.map { it.grupo }.filter { it.isNotBlank() && it !in Store.gruposViagem }.distinct())
            for (g in grupos) {
                val its = lista.itens.filter { it.grupo == g }
                if (its.isEmpty()) continue
                item(key = "g_$g") { Secao(g, its.size) }
                items(its.size, key = { "i_" + its[it].id }) { k -> LinhaItem(lista, its[k]) }
            }
            val sem = lista.itens.filter { it.grupo.isBlank() }
            if (sem.isNotEmpty()) {
                item(key = "g_sem") { Secao("Outros", sem.size) }
                items(sem.size, key = { "i_" + sem[it].id }) { k -> LinhaItem(lista, sem[k]) }
            }
        } else {
            val ordem = lista.itens.sortedBy { it.feito }
            items(ordem.size, key = { "i_" + ordem[it].id }) { k -> LinhaItem(lista, ordem[k]) }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (viagem) BotaoIa("Desmarcar tudo", feitos > 0) { Store.desmarcarTudoLista(lista.id) }
                else BotaoIa("Limpar comprados", feitos > 0) { Store.limparFeitosLista(lista.id) }
                BotaoIa("Excluir lista") { excluir = true }
            }
        }
    }
    if (excluir) {
        AlertDialog(
            onDismissRequest = { excluir = false },
            title = { Text("Excluir \"${lista.nome}\"?") },
            text = { Text("A lista e todos os itens serão apagados.") },
            confirmButton = { TextButton(onClick = { excluir = false; Store.removerLista(lista.id); onVoltar() }) { Text("Excluir", color = Vermelho) } },
            dismissButton = { TextButton(onClick = { excluir = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun LinhaItem(lista: Lista, item: ItemLista) {
    val p = LocalPaleta.current
    Cartao(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Marca(item.feito) { Store.alternarItemLista(lista.id, item.id) }
            Column(Modifier.weight(1f).clickable { Store.alternarItemLista(lista.id, item.id) }) {
                Text(
                    item.texto, color = if (item.feito) p.textoSuave else p.texto, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    textDecoration = if (item.feito) TextDecoration.LineThrough else TextDecoration.None
                )
                if (item.qtd.isNotBlank()) Text(item.qtd, color = p.textoSuave, fontSize = 13.sp)
            }
            Text(
                "✕", color = p.textoSuave, fontSize = 18.sp,
                modifier = Modifier.clickable { Store.removerItemLista(lista.id, item.id) }.padding(8.dp)
            )
        }
    }
}

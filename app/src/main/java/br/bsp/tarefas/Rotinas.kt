@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package br.bsp.tarefas

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

// ------------------------------------------------------------------ agenda dos lembretes periódicos

object RotinaAgenda {
    private const val CANAL = "bsp_rotinas"

    private fun codigo(id: Long): Int = (id % 900_000L).toInt() + 100_000

    fun horarios(r: Rotina): List<Int> {
        if (r.passo <= 0 || r.horaFim <= r.horaIni) return listOf(r.horaIni)
        val l = ArrayList<Int>()
        var m = r.horaIni
        while (m <= r.horaFim) {
            l.add(m)
            m += r.passo
        }
        return l
    }

    fun ativoNoDia(r: Rotina, d: LocalDate): Boolean {
        val ini = LocalDate.ofEpochDay(r.inicio)
        if (d.isBefore(ini)) return false
        if (r.fim >= 0 && d.toEpochDay() > r.fim) return false
        val n = maxOf(1, r.cada)
        val diaOk = d.dayOfMonth == minOf(ini.dayOfMonth, d.lengthOfMonth())
        return when (r.unidade) {
            "M" -> ChronoUnit.MONTHS.between(YearMonth.from(ini), YearMonth.from(d)) % n == 0L && diaOk
            "A" -> (d.year - ini.year) % n == 0 && d.monthValue == ini.monthValue && diaOk
            else -> ChronoUnit.DAYS.between(ini, d) % n == 0L
        }
    }

    fun proxima(r: Rotina, depois: LocalDateTime): LocalDateTime? {
        var d = depois.toLocalDate()
        for (i in 0..2200) {
            if (ativoNoDia(r, d)) {
                for (m in horarios(r)) {
                    val dt = d.atTime(m / 60, m % 60)
                    if (dt.isAfter(depois)) return dt
                }
            }
            d = d.plusDays(1)
        }
        return null
    }

    private fun pi(ctx: Context, r: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, codigo(r), Intent(ctx, RotinaReceiver::class.java).putExtra("id", r),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun cancelar(ctx: Context, id: Long) {
        try {
            ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, id))
        } catch (e: Exception) {
        }
    }

    fun agendar(ctx: Context, r: Rotina) {
        cancelar(ctx, r.id)
        if (!r.ativo) return
        try {
            val prox = proxima(r, LocalDateTime.now()) ?: return
            val ms = prox.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val am = ctx.getSystemService(AlarmManager::class.java)
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(ctx, r.id))
            } catch (e: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(ctx, r.id))
            }
        } catch (e: Exception) {
        }
    }

    fun todas(ctx: Context) {
        for (r in Store.rotinas.toList()) agendar(ctx, r)
    }

    fun mostrar(ctx: Context, r: Rotina) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CANAL, "Lembretes do dia", NotificationManager.IMPORTANCE_HIGH)
            )
            val total = if (ativoNoDia(r, LocalDate.now())) horarios(r).size else 0
            val abrir = PendingIntent.getActivity(
                ctx, codigo(r.id), Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val feito = PendingIntent.getBroadcast(
                ctx, codigo(r.id) + 1_000_000,
                Intent(ctx, RotinaAcaoReceiver::class.java).putExtra("id", r.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(r.nome)
                .setContentText("Feito hoje: ${Store.contagemHoje(r.id)}" + (if (total > 0) " de $total" else ""))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .addAction(android.R.drawable.checkbox_on_background, "Feito ✔", feito)
                .build()
            nm.notify(codigo(r.id), n)
        } catch (e: Exception) {
        }
    }
}

class RotinaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val id = intent.getLongExtra("id", -1L)
        val r = Store.rotinas.firstOrNull { it.id == id } ?: return
        if (r.ativo) RotinaAgenda.mostrar(context, r)
        RotinaAgenda.agendar(context, r)
    }
}

class RotinaAcaoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val id = intent.getLongExtra("id", -1L)
        Store.marcarRotina(id)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.cancel((id % 900_000L).toInt() + 100_000)
    }
}

// ------------------------------------------------------------------ textos

private fun passoTxt(p: Int): String = when {
    p == 90 -> "1h30"
    p % 60 == 0 -> "${p / 60} h"
    else -> "$p min"
}

fun resumoRotina(r: Rotina): String {
    val freq = if (r.passo <= 0 || r.horaFim <= r.horaIni) "às ${fmtHora(r.horaIni)}"
    else "a cada ${passoTxt(r.passo)}, das ${fmtHora(r.horaIni)} às ${fmtHora(r.horaFim)}"
    val un = when (r.unidade) {
        "M" -> if (r.cada == 1) "mês" else "meses"
        "A" -> if (r.cada == 1) "ano" else "anos"
        else -> if (r.cada == 1) "dia" else "dias"
    }
    val per = if (r.cada == 1 && r.unidade == "D") "todo dia" else "a cada ${r.cada} $un"
    val ate = if (r.fim >= 0) " · até " + fmtData(LocalDate.ofEpochDay(r.fim)) else ""
    return "$freq · $per$ate"
}

// ------------------------------------------------------------------ tela

@Composable
fun RotinasTela() {
    val p = LocalPaleta.current
    val ctx = LocalContext.current
    var folha by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Rotina?>(null) }
    val lista = Store.rotinas.toList()
    val grupos = lista.groupBy { it.grupo.ifBlank { "Sem categoria" } }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { CabecalhoMarca() }
        item { Text("Lembretes do dia", color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black) }
        item {
            Text(
                "Avisos que se repetem ao longo do dia, como beber água, alongar ou tomar remédio.",
                color = p.textoSuave, fontSize = 14.sp
            )
        }
        item {
            BotaoIa("＋ Novo lembrete") {
                editando = null
                folha = true
            }
        }
        if (lista.isEmpty()) {
            item { Vazio("Nenhum lembrete ainda. Crie o primeiro, por exemplo \"Beber água\".") }
        }
        for ((nome, itens) in grupos) {
            item(key = "g_$nome") { Secao(nome, itens.size) }
            items(itens.size, key = { "r_" + itens[it].id }) { i ->
                val r = itens[i]
                Cartao(onClick = { editando = r; folha = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.nome, color = p.texto, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            Text(resumoRotina(r), color = p.textoSuave, fontSize = 13.sp)
                            val total = if (RotinaAgenda.ativoNoDia(r, LocalDate.now())) RotinaAgenda.horarios(r).size else 0
                            if (total > 0) {
                                Text(
                                    "Hoje: ${Store.contagemHoje(r.id)} de $total",
                                    color = p.destaque, fontSize = 13.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Switch(
                            checked = r.ativo,
                            onCheckedChange = { Store.updateRotina(ctx, r.copy(ativo = it)) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    BotaoIa("＋ Feito agora") { Store.marcarRotina(r.id) }
                }
            }
        }
    }
    if (folha) RotinaSheet(editando) { folha = false }
}

// ------------------------------------------------------------------ diálogos

@Composable
fun HoraDialog(inicial: Int, onOk: (Int) -> Unit, onFechar: () -> Unit) {
    val ts = rememberTimePickerState(initialHour = inicial / 60, initialMinute = inicial % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onFechar,
        confirmButton = { TextButton(onClick = { onOk(ts.hour * 60 + ts.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
        text = { TimePicker(state = ts) }
    )
}

@Composable
fun DataDialog(inicial: LocalDate, onOk: (LocalDate) -> Unit, onFechar: () -> Unit) {
    val st = rememberDatePickerState(
        initialSelectedDateMillis = inicial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onFechar,
        confirmButton = {
            TextButton(onClick = {
                st.selectedDateMillis?.let {
                    onOk(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onFechar()
            }) { Text("OK") }
        }
    ) { DatePicker(state = st) }
}

// ------------------------------------------------------------------ folha de criação/edição

@Composable
fun RotinaSheet(editando: Rotina?, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nome by remember { mutableStateOf(editando?.nome ?: "") }
    var grupo by remember { mutableStateOf(editando?.grupo ?: "") }
    var ini by remember { mutableIntStateOf(editando?.horaIni ?: 8 * 60) }
    var fim by remember { mutableIntStateOf(editando?.horaFim ?: 20 * 60) }
    var passo by remember { mutableIntStateOf(editando?.passo ?: 90) }
    var cada by remember { mutableIntStateOf(editando?.cada ?: 1) }
    var unidade by remember { mutableStateOf(editando?.unidade ?: "D") }
    var inicio by remember { mutableLongStateOf(editando?.inicio ?: LocalDate.now().toEpochDay()) }
    var termino by remember { mutableLongStateOf(editando?.fim ?: -1L) }
    var dlg by remember { mutableStateOf("") }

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
                if (editando == null) "Novo lembrete do dia" else "Editar lembrete",
                color = p.texto, fontSize = 26.sp, fontWeight = FontWeight.Black
            )
            OutlinedTextField(
                value = nome,
                onValueChange = { nome = it },
                placeholder = { Text("Ex.: Beber água") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp)
            )
            Rotulo("Categoria")
            SeletorCategoria(grupo) { grupo = it }

            Rotulo("Quantas vezes por dia")
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for ((v, t) in listOf(0 to "1 vez", 30 to "30 min", 60 to "1 h", 90 to "1h30", 120 to "2 h", 180 to "3 h")) {
                    Pilula(t, passo == v) { passo = v }
                }
            }
            Rotulo(if (passo > 0) "Horário (começa e termina)" else "Horário")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula(if (passo > 0) "Das ${fmtHora(ini)}" else "Às ${fmtHora(ini)}", false) { dlg = "ini" }
                if (passo > 0) Pilula("Até ${fmtHora(fim)}", false) { dlg = "fim" }
            }

            Rotulo("Repetir a cada")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula("−", false) { cada = maxOf(1, cada - 1) }
                Text("$cada", color = p.texto, fontSize = 22.sp, fontWeight = FontWeight.Black)
                Pilula("+", false) { cada = minOf(99, cada + 1) }
                Spacer(Modifier.width(6.dp))
                Pilula(if (cada == 1) "dia" else "dias", unidade == "D") { unidade = "D" }
                Pilula(if (cada == 1) "mês" else "meses", unidade == "M") { unidade = "M" }
                Pilula(if (cada == 1) "ano" else "anos", unidade == "A") { unidade = "A" }
            }
            Rotulo("Começa em")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val hoje = LocalDate.now().toEpochDay()
                Pilula("Hoje", inicio == hoje) { inicio = hoje }
                Pilula(if (inicio != hoje) fmtData(LocalDate.ofEpochDay(inicio)) else "Outro dia…", inicio != hoje) {
                    dlg = "inicio"
                }
            }
            Rotulo("Termina")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pilula("Nunca", termino < 0) { termino = -1L }
                Pilula(if (termino >= 0) fmtData(LocalDate.ofEpochDay(termino)) else "Em uma data…", termino >= 0) {
                    dlg = "termino"
                }
            }

            Button(
                onClick = {
                    val r = Rotina(
                        id = editando?.id ?: Store.novoId(),
                        nome = nome.trim(),
                        grupo = grupo,
                        horaIni = ini,
                        horaFim = maxOf(fim, ini),
                        passo = passo,
                        cada = cada,
                        unidade = unidade,
                        inicio = inicio,
                        fim = termino,
                        ativo = editando?.ativo ?: true
                    )
                    if (editando == null) Store.addRotina(ctx, r) else Store.updateRotina(ctx, r)
                    onFechar()
                },
                enabled = nome.isNotBlank(),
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
                        Store.removerRotina(ctx, editando.id)
                        onFechar()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Excluir", color = Vermelho, fontWeight = FontWeight.Bold) }
            }
        }
    }

    when (dlg) {
        "ini" -> HoraDialog(ini, { ini = it; if (fim < it) fim = it }, { dlg = "" })
        "fim" -> HoraDialog(fim, { fim = it }, { dlg = "" })
        "inicio" -> DataDialog(LocalDate.ofEpochDay(inicio), { inicio = it.toEpochDay() }, { dlg = "" })
        "termino" -> DataDialog(
            LocalDate.ofEpochDay(if (termino >= 0) termino else inicio),
            { termino = it.toEpochDay() },
            { dlg = "" }
        )
    }
}

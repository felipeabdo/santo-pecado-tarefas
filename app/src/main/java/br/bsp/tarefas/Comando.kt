package br.bsp.tarefas

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Comandos por voz ou texto. A IA (Gemini, com a sua chave) transforma a frase em ações do app;
 * sem chave ou sem internet, um interpretador simples cobre o básico (criar e concluir).
 */
object Comando {
    class Resultado(val resposta: String, val feitos: List<String>)

    private const val SISTEMA =
        "Você controla o app de tarefas 'Santo Pecado Tarefas' a pedido do usuário. O texto vem de voz " +
            "(pt-BR) e pode ter erros de transcrição. Responda APENAS com JSON válido neste formato: " +
            "{\"resposta\":\"frase curta e simpática\",\"acoes\":[...]}. Tipos de ação: " +
            "{\"tipo\":\"criar\",\"titulo\":\"\",\"data\":\"YYYY-MM-DD\",\"hora\":\"HH:mm ou vazio\",\"local\":\"\"," +
            "\"importante\":false,\"categoria\":\"\",\"evento\":false,\"repete\":\"\" ou D (todo dia), U (dias úteis), " +
            "W (toda semana), M (todo mês)}; {\"tipo\":\"concluir\",\"titulo\":\"trecho do título\"}; " +
            "{\"tipo\":\"lista_adicionar\",\"lista\":\"nome da lista de compras\",\"itens\":[\"leite\",\"pão\"]}; {\"tipo\":\"lembrete_periodico\",\"nome\":\"\",\"hora_ini\":\"HH:mm\",\"hora_fim\":\"HH:mm\"," +
            "\"passo_min\":90,\"a_cada\":1,\"unidade\":\"D|M|A\",\"grupo\":\"\"}. " +
            "Use 'evento' true para compromissos com hora marcada (consulta, reunião, festa) e false para tarefas. " +
            "Resolva datas relativas ('amanhã', 'sexta') a partir da data de hoje informada. " +
            "Se o usuário só perguntar ou conversar (ex.: 'o que tenho hoje?'), responda em 'resposta' usando o " +
            "contexto e deixe 'acoes' vazio. Nunca exclua nada. Não invente tarefas que não foram pedidas."

    private fun contexto(): String {
        val hoje = LocalDate.now()
        val sb = StringBuilder()
        sb.append("Hoje é ${hoje} (${hoje.dayOfWeek}). Agora: ${java.time.LocalTime.now().withSecond(0).withNano(0)}.\n")
        sb.append("Categorias existentes: ${Store.categorias.joinToString()}.\n")
        sb.append("Itens dos próximos 7 dias:\n")
        val ate = hoje.toEpochDay() + 7
        for (i in Store.items.filter { it.epochDay in hoje.toEpochDay()..ate }.sortedBy { it.epochDay * 2000 + it.minuteOfDay }) {
            sb.append("- ${LocalDate.ofEpochDay(i.epochDay)} ${fmtHora(i.minuteOfDay)} \"${i.title}\"")
            if (i.done) sb.append(" (feito)")
            if (i.local.isNotBlank()) sb.append(" em ${i.local}")
            sb.append("\n")
        }
        for (l in Store.listas) {
            sb.append((if (l.tipo == "C") "Lista de compras" else "Viagem") + " \"${l.nome}\": " + l.itens.joinToString { it.texto + if (it.feito) " (feito)" else "" } + "\n")
        }
        if (Store.rotinas.isNotEmpty()) sb.append("Lembretes do dia: ${Store.rotinas.joinToString { it.nome }}.\n")
        return sb.toString()
    }

    suspend fun processar(ctx: Context, texto: String): Resultado {
        Store.init(ctx)
        var aviso = ""
        if (Store.apiKey.isNotBlank()) {
            val r = Ia.gerar(contexto() + "\nPedido do usuário: " + texto, SISTEMA, json = true)
            val bruto = r.getOrNull()
            if (bruto != null) {
                val res = executar(ctx, bruto)
                if (res != null) return res
            }
            aviso = " (IA indisponível, usei o modo simples)"
        }
        val s = simples(ctx, texto)
        return Resultado(s.resposta + aviso, s.feitos)
    }

    private fun parseHora(s: String): Int {
        val m = Regex("(\\d{1,2})\\s*[:h]\\s*(\\d{2})?").find(s) ?: return -1
        val h = m.groupValues[1].toInt()
        val mi = m.groupValues[2].ifBlank { "0" }.toInt()
        return if (h in 0..23 && mi in 0..59) h * 60 + mi else -1
    }

    private fun categoriaDe(nome: String): String {
        val n = nome.trim()
        if (n.isBlank()) return ""
        val achada = Store.categorias.firstOrNull { it.equals(n, true) }
        if (achada != null) return achada
        Store.addCategoria(n)
        return n
    }

    private fun criar(
        ctx: Context, titulo: String, dia: LocalDate, min: Int, evento: Boolean,
        local: String, importante: Boolean, categoria: String, repete: String
    ): String {
        val novo = Item(
            id = Store.novoId(), title = titulo, epochDay = dia.toEpochDay(), minuteOfDay = min,
            isEvent = evento, done = false, doneAtMillis = 0L, remind = true,
            local = local.trim(), importante = importante, categoria = categoriaDe(categoria)
        )
        Store.add(ctx, novo)
        if (repete in listOf("D", "U", "W", "M")) Store.criarSerie(ctx, novo, repete)
        return "✔ Criado: $titulo — " + fmtData(dia) + (if (min >= 0) " às " + fmtHora(min) else "")
    }

    private fun adicionarCompras(nome: String, itens: List<String>): String {
        val n = nome.trim()
        var l = Store.listas.firstOrNull { it.tipo == "C" && n.isNotBlank() && it.nome.equals(n, true) }
            ?: Store.listas.firstOrNull { it.tipo == "C" }
        if (l == null) {
            val id = Store.novoId()
            Store.addLista(Lista(id, "C", n.ifBlank { "Compras" }))
            l = Store.listas.first { it.id == id }
        }
        for (i in itens) Store.addItemLista(l.id, i)
        return "✔ Na lista \"${l.nome}\": " + itens.joinToString()
    }

    private fun concluir(ctx: Context, trecho: String): String {
        val t = trecho.trim().lowercase()
        val hoje = LocalDate.now().toEpochDay()
        val alvo = Store.items
            .filter { !it.done && t.isNotBlank() && it.title.lowercase().contains(t) }
            .minByOrNull { abs(it.epochDay - hoje) }
        return if (alvo != null) {
            Store.setDone(ctx, alvo, true)
            "✔ Concluído: ${alvo.title}"
        } else "Não encontrei uma tarefa com \"$trecho\"."
    }

    private fun executar(ctx: Context, bruto: String): Resultado? {
        val limpo = bruto.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val o = try {
            JSONObject(limpo)
        } catch (e: Exception) {
            return null
        }
        val feitos = ArrayList<String>()
        val acoes = o.optJSONArray("acoes") ?: JSONArray()
        for (i in 0 until acoes.length()) {
            val a = acoes.optJSONObject(i) ?: continue
            try {
                when (a.optString("tipo")) {
                    "criar" -> {
                        val titulo = a.optString("titulo").trim()
                        if (titulo.isNotBlank()) {
                            val dia = try {
                                LocalDate.parse(a.optString("data"))
                            } catch (e: Exception) {
                                LocalDate.now()
                            }
                            feitos.add(
                                criar(
                                    ctx, titulo, dia, parseHora(a.optString("hora")), a.optBoolean("evento"),
                                    a.optString("local"), a.optBoolean("importante"),
                                    a.optString("categoria"), a.optString("repete")
                                )
                            )
                        }
                    }
                    "lista_adicionar" -> {
                        val arr = a.optJSONArray("itens") ?: JSONArray()
                        val lista = ArrayList<String>()
                        for (k in 0 until arr.length()) arr.optString(k).trim().takeIf { it.isNotBlank() }?.let { lista.add(it) }
                        if (lista.isNotEmpty()) feitos.add(adicionarCompras(a.optString("lista"), lista))
                    }
                    "concluir" -> feitos.add(concluir(ctx, a.optString("titulo")))
                    "lembrete_periodico" -> {
                        val nome = a.optString("nome").trim()
                        if (nome.isNotBlank()) {
                            val ini = parseHora(a.optString("hora_ini")).let { if (it < 0) 8 * 60 else it }
                            val fim = parseHora(a.optString("hora_fim")).let { if (it < 0) 20 * 60 else it }
                            val un = a.optString("unidade", "D").uppercase().take(1).let { if (it in listOf("D", "M", "A")) it else "D" }
                            val r = Rotina(
                                id = Store.novoId(), nome = nome, grupo = categoriaDe(a.optString("grupo")),
                                horaIni = ini, horaFim = maxOf(fim, ini), passo = a.optInt("passo_min", 0),
                                cada = maxOf(1, a.optInt("a_cada", 1)), unidade = un,
                                inicio = LocalDate.now().toEpochDay(), fim = -1L, ativo = true
                            )
                            Store.addRotina(ctx, r)
                            feitos.add("✔ Lembrete do dia: $nome (" + resumoRotina(r) + ")")
                        }
                    }
                }
            } catch (e: Exception) {
                feitos.add("Não consegui executar uma das ações.")
            }
        }
        return Resultado(o.optString("resposta", "Pronto."), feitos)
    }

    /** Interpretador sem IA: "feito X" conclui; qualquer outra frase vira tarefa (com dia e hora, se houver). */
    private fun simples(ctx: Context, texto: String): Resultado {
        val t = texto.trim()
        val concluiRx = Regex("^(feito|conclu[ií]u?|terminei|já fiz|ja fiz)\\s*(com |a |o |de |da |do )?", RegexOption.IGNORE_CASE)
        if (concluiRx.containsMatchIn(t)) {
            val msg = concluir(ctx, t.replace(concluiRx, ""))
            return Resultado(msg, emptyList())
        }
        val listaRx = Regex("^(adicion\\w*|coloc\\w*|ponha|p[õo]e|incluir?|inclua)\\s+(.+?)\\s+(na|à|a)\\s+lista(\\s+de\\s+compras)?\\s*$", RegexOption.IGNORE_CASE)
        listaRx.find(t)?.let { m ->
            val itens = m.groupValues[2].split(Regex("\\s*(,| e )\\s*")).map { it.trim() }.filter { it.isNotBlank() }
            if (itens.isNotEmpty()) return Resultado("Anotado.", listOf(adicionarCompras("", itens)))
        }
        val min = parseHora(t)
        var dia = LocalDate.now()
        val baixo = t.lowercase()
        if (baixo.contains("depois de amanhã") || baixo.contains("depois de amanha")) dia = dia.plusDays(2)
        else if (baixo.contains("amanhã") || baixo.contains("amanha")) dia = dia.plusDays(1)
        var titulo = t
        val limpar = listOf(
            "^(me )?(lembr[ae]r?|lembre-me|criar|crie|adicionar|adicione|anotar|anote)( uma| a| de)?( tarefa| lembrete| compromisso)?( de| para| que)?\\s*",
            "(depois de )?amanh[ãa]", "\\bhoje\\b", "\\bàs?\\s*\\d{1,2}\\s*([:h]\\s*\\d{0,2})?\\s*(horas?)?", "\\b\\d{1,2}\\s*[:h]\\s*\\d{0,2}\\s*(horas?)?"
        )
        for (rx in limpar) titulo = titulo.replace(Regex(rx, RegexOption.IGNORE_CASE), " ")
        titulo = titulo.replace(Regex("\\s+"), " ").trim().replaceFirstChar { it.uppercase() }
        if (titulo.isBlank()) return Resultado("Não entendi o pedido.", emptyList())
        val msg = criar(ctx, titulo, dia, min, false, "", false, "", "")
        return Resultado("Anotado.", listOf(msg))
    }

    /** Pedido vindo do "criar evento" de assistentes e de outros apps. */
    fun criarDeAgenda(ctx: Context, titulo: String, local: String, inicioMs: Long): Resultado {
        Store.init(ctx)
        val dt = if (inicioMs > 0) Instant.ofEpochMilli(inicioMs).atZone(ZoneId.systemDefault()).toLocalDateTime() else null
        val dia = dt?.toLocalDate() ?: LocalDate.now()
        val min = if (dt != null) dt.hour * 60 + dt.minute else -1
        val msg = criar(ctx, titulo.ifBlank { "Compromisso" }, dia, min, true, local, false, "", "")
        return Resultado("Compromisso criado.", listOf(msg))
    }
}

// ------------------------------------------------------------------ tela de comando

class ComandoActivity : ComponentActivity() {
    private var textoInicial = ""
    private var voz = false
    private var pronto: Comando.Resultado? = null
    private var encerrar = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(this)
        lerIntent(intent)
        if (encerrar) {
            finish()
            return
        }
        setContent { BspTheme { ComandoTela(textoInicial, voz, pronto) { finish() } } }
    }

    private fun lerIntent(i: Intent?) {
        if (i == null) return
        val d: Uri? = i.data
        when (i.action) {
            Intent.ACTION_SEND, "com.google.android.gms.actions.CREATE_NOTE" -> {
                textoInicial = (i.getStringExtra(Intent.EXTRA_TEXT) ?: i.getStringExtra(Intent.EXTRA_SUBJECT) ?: "").trim()
                if (Geo.pareceLocal(textoInicial)) {
                    // Veio do Google Maps ou do Waze: vira o local de uma tarefa.
                    startActivity(Intent(this, MainActivity::class.java).putExtra("localBruto", textoInicial))
                    textoInicial = ""
                    encerrar = true
                }
            }
            Intent.ACTION_INSERT -> {
                val titulo = i.getStringExtra("title") ?: ""
                if (titulo.isNotBlank()) {
                    pronto = Comando.criarDeAgenda(
                        this, titulo, i.getStringExtra("eventLocation") ?: "", i.getLongExtra("beginTime", 0L)
                    )
                }
            }
            else -> if (d != null && d.scheme == "bsp") {
                textoInicial = d.getQueryParameter("texto")?.trim() ?: ""
                voz = d.getQueryParameter("voz") == "1"
            }
        }
    }
}

@Composable
fun ComandoTela(inicial: String, vozInicial: Boolean, prontoInicial: Comando.Resultado?, onFechar: () -> Unit) {
    val p = LocalPaleta.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val escopo = rememberCoroutineScope()
    var texto by remember { mutableStateOf(inicial) }
    var resultado by remember { mutableStateOf(prontoInicial) }
    var carregando by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf("") }

    fun rodar(t: String) {
        if (t.isBlank()) return
        escopo.launch {
            carregando = true
            erro = ""
            resultado = Comando.processar(ctx, t)
            carregando = false
        }
    }

    val falar = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val lista = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val ouvido = lista?.firstOrNull() ?: ""
        if (ouvido.isNotBlank()) {
            texto = ouvido
            rodar(ouvido)
        }
    }

    fun ouvir() {
        try {
            falar.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale o comando")
            )
        } catch (e: ActivityNotFoundException) {
            erro = "Este celular não tem reconhecimento de voz disponível. Digite o comando."
        }
    }

    LaunchedEffect(Unit) {
        if (inicial.isNotBlank() && resultado == null) rodar(inicial)
        else if (vozInicial && resultado == null) ouvir()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Comando", color = p.texto, fontSize = 32.sp, fontWeight = FontWeight.Black)
        Text(
            "Diga ou digite, por exemplo: \"lembrar de ligar pro dentista amanhã às 15h\", " +
                "\"feito comprar pão\" ou \"o que tenho hoje?\".",
            color = p.textoSuave, fontSize = 14.sp
        )
        OutlinedTextField(
            value = texto,
            onValueChange = { texto = it },
            placeholder = { Text("Seu comando") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            shape = RoundedCornerShape(18.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BotaoIa("🎤 Falar", !carregando) { ouvir() }
            BotaoIa(if (carregando) "Pensando…" else "Enviar", !carregando && texto.isNotBlank()) { rodar(texto) }
        }
        if (erro.isNotBlank()) Text(erro, color = p.textoSuave, fontSize = 13.sp)
        resultado?.let { r ->
            Cartao {
                Text(r.resposta, color = p.texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                for (f in r.feitos) {
                    Spacer(Modifier.height(6.dp))
                    Text(f, color = p.textoSuave, fontSize = 14.sp)
                }
            }
        }
        TextButton(onClick = onFechar, modifier = Modifier.fillMaxWidth()) { Text("Fechar") }
    }
}

// ------------------------------------------------------------------ atalho nas configurações rápidas

class ComandoTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let {
            it.state = Tile.STATE_INACTIVE
            it.label = "Falar comando"
            it.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        val i = Intent(this, ComandoActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("bsp://comando?voz=1"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 9100, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

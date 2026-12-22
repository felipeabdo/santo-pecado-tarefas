package br.bsp.tarefas

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** minuteOfDay = -1 significa "sem hora" (o lembrete usa 09:00). */
data class Item(
    val id: Long,
    val title: String,
    val epochDay: Long,
    val minuteOfDay: Int,
    val isEvent: Boolean,
    val done: Boolean,
    val doneAtMillis: Long,
    val remind: Boolean,
    val som: String = "",
    val midia: String = "",
    val serie: Long = 0L,
    val local: String = "",
    val importante: Boolean = false,
    val categoria: String = "",
    val transporte: String = "",
    val alarmeMs: Long = 0L,
    val adiamentos: Int = 0
)

/** Lembrete periódico do dia (ex.: beber água). passo = minutos entre avisos (0 = uma vez só); fim = -1 → sem data final. */
data class Rotina(
    val id: Long,
    val nome: String,
    val grupo: String,
    val horaIni: Int,
    val horaFim: Int,
    val passo: Int,
    val cada: Int,
    val unidade: String,
    val inicio: Long,
    val fim: Long,
    val ativo: Boolean
)

/** Item de uma lista (compras ou viagem). */
data class ItemLista(
    val id: Long,
    val texto: String,
    val qtd: String = "",
    val grupo: String = "",
    val feito: Boolean = false
)

/** Lista de compras (tipo "C") ou check-up de viagem (tipo "V"; destino e data de ida opcionais). */
data class Lista(
    val id: Long,
    val tipo: String,
    val nome: String,
    val destino: String = "",
    val data: Long = -1L,
    val itens: List<ItemLista> = emptyList()
)

/** Regra de repetição: D = todo dia, U = dias úteis, W = toda semana, M = todo mês. */
class Serie(val regra: String, var ultimo: Long, val modelo: Item)


object Store {
    private var prefs: SharedPreferences? = null
    private var appCtx: Context? = null

    val items = mutableStateListOf<Item>()
    var themeName by mutableStateOf("NORMAL")
    var nagMinutes by mutableIntStateOf(10)
    /** Dia mostrado no widget "Hoje": 0 = hoje, 1 = amanhã. */
    var widgetDia by mutableIntStateOf(0)
    /** Página (de 5 em 5 tarefas) mostrada no widget "Hoje". */
    var widgetPag by mutableIntStateOf(0)
    /** Tarefa aguardando "Sim/Não" no widget (-1 = nenhuma). */
    var confirmarId by mutableLongStateOf(-1L)

    // IA (Gemini) e pergunta do "porquê"
    var apiKey by mutableStateOf("")
    var mapaApp by mutableStateOf("google")
    var mapsKey by mutableStateOf("")
    var posLat by mutableStateOf(0.0)
    var posLon by mutableStateOf(0.0)
    var modelo by mutableStateOf("gemini-flash-latest")
    var porqueMin by mutableIntStateOf(20 * 60 + 30)
    var planejarMin by mutableIntStateOf(8 * 60)
    var guiaVisto by mutableStateOf(false)
    var guiaProxima by mutableStateOf(false)
    var guiaSempre by mutableStateOf(false)
    var insight by mutableStateOf("")
    var insightEm by mutableStateOf(0L)
    var insightDif by mutableStateOf("")
    var insightDifEm by mutableStateOf(0L)
    val motivos = mutableStateMapOf<Long, String>()
    val series = HashMap<Long, Serie>()
    val categorias = mutableStateListOf<String>()
    val rotinas = mutableStateListOf<Rotina>()
    val listas = mutableStateListOf<Lista>()
    val contagens = mutableStateMapOf<String, Int>()
    private var ultimoId = 0L

    fun init(ctx: Context) {
        if (prefs != null) return
        appCtx = ctx.applicationContext
        prefs = ctx.applicationContext.getSharedPreferences("bsp", Context.MODE_PRIVATE)
        load()
        garantirSeries(appCtx!!)
    }

    private fun load() {
        val p = prefs ?: return
        items.clear()
        try {
            val arr = JSONArray(p.getString("items", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                items.add(
                    Item(
                        id = o.getLong("id"),
                        title = o.getString("title"),
                        epochDay = o.getLong("day"),
                        minuteOfDay = o.getInt("min"),
                        isEvent = o.getBoolean("ev"),
                        done = o.getBoolean("done"),
                        doneAtMillis = o.optLong("doneAt", 0L),
                        remind = o.optBoolean("remind", true),
                        som = o.optString("som", ""),
                        midia = o.optString("midia", ""),
                        serie = o.optLong("serie", 0L),
                        local = o.optString("local", ""),
                        importante = o.optBoolean("imp", false),
                        categoria = o.optString("cat", ""),
                        transporte = o.optString("transp", ""),
                        alarmeMs = o.optLong("alm", 0L),
                        adiamentos = o.optInt("adi", 0)
                    )
                )
            }
        } catch (e: Exception) {
            // arquivo corrompido: começa vazio
        }
        themeName = p.getString("theme", "NORMAL") ?: "NORMAL"
        nagMinutes = p.getInt("nag", 10)
        widgetDia = p.getInt("wdia", 0)
        apiKey = p.getString("apiKey", "") ?: ""
        modelo = p.getString("modelo", "gemini-flash-latest") ?: "gemini-flash-latest"
        porqueMin = p.getInt("porqueMin", 20 * 60 + 30)
        planejarMin = p.getInt("planejarMin", 8 * 60)
        mapaApp = p.getString("mapaApp", "google") ?: "google"
        mapsKey = p.getString("mapsKey", "") ?: ""
        posLat = (p.getString("posLat", "0") ?: "0").toDoubleOrNull() ?: 0.0
        posLon = (p.getString("posLon", "0") ?: "0").toDoubleOrNull() ?: 0.0
        guiaVisto = p.getBoolean("guiaVisto", false)
        guiaProxima = p.getBoolean("guiaProxima", false)
        guiaSempre = p.getBoolean("guiaSempre", false)
        insight = p.getString("insight", "") ?: ""
        insightEm = p.getLong("insightEm", 0L)
        insightDif = p.getString("insightDif", "") ?: ""
        insightDifEm = p.getLong("insightDifEm", 0L)
        categorias.clear()
        try {
            val ca = JSONArray(p.getString("cats", null) ?: "[\"Trabalho\",\"Pessoal\",\"Saúde\",\"Estudos\",\"Bloco\"]")
            for (i in 0 until ca.length()) categorias.add(ca.getString(i))
        } catch (e: Exception) {
        }
        rotinas.clear()
        try {
            val ra = JSONArray(p.getString("rotinas", "[]") ?: "[]")
            for (i in 0 until ra.length()) {
                val o = ra.getJSONObject(i)
                rotinas.add(
                    Rotina(
                        o.getLong("id"), o.getString("nome"), o.optString("grupo", ""),
                        o.getInt("ini"), o.getInt("fim"), o.getInt("passo"), o.getInt("cada"),
                        o.getString("un"), o.getLong("dia0"), o.getLong("dia1"), o.optBoolean("on", true)
                    )
                )
            }
        } catch (e: Exception) {
        }
        listas.clear()
        try {
            val la = JSONArray(p.getString("listas", "[]") ?: "[]")
            for (i in 0 until la.length()) {
                val o = la.getJSONObject(i)
                val ia = o.optJSONArray("itens") ?: JSONArray()
                val its = ArrayList<ItemLista>()
                for (k in 0 until ia.length()) {
                    val x = ia.getJSONObject(k)
                    its.add(ItemLista(x.getLong("id"), x.getString("t"), x.optString("q", ""), x.optString("g", ""), x.optBoolean("f", false)))
                }
                listas.add(Lista(o.getLong("id"), o.getString("tipo"), o.getString("nome"), o.optString("dest", ""), o.optLong("data", -1L), its))
            }
        } catch (e: Exception) {
        }
        contagens.clear()
        try {
            val co = JSONObject(p.getString("rotcont", "{}") ?: "{}")
            for (k in co.keys()) contagens[k] = co.getInt(k)
        } catch (e: Exception) {
        }
        series.clear()
        try {
            val so = JSONObject(p.getString("series", "{}") ?: "{}")
            for (k in so.keys()) {
                val o = so.getJSONObject(k)
                val sid = k.toLong()
                series[sid] = Serie(
                    o.getString("r"), o.getLong("u"),
                    Item(
                        id = 0L, title = o.getString("t"), epochDay = 0L, minuteOfDay = o.getInt("m"),
                        isEvent = o.getBoolean("ev"), done = false, doneAtMillis = 0L,
                        remind = o.optBoolean("rem", true), som = o.optString("som", ""),
                        midia = o.optString("midia", ""), serie = sid
                    )
                )
            }
        } catch (e: Exception) {
        }
        motivos.clear()
        try {
            val mo = JSONObject(p.getString("motivos", "{}") ?: "{}")
            for (k in mo.keys()) motivos[k.toLong()] = mo.getString(k)
        } catch (e: Exception) {
        }
    }

    private fun save() {
        val arr = JSONArray()
        for (it in items) {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("title", it.title)
                    .put("day", it.epochDay)
                    .put("min", it.minuteOfDay)
                    .put("ev", it.isEvent)
                    .put("done", it.done)
                    .put("doneAt", it.doneAtMillis)
                    .put("remind", it.remind)
                    .put("som", it.som)
                    .put("midia", it.midia)
                    .put("serie", it.serie)
                    .put("local", it.local)
                    .put("imp", it.importante)
                    .put("cat", it.categoria)
                    .put("transp", it.transporte)
                    .put("alm", it.alarmeMs)
                    .put("adi", it.adiamentos)
            )
        }
        prefs?.edit()?.putString("items", arr.toString())?.apply()
        appCtx?.let { Widgets.atualizar(it) }
    }

    fun setTheme(name: String) {
        themeName = name
        prefs?.edit()?.putString("theme", name)?.apply()
        appCtx?.let { Widgets.atualizar(it) }
    }

    fun mudarWidgetDia(d: Int) {
        widgetDia = d
        widgetPag = 0
        confirmarId = -1L
        prefs?.edit()?.putInt("wdia", d)?.apply()
        appCtx?.let { Widgets.atualizar(it) }
    }

    fun pedirConfirmacao(id: Long) {
        confirmarId = id
        appCtx?.let { Widgets.atualizar(it) }
    }

    /** dir > 0 avança (e depois de hoje vem amanhã); dir < 0 volta. */
    fun navWidget(dir: Int) {
        fun paginas(off: Int): Int {
            val dia = java.time.LocalDate.now().toEpochDay() + off
            return maxOf(1, (items.count { it.epochDay == dia } + 4) / 5)
        }
        var d = widgetDia
        var p = widgetPag
        if (dir > 0) {
            if (p + 1 < paginas(d)) p++ else if (d == 0) { d = 1; p = 0 }
        } else {
            if (p > 0) p-- else if (d == 1) { d = 0; p = paginas(0) - 1 }
        }
        widgetDia = d
        widgetPag = p
        confirmarId = -1L
        prefs?.edit()?.putInt("wdia", d)?.apply()
        appCtx?.let { Widgets.atualizar(it) }
    }

    fun novoId(): Long {
        ultimoId = maxOf(System.currentTimeMillis(), ultimoId + 1)
        return ultimoId
    }

    private fun salvarSeries() {
        val o = JSONObject()
        for ((sid, sr) in series) {
            val m = sr.modelo
            o.put(
                sid.toString(),
                JSONObject().put("r", sr.regra).put("u", sr.ultimo).put("t", m.title)
                    .put("m", m.minuteOfDay).put("ev", m.isEvent).put("rem", m.remind)
                    .put("som", m.som).put("midia", m.midia)
            )
        }
        prefs?.edit()?.putString("series", o.toString())?.apply()
    }

    private fun proximo(regra: String, dia: Long): Long {
        val d = java.time.LocalDate.ofEpochDay(dia)
        return when (regra) {
            "W" -> d.plusWeeks(1)
            "M" -> d.plusMonths(1)
            "U" -> {
                var n = d.plusDays(1)
                while (n.dayOfWeek == java.time.DayOfWeek.SATURDAY || n.dayOfWeek == java.time.DayOfWeek.SUNDAY) n = n.plusDays(1)
                n
            }
            else -> d.plusDays(1)
        }.toEpochDay()
    }

    /** Mantém as próximas 2 semanas de cada tarefa repetida já criadas na agenda. */
    fun garantirSeries(ctx: Context) {
        if (series.isEmpty()) return
        val hoje = java.time.LocalDate.now().toEpochDay()
        val limite = hoje + 14
        var mudou = false
        for ((sid, sr) in series.toMap()) {
            var guarda = 0
            while (sr.ultimo < limite && guarda < 60) {
                guarda++
                sr.ultimo = proximo(sr.regra, sr.ultimo)
                mudou = true
                if (sr.ultimo >= hoje) {
                    add(ctx, sr.modelo.copy(id = novoId(), epochDay = sr.ultimo, serie = sid))
                }
            }
        }
        if (mudou) salvarSeries()
    }

    /** Começa a repetir [base] segundo [regra]. */
    fun criarSerie(ctx: Context, base: Item, regra: String) {
        val sid = if (base.serie != 0L) base.serie else base.id
        val com = base.copy(serie = sid)
        series[sid] = Serie(regra, base.epochDay, com.copy(id = 0L, epochDay = 0L, done = false, doneAtMillis = 0L, alarmeMs = 0L, adiamentos = 0))
        if (base.serie != sid) update(ctx, com)
        salvarSeries()
        garantirSeries(ctx)
    }

    /** Para de repetir: apaga as próximas ocorrências ainda não feitas depois de [item]. */
    fun pararSerie(ctx: Context, item: Item, apagarEsta: Boolean) {
        val sid = item.serie
        if (sid == 0L) return
        series.remove(sid)
        salvarSeries()
        val alvo = items.filter {
            it.serie == sid && !it.done && (it.epochDay > item.epochDay || (apagarEsta && it.id == item.id))
        }
        for (a in alvo) remove(ctx, a.id)
    }

    // ---- categorias e lembretes periódicos

    private fun salvarCats() {
        val a = JSONArray()
        for (c in categorias) a.put(c)
        prefs?.edit()?.putString("cats", a.toString())?.apply()
    }

    fun addCategoria(nome: String) {
        val n = nome.trim()
        if (n.isBlank() || categorias.any { it.equals(n, true) }) return
        categorias.add(n)
        salvarCats()
    }

    fun removerCategoria(nome: String) {
        categorias.remove(nome)
        salvarCats()
    }

    private fun salvarRotinas() {
        val a = JSONArray()
        for (r in rotinas) {
            a.put(
                JSONObject().put("id", r.id).put("nome", r.nome).put("grupo", r.grupo)
                    .put("ini", r.horaIni).put("fim", r.horaFim).put("passo", r.passo)
                    .put("cada", r.cada).put("un", r.unidade).put("dia0", r.inicio)
                    .put("dia1", r.fim).put("on", r.ativo)
            )
        }
        prefs?.edit()?.putString("rotinas", a.toString())?.apply()
    }

    private fun salvarListas() {
        val a = JSONArray()
        for (l in listas) {
            val ia = JSONArray()
            for (x in l.itens) {
                ia.put(JSONObject().put("id", x.id).put("t", x.texto).put("q", x.qtd).put("g", x.grupo).put("f", x.feito))
            }
            a.put(
                JSONObject().put("id", l.id).put("tipo", l.tipo).put("nome", l.nome)
                    .put("dest", l.destino).put("data", l.data).put("itens", ia)
            )
        }
        prefs?.edit()?.putString("listas", a.toString())?.apply()
    }

    fun addLista(l: Lista) {
        listas.add(l)
        salvarListas()
        appCtx?.let { ViagemAviso.agendar(it) }
    }

    fun mudarLista(l: Lista) {
        val idx = listas.indexOfFirst { it.id == l.id }
        if (idx < 0) return
        listas[idx] = l
        salvarListas()
        appCtx?.let { ViagemAviso.agendar(it) }
    }

    fun removerLista(id: Long) {
        appCtx?.let { ViagemAviso.cancelar(it, id) }
        listas.removeAll { it.id == id }
        salvarListas()
    }

    fun addItemLista(listaId: Long, texto: String, qtd: String = "", grupo: String = "") {
        val l = listas.firstOrNull { it.id == listaId } ?: return
        val t = texto.trim()
        if (t.isBlank()) return
        mudarLista(l.copy(itens = l.itens + ItemLista(novoId(), t, qtd.trim(), grupo)))
    }

    fun alternarItemLista(listaId: Long, itemId: Long) {
        val l = listas.firstOrNull { it.id == listaId } ?: return
        mudarLista(l.copy(itens = l.itens.map { if (it.id == itemId) it.copy(feito = !it.feito) else it }))
    }

    fun removerItemLista(listaId: Long, itemId: Long) {
        val l = listas.firstOrNull { it.id == listaId } ?: return
        mudarLista(l.copy(itens = l.itens.filter { it.id != itemId }))
    }

    fun limparFeitosLista(listaId: Long) {
        val l = listas.firstOrNull { it.id == listaId } ?: return
        mudarLista(l.copy(itens = l.itens.filter { !it.feito }))
    }

    fun desmarcarTudoLista(listaId: Long) {
        val l = listas.firstOrNull { it.id == listaId } ?: return
        mudarLista(l.copy(itens = l.itens.map { it.copy(feito = false) }))
    }

    val gruposViagem = listOf("Documentos", "Roupas", "Higiene", "Saúde", "Eletrônicos", "Antes de sair")

    fun modeloViagem(): List<Pair<String, String>> = listOf(
        "Documentos" to "RG ou passaporte", "Documentos" to "Passagens e reservas", "Documentos" to "Cartões e dinheiro",
        "Documentos" to "Seguro viagem",
        "Roupas" to "Camisetas", "Roupas" to "Calças ou bermudas", "Roupas" to "Roupa íntima e meias", "Roupas" to "Pijama",
        "Roupas" to "Casaco", "Roupas" to "Calçados",
        "Higiene" to "Escova e pasta de dente", "Higiene" to "Desodorante", "Higiene" to "Shampoo e sabonete",
        "Higiene" to "Protetor solar",
        "Saúde" to "Remédios de uso contínuo", "Saúde" to "Kit de primeiros socorros",
        "Eletrônicos" to "Celular e carregador", "Eletrônicos" to "Power bank", "Eletrônicos" to "Fones de ouvido",
        "Eletrônicos" to "Adaptador de tomada",
        "Antes de sair" to "Fechar gás e janelas", "Antes de sair" to "Desligar aparelhos da tomada",
        "Antes de sair" to "Tirar o lixo", "Antes de sair" to "Check-in online", "Antes de sair" to "Mala pesada e fechada"
    )

    fun novaViagem(nome: String, destino: String, data: Long, comModelo: Boolean): Long {
        val id = novoId()
        val its = if (comModelo) modeloViagem().map { ItemLista(novoId(), it.second, "", it.first) } else emptyList()
        addLista(Lista(id, "V", nome, destino, data, its))
        return id
    }

    fun addRotina(ctx: Context, r: Rotina) {
        rotinas.add(r)
        salvarRotinas()
        RotinaAgenda.agendar(ctx, r)
    }

    fun updateRotina(ctx: Context, r: Rotina) {
        val idx = rotinas.indexOfFirst { it.id == r.id }
        if (idx < 0) return
        rotinas[idx] = r
        salvarRotinas()
        RotinaAgenda.agendar(ctx, r)
    }

    fun removerRotina(ctx: Context, id: Long) {
        RotinaAgenda.cancelar(ctx, id)
        rotinas.removeAll { it.id == id }
        salvarRotinas()
    }

    fun contagemHoje(id: Long): Int = contagens["$id:${java.time.LocalDate.now().toEpochDay()}"] ?: 0

    fun marcarRotina(id: Long) {
        val hoje = java.time.LocalDate.now().toEpochDay()
        val k = "$id:$hoje"
        contagens[k] = (contagens[k] ?: 0) + 1
        val velhas = contagens.keys.filter { (it.substringAfter(':').toLongOrNull() ?: 0L) < hoje - 60 }
        for (v in velhas) contagens.remove(v)
        val o = JSONObject()
        for ((kk, vv) in contagens) o.put(kk, vv)
        prefs?.edit()?.putString("rotcont", o.toString())?.apply()
    }

    fun setIa(chave: String, mod: String) {
        apiKey = chave.trim()
        modelo = mod.trim().ifBlank { "gemini-flash-latest" }
        prefs?.edit()?.putString("apiKey", apiKey)?.putString("modelo", modelo)?.apply()
    }

    fun guardarPos(lat: Double, lon: Double) {
        posLat = lat
        posLon = lon
        prefs?.edit()?.putString("posLat", lat.toString())?.putString("posLon", lon.toString())?.apply()
    }

    fun guardarMapa(app: String, chave: String) {
        mapaApp = app
        mapsKey = chave.trim()
        prefs?.edit()?.putString("mapaApp", mapaApp)?.putString("mapsKey", mapsKey)?.apply()
    }

    fun guardarGuia(visto: Boolean, proxima: Boolean, sempre: Boolean) {
        guiaVisto = visto
        guiaProxima = proxima && !sempre
        guiaSempre = sempre
        prefs?.edit()?.putBoolean("guiaVisto", guiaVisto)?.putBoolean("guiaProxima", guiaProxima)
            ?.putBoolean("guiaSempre", guiaSempre)?.apply()
    }

    fun guardarPlanejar(min: Int) {
        planejarMin = min
        prefs?.edit()?.putInt("planejarMin", min)?.apply()
    }

    fun setPorque(min: Int) {
        porqueMin = min
        prefs?.edit()?.putInt("porqueMin", min)?.apply()
    }

    fun guardarInsightDif(texto: String) {
        insightDif = texto
        insightDifEm = System.currentTimeMillis()
        prefs?.edit()?.putString("insightDif", texto)?.putLong("insightDifEm", insightDifEm)?.apply()
    }

    fun guardarInsight(texto: String) {
        insight = texto
        insightEm = System.currentTimeMillis()
        prefs?.edit()?.putString("insight", texto)?.putLong("insightEm", insightEm)?.apply()
    }

    fun setMotivo(id: Long, texto: String) {
        motivos[id] = texto
        val o = JSONObject()
        for ((k, v) in motivos) o.put(k.toString(), v)
        prefs?.edit()?.putString("motivos", o.toString())?.apply()
    }

    fun setNag(minutes: Int) {
        nagMinutes = minutes
        prefs?.edit()?.putInt("nag", minutes)?.apply()
    }

    fun add(ctx: Context, item: Item, agendar: Boolean = true) {
        items.add(item)
        save()
        if (agendar) Scheduler.scheduleItem(ctx, item)
        Planejar.agendar(ctx)
    }

    fun update(ctx: Context, novo: Item) {
        val idx = items.indexOfFirst { it.id == novo.id }
        if (idx < 0) return
        items[idx] = novo
        save()
        Scheduler.cancel(ctx, novo.id)
        if (!novo.done) Scheduler.scheduleItem(ctx, novo)
        Planejar.agendar(ctx)
    }

    fun setDone(ctx: Context, item: Item, done: Boolean) {
        val idx = items.indexOfFirst { it.id == item.id }
        if (idx < 0) return
        val novo = items[idx].copy(
            done = done,
            doneAtMillis = if (done) System.currentTimeMillis() else 0L
        )
        items[idx] = novo
        save()
        if (done) Scheduler.cancel(ctx, novo.id) else Scheduler.scheduleItem(ctx, novo)
    }

    /** Guarda a hora em que o alarme tocou pela primeira vez (base das estatísticas de rapidez). */
    fun registrarAlarme(id: Long) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0 || items[idx].alarmeMs != 0L) return
        items[idx] = items[idx].copy(alarmeMs = System.currentTimeMillis())
        save()
    }

    fun contarAdiamento(id: Long) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx < 0) return
        items[idx] = items[idx].copy(adiamentos = items[idx].adiamentos + 1)
        save()
    }

    fun remove(ctx: Context, id: Long) {
        Scheduler.cancel(ctx, id)
        items.removeAll { it.id == id }
        save()
        Planejar.agendar(ctx)
    }
}

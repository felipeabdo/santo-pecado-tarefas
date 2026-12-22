package br.bsp.tarefas

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val PTBR = Locale("pt", "BR")

/** Números calculados a partir do histórico (os dias passados contam; hoje ainda está em andamento). */
class Estat(
    val taxa7: Int?,
    val taxa30: Int?,
    val seq: Int,
    val melhorDia: Pair<String, Int>?,
    val piorDia: Pair<String, Int>?,
    val periodos: List<Pair<String, Int>>,
    val taxaTarefa: Int?,
    val taxaEvento: Int?,
    val feitas30: Int,
    val total30: Int,
    val motivoTop: String?
)

object Estatisticas {
    private fun taxa(l: List<Item>): Int? =
        if (l.isEmpty()) null else l.count { it.done } * 100 / l.size

    fun calcular(todos: List<Item>, hoje: Long): Estat {
        val p30 = todos.filter { it.epochDay in (hoje - 30)..(hoje - 1) }
        val p7 = p30.filter { it.epochDay >= hoje - 7 }

        val porDia = p30.groupBy { LocalDate.ofEpochDay(it.epochDay).dayOfWeek }
            .filter { it.value.size >= 2 }
            .mapValues { taxa(it.value) ?: 0 }
        val melhor = porDia.maxByOrNull { it.value }
        val pior = porDia.minByOrNull { it.value }
        fun nome(d: DayOfWeek) = d.getDisplayName(TextStyle.FULL, PTBR)

        val comHora = p30.filter { it.minuteOfDay >= 0 }
        val periodos = ArrayList<Pair<String, Int>>()
        taxa(comHora.filter { it.minuteOfDay < 12 * 60 })?.let { periodos.add("manhã" to it) }
        taxa(comHora.filter { it.minuteOfDay in (12 * 60) until (18 * 60) })?.let { periodos.add("tarde" to it) }
        taxa(comHora.filter { it.minuteOfDay >= 18 * 60 })?.let { periodos.add("noite" to it) }

        val ids = todos.map { it.id }.toSet()
        val top = Store.motivos.filter { it.key in ids }.values
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

        return Estat(
            taxa7 = taxa(p7),
            taxa30 = taxa(p30),
            seq = sequencia(todos, hoje),
            melhorDia = if (melhor != null && pior != null && melhor.value != pior.value)
                nome(melhor.key) to melhor.value else null,
            piorDia = if (melhor != null && pior != null && melhor.value != pior.value)
                nome(pior.key) to pior.value else null,
            periodos = periodos,
            taxaTarefa = taxa(p30.filter { !it.isEvent }),
            taxaEvento = taxa(p30.filter { it.isEvent }),
            feitas30 = p30.count { it.done },
            total30 = p30.size,
            motivoTop = top
        )
    }
}

object Ia {
    private const val SISTEMA =
        "Você é o coach de produtividade do app 'Santo Pecado Tarefas'. O usuário tem TDAH e esquece " +
            "coisas com frequência. Responda sempre em português do Brasil, de forma acolhedora, direta e " +
            "sem julgamento. Nada de sermão. Dê passos pequenos e concretos (lembretes ligados a lugares " +
            "e rotinas, dividir tarefas, horários mais fáceis, recompensas)."

    fun prompt(e: Estat, todos: List<Item>, hoje: Long): String {
        val sb = StringBuilder()
        sb.append("Resumo dos últimos 30 dias (sem contar hoje):\n")
        sb.append("- Taxa de conclusão: 7 dias = ${e.taxa7 ?: "?"}%, 30 dias = ${e.taxa30 ?: "?"}% ")
        sb.append("(${e.feitas30} de ${e.total30}).\n")
        sb.append("- Dias seguidos com tudo feito: ${e.seq}.\n")
        e.melhorDia?.let { sb.append("- Melhor dia da semana: ${it.first} (${it.second}%).\n") }
        e.piorDia?.let { sb.append("- Pior dia da semana: ${it.first} (${it.second}%).\n") }
        if (e.periodos.isNotEmpty())
            sb.append("- Conclusão por período: " + e.periodos.joinToString { "${it.first} ${it.second}%" } + ".\n")
        e.taxaTarefa?.let { sb.append("- Tarefas: $it% feitas.\n") }
        e.taxaEvento?.let { sb.append("- Compromissos: $it% feitos.\n") }
        val nao = todos.filter { !it.done && it.epochDay in (hoje - 7)..hoje }
            .sortedByDescending { it.epochDay }.take(15)
        if (nao.isNotEmpty()) {
            sb.append("\nNão feitas recentemente (com o motivo que o próprio usuário deu, se houver):\n")
            for (i in nao) {
                val h = if (i.minuteOfDay >= 0) " às " + fmtHora(i.minuteOfDay) else ""
                val m = Store.motivos[i.id]?.let { " — motivo: $it" } ?: ""
                sb.append("- \"${i.title}\" (${LocalDate.ofEpochDay(i.epochDay)}$h)$m\n")
            }
        }
        sb.append(
            "\nCom base nisso, escreva: 1) uma frase curta reconhecendo o que está indo bem; " +
                "2) de 3 a 5 insights ou ajustes práticos, em tópicos curtos; 3) uma pergunta curta " +
                "para o usuário refletir. No máximo 180 palavras."
        )
        return sb.toString()
    }

    /** Insights sem internet/IA: regras simples sobre os mesmos números. */
    fun offline(e: Estat): String {
        val l = ArrayList<String>()
        val t = e.taxa7
        when {
            t == null -> l.add("Ainda não há dias suficientes para analisar. Continue marcando o que fizer.")
            t >= 80 -> l.add("Semana forte: $t% concluído. Mantenha a rotina que está funcionando.")
            t >= 50 -> l.add("Você concluiu $t% na semana. Escolha 1 coisa que mais escapa e facilite só ela.")
            else -> l.add("Semana difícil ($t%). Tente menos itens por dia: 3 essenciais valem mais que 10.")
        }
        if (e.seq >= 2) l.add("Sequência de ${e.seq} dias com tudo feito. Não quebre a corrente!")
        e.piorDia?.let { l.add("${it.first.replaceFirstChar { c -> c.uppercase() }} é seu dia mais fraco (${it.second}%): deixe-o mais leve.") }
        e.melhorDia?.let { l.add("Seu melhor dia é ${it.first} (${it.second}%): ponha aí o que é mais difícil.") }
        val pior = e.periodos.minByOrNull { it.second }
        if (pior != null && e.periodos.size > 1) l.add("Itens à ${pior.first} escapam mais (${pior.second}%). Teste outro horário ou lembrete extra.")
        e.motivoTop?.let { l.add("Seu motivo mais comum: \"$it\". Vale criar uma regra só para isso.") }
        return l.joinToString("\n• ", prefix = "• ")
    }

    /** Chama a API do Gemini com a chave do próprio usuário. */
    suspend fun gerar(texto: String, sistema: String = SISTEMA, json: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        // Modelo escolhido primeiro; se estiver sobrecarregado (503/429) ou der tempo esgotado,
        // tenta os outros modelos grátis e repete uma vez.
        val modelos = listOf(
            Store.modelo, "gemini-flash-lite-latest", "gemini-2.5-flash", "gemini-2.5-flash-lite"
        ).distinct()
        var ultimo: Throwable = IllegalStateException("sem resposta")
        for (rodada in 0..1) {
            for (m in modelos) {
                val r = chamar(m, texto, sistema, json)
                if (r.isSuccess) return@withContext r
                ultimo = r.exceptionOrNull() ?: ultimo
                val msg = ultimo.message ?: ""
                // chave inválida ou pedido errado: não adianta trocar de modelo
                if (msg.contains("API key", true) || msg.contains("permission", true)) {
                    return@withContext Result.failure(ultimo)
                }
            }
            kotlinx.coroutines.delay(2500)
        }
        Result.failure(ultimo)
    }

    private fun chamar(modelo: String, texto: String, sistema: String, json: Boolean): Result<String> =
        runCatching {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 10_000
                c.readTimeout = 25_000
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("x-goog-api-key", Store.apiKey)
                val corpo = JSONObject()
                    .put(
                        "systemInstruction",
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sistema)))
                    )
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", texto)))
                        )
                    )
                    .put(
                        "generationConfig",
                        JSONObject().put("temperature", if (json) 0.2 else 0.7).put("maxOutputTokens", 2048).also {
                            if (json) it.put("responseMimeType", "application/json")
                        }
                    )
                c.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) {
                    val msg = try {
                        JSONObject(resp).getJSONObject("error").getString("message")
                    } catch (e: Exception) {
                        "erro $code"
                    }
                    throw IllegalStateException(msg.take(160))
                }
                val partes = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until partes.length()) sb.append(partes.getJSONObject(i).optString("text", ""))
                sb.toString().trim().ifBlank { throw IllegalStateException("resposta vazia") }
            } finally {
                c.disconnect()
            }
        }
}

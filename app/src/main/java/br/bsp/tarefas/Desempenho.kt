package br.bsp.tarefas

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Desempenho de uma categoria nos últimos 30 dias (sem contar hoje). */
class DesCat(
    val nome: String,
    val total: Int,
    val feitas: Int,
    val noDia: Int,
    val medidas: Int,
    val imediatas: Int,
    val primeiraHora: Int,
    val medianaMin: Int?,
    val adiamentos: Double,
    val consistencia: Int?
) {
    val pctFeitas: Int get() = if (total == 0) 0 else feitas * 100 / total
    val pctNoDia: Int get() = if (total == 0) 0 else noDia * 100 / total
    val pctImediatas: Int get() = if (medidas == 0) 0 else imediatas * 100 / medidas
    val pctPrimeiraHora: Int get() = if (medidas == 0) 0 else primeiraHora * 100 / medidas

    /** Quanto maior, mais difícil: pesa o que não foi feito e a demora para começar. */
    val dificuldade: Int
        get() = if (medidas >= 3) 100 - (pctFeitas * 6 + pctPrimeiraHora * 4) / 10 else 100 - pctFeitas
}

object Desempenho {
    private fun dia(ms: Long): Long = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    private fun montar(nome: String, l: List<Item>): DesCat {
        val feitas = l.filter { it.done }
        val noDia = feitas.count { it.doneAtMillis > 0 && dia(it.doneAtMillis) == it.epochDay }
        val tempos = feitas.filter { it.alarmeMs > 0 && it.doneAtMillis >= it.alarmeMs }
            .map { ((it.doneAtMillis - it.alarmeMs) / 60_000L).toInt() }.sorted()
        val comAlarme = l.filter { it.alarmeMs > 0 }
        val dias = l.groupBy { it.epochDay }
        val completos = dias.count { (_, v) -> v.all { it.done } }
        return DesCat(
            nome = nome,
            total = l.size,
            feitas = feitas.size,
            noDia = noDia,
            medidas = tempos.size,
            imediatas = tempos.count { it <= 5 },
            primeiraHora = tempos.count { it <= 60 },
            medianaMin = if (tempos.isEmpty()) null else tempos[tempos.size / 2],
            adiamentos = if (comAlarme.isEmpty()) 0.0 else comAlarme.sumOf { it.adiamentos }.toDouble() / comAlarme.size,
            consistencia = if (dias.isEmpty()) null else completos * 100 / dias.size
        )
    }

    fun calcular(todos: List<Item>, hoje: Long): Pair<DesCat, List<DesCat>> {
        val p30 = todos.filter { it.epochDay in (hoje - 30)..(hoje - 1) }
        val geral = montar("Geral", p30)
        val porCat = p30.groupBy { it.categoria.ifBlank { "Sem categoria" } }
            .map { montar(it.key, it.value) }
            .sortedByDescending { it.dificuldade }
        return geral to porCat
    }

    /** As categorias mais difíceis: precisam de ao menos 3 itens para o número fazer sentido. */
    fun maisDificeis(l: List<DesCat>): List<DesCat> = l.filter { it.total >= 3 && it.pctFeitas < 100 }.take(2)

    private fun linha(c: DesCat): String {
        val sb = StringBuilder("- ${c.nome}: ${c.total} itens; feitos ${c.pctFeitas}%; feitos no próprio dia ${c.pctNoDia}%")
        if (c.medidas > 0) {
            sb.append("; dos feitos com alarme medido (${c.medidas}): ${c.pctImediatas}% em até 5 min do alarme, ")
            sb.append("${c.pctPrimeiraHora}% na primeira hora, mediana ${c.medianaMin} min")
        } else sb.append("; sem medição de tempo após o alarme ainda")
        sb.append("; pediu mais tempo em média ${"%.1f".format(c.adiamentos)} vez(es) por item")
        c.consistencia?.let { sb.append("; dias com tudo feito na categoria: $it%") }
        return sb.toString()
    }

    fun prompt(geral: DesCat, cats: List<DesCat>): String {
        val sb = StringBuilder("Desempenho dos últimos 30 dias (sem contar hoje).\n")
        sb.append("Geral:\n").append(linha(geral)).append("\nPor categoria (da mais difícil para a mais fácil):\n")
        for (c in cats) sb.append(linha(c)).append("\n")
        sb.append(
            "\nCom base nesses números: 1) diga em 2 linhas como está a execução (constância, rapidez após o alarme " +
                "e pontualidade); 2) aponte as 2 maiores dificuldades (categorias ou padrões) e o que os números " +
                "mostram sobre cada uma; 3) dê de 3 a 5 ajustes práticos e específicos para melhorar essas tarefas " +
                "mais difíceis. Se faltarem medições, diga o que ainda não dá para concluir. No máximo 220 palavras."
        )
        return sb.toString()
    }

    fun offline(geral: DesCat, cats: List<DesCat>): String {
        if (geral.total == 0) return "Ainda não há dias suficientes para avaliar. Continue usando os alarmes e voltamos a conversar."
        val l = ArrayList<String>()
        l.add("Você concluiu ${geral.pctFeitas}% dos itens dos últimos 30 dias, ${geral.pctNoDia}% no próprio dia.")
        if (geral.medidas >= 3) {
            l.add("Depois do alarme, ${geral.pctImediatas}% foram feitos em até 5 min e ${geral.pctPrimeiraHora}% na primeira hora (mediana de ${geral.medianaMin} min).")
        }
        for (c in maisDificeis(cats)) {
            l.add("Mais difícil: ${c.nome} (${c.pctFeitas}% feitos). Experimente um horário mais fácil, dividir em passos menores e um lembrete extra antes.")
        }
        if (geral.adiamentos >= 0.5) l.add("Você costuma pedir mais tempo. Se o prazo se repete, vale marcar o horário real da tarefa.")
        return l.joinToString("\n• ", prefix = "• ")
    }
}

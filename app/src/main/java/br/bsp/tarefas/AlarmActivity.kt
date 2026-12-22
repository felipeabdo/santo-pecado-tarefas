package br.bsp.tarefas

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tela cheia do alarme: aparece sobre o bloqueio e acende a tela. Várias tarefas na mesma hora viram uma lista. */
class AlarmActivity : ComponentActivity() {
    private fun silenciar() {
        stopService(Intent(this, AlarmService::class.java))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Store.init(this)

        val id = intent.getLongExtra("id", -1L)
        val inicial = Store.items.firstOrNull { it.id == id }
        if (inicial != null && !inicial.done) Soando.add(id)
        if (Soando.ids.isEmpty()) {
            finish()
            return
        }
        setContent {
            BspTheme {
                val pendentes = Soando.ids.mapNotNull { x -> Store.items.firstOrNull { it.id == x && !it.done } }
                LaunchedEffect(pendentes.size) {
                    if (pendentes.isEmpty()) {
                        Soando.limpar()
                        silenciar()
                        finish()
                    }
                }
                if (pendentes.size == 1) {
                    val item = pendentes[0]
                    AlarmeTela(
                        item = item,
                        onFeito = {
                            Store.setDone(this, item, true)
                            Soando.remover(item.id)
                            silenciar()
                            finish()
                        },
                        onDepois = {
                            // A próxima cobrança já foi agendada pelo serviço.
                            Soando.limpar()
                            silenciar()
                            finish()
                        },
                        onAdiar = { min ->
                            Scheduler.adiar(this, item, min)
                            Soando.limpar()
                            silenciar()
                            finish()
                        }
                    )
                } else if (pendentes.size > 1) {
                    AlarmeLista(
                        itens = pendentes,
                        onFeito = { item ->
                            Store.setDone(this, item, true)
                            Soando.remover(item.id)
                            silenciar()
                        },
                        onAdiar = { item, min ->
                            Scheduler.adiar(this, item, min)
                            Soando.remover(item.id)
                            silenciar()
                        },
                        onTodasDepois = { min ->
                            for (item in pendentes) {
                                if (min > 0) Scheduler.adiar(this, item, min)
                            }
                            Soando.limpar()
                            silenciar()
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getLongExtra("id", -1L)
        if (Store.items.any { it.id == id && !it.done }) Soando.add(id)
    }
}

@Composable
fun AlarmeTela(item: Item, onFeito: () -> Unit, onDepois: () -> Unit, onAdiar: (Int) -> Unit) {
    val p = LocalPaleta.current
    val pulso = rememberInfiniteTransition(label = "pulso")
    val esc by pulso.animateFloat(
        1f, 1.08f,
        infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "esc"
    )
    val brilho by pulso.animateFloat(
        0.18f, 0.5f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "brilho"
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ArteAltura(Logos.wmH, p.marca, 16.dp)
        Spacer(Modifier.weight(1f))
        if (item.midia.isNotBlank()) MidiaAlarme(item.midia, esc) else Box(Modifier.size(230.dp).scale(esc), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(p.destaque.copy(alpha = brilho))
            )
            Box(
                Modifier
                    .size(184.dp)
                    .clip(CircleShape)
                    .background(p.hero),
                contentAlignment = Alignment.Center
            ) {
                ArteAltura(Logos.tridente, p.heroArte, 100.dp)
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(p.destaque)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                if (item.isEvent) "COMPROMISSO" else "TAREFA",
                color = p.sobreDestaque, fontWeight = FontWeight.Black, fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            item.title,
            color = p.texto, fontSize = 34.sp, fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center, lineHeight = 38.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(fmtHora(item.minuteOfDay), color = p.textoSuave, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (item.local.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text("📍 " + item.local, color = p.textoSuave, fontSize = 18.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            BotoesLocal(item.local, item.transporte)
        }
        Spacer(Modifier.weight(1f))
        Text("Você fez?", color = p.texto, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onFeito,
            modifier = Modifier.fillMaxWidth().height(72.dp),
            shape = RoundedCornerShape(28.dp)
        ) {
            Text("✔  FEITO!", fontSize = 24.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onDepois,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text(
                "Ainda não — me cobra em ${Store.nagMinutes} min",
                color = p.texto, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("Me dê mais tempo para terminar:", color = p.textoSuave, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in MINUTOS_ADIAR) Pilula("$m min", false) { onAdiar(m) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

val MINUTOS_ADIAR = listOf(5, 10, 15, 30, 60)

/** Várias tarefas tocando na mesma hora: dispensa as já feitas e pede novo toque para o resto. */
@Composable
fun AlarmeLista(
    itens: List<Item>,
    onFeito: (Item) -> Unit,
    onAdiar: (Item, Int) -> Unit,
    onTodasDepois: (Int) -> Unit
) {
    val p = LocalPaleta.current
    var aberto by remember { mutableStateOf(0L) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        ArteAltura(Logos.wmH, p.marca, 16.dp)
        Spacer(Modifier.height(10.dp))
        Text("${itens.size} tarefas agora", color = p.texto, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text("Toque em ✔ nas que você já fez.", color = p.textoSuave, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(itens.size, key = { itens[it].id }) { k ->
                val item = itens[k]
                Cartao {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = p.texto, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            val sub = listOf(
                                if (item.minuteOfDay >= 0) fmtHora(item.minuteOfDay) else "",
                                if (item.local.isNotBlank()) "📍 " + item.local else ""
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, color = p.textoSuave, fontSize = 13.sp)
                        }
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(p.destaque).clickable { onFeito(item) },
                            contentAlignment = Alignment.Center
                        ) { Text("✔", color = p.sobreDestaque, fontSize = 24.sp, fontWeight = FontWeight.Black) }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (aberto == item.id) "Quanto tempo você precisa?" else "⏳ Me dê mais tempo",
                        color = p.destaque, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        modifier = Modifier.clickable { aberto = if (aberto == item.id) 0L else item.id }
                    )
                    if (aberto == item.id) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (m in MINUTOS_ADIAR) Pilula("$m min", false) { onAdiar(item, m) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Tocar de novo todas as que restam em:", color = p.textoSuave, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pilula("${Store.nagMinutes} min", false) { onTodasDepois(Store.nagMinutes) }
            for (m in MINUTOS_ADIAR.filter { it != Store.nagMinutes }) Pilula("$m min", false) { onTodasDepois(m) }
        }
    }
}

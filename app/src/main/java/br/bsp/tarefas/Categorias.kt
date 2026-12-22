package br.bsp.tarefas

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CORES_CAT = listOf(
    Color(0xFFF9834E), Color(0xFF28799F), Color(0xFF2E9E5B), Color(0xFF8E5BD8),
    Color(0xFFD4A017), Color(0xFFD64550), Color(0xFF16A6A6)
)

fun corCategoria(nome: String): Color = CORES_CAT[(nome.hashCode() and 0x7fffffff) % CORES_CAT.size]

@Composable
fun ChipCategoria(nome: String) {
    val p = LocalPaleta.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(corCategoria(nome)))
        Spacer(Modifier.width(6.dp))
        Text(nome, color = p.textoSuave, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Escolhe uma categoria (ou cria uma nova na hora). */
@Composable
fun SeletorCategoria(valor: String, onValor: (String) -> Unit) {
    var novo by remember { mutableStateOf(false) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Pilula("Nenhuma", valor.isBlank()) { onValor("") }
        for (c in Store.categorias.toList()) {
            Pilula(c, valor == c) { onValor(c) }
        }
        Pilula("＋ Nova…", false) { novo = true }
    }
    if (novo) {
        var txt by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { novo = false },
            title = { Text("Nova categoria") },
            text = {
                OutlinedTextField(
                    value = txt,
                    onValueChange = { txt = it },
                    singleLine = true,
                    placeholder = { Text("Ex.: Casa, Faculdade…") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (txt.isNotBlank()) {
                        Store.addCategoria(txt)
                        onValor(txt.trim())
                    }
                    novo = false
                }) { Text("Criar") }
            },
            dismissButton = { TextButton(onClick = { novo = false }) { Text("Cancelar") } }
        )
    }
}

/** Cartão de Ajustes para ver, criar e remover categorias. */
@Composable
fun AjustesCategorias() {
    val p = LocalPaleta.current
    var novo by remember { mutableStateOf("") }
    Cartao {
        Text("Categorias", color = p.texto, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text(
            "Servem para agrupar compromissos, tarefas e lembretes do dia.",
            color = p.textoSuave, fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))
        for (c in Store.categorias.toList()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ChipCategoria(c) }
                TextButton(onClick = { Store.removerCategoria(c) }) {
                    Text("Remover", color = Vermelho, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = novo,
                onValueChange = { novo = it },
                singleLine = true,
                placeholder = { Text("Nova categoria") },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            BotaoIa("Criar", novo.isNotBlank()) {
                Store.addCategoria(novo)
                novo = ""
            }
        }
    }
}

package br.bsp.tarefas

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

/**
 * Endereços e mapas.
 * Sem chave do Google: sugestões do Photon (OpenStreetMap) e prévia com tiles do OpenStreetMap.
 * Com chave do Google Maps (opcional): sugestões do Places e prévia do Static Maps.
 */
object Geo {
    private const val UA = "SantoPecadoTarefas/1.0 (app pessoal)"
    private val cacheMapa = HashMap<String, Bitmap>()
    private val cacheCoord = HashMap<String, DoubleArray>()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun get(url: String, ms: Int = 8000): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = ms
            c.readTimeout = ms
            c.setRequestProperty("User-Agent", UA)
            if (c.responseCode in 200..299) c.inputStream.readBytes() else null
        } finally {
            c.disconnect()
        }
    }

    suspend fun sugerir(texto: String): List<String> = withContext(Dispatchers.IO) {
        val t = texto.trim()
        if (t.length < 3) return@withContext emptyList()
        if (Store.mapsKey.isNotBlank()) {
            try {
                val c = URL("https://places.googleapis.com/v1/places:autocomplete").openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.setRequestProperty("X-Goog-Api-Key", Store.mapsKey)
                    val pos = posicao()
                    val corpo = JSONObject().put("input", t).put("languageCode", "pt-BR").put("regionCode", "BR")
                        .put(
                            "locationBias",
                            JSONObject().put(
                                "circle",
                                JSONObject().put("center", JSONObject().put("latitude", pos[0]).put("longitude", pos[1])).put("radius", 50000.0)
                            )
                        )
                        .put("origin", JSONObject().put("latitude", pos[0]).put("longitude", pos[1]))
                    c.outputStream.use { it.write(corpo.toString().toByteArray()) }
                    if (c.responseCode in 200..299) {
                        val o = JSONObject(c.inputStream.readBytes().toString(Charsets.UTF_8))
                        val a = o.optJSONArray("suggestions") ?: JSONArray()
                        val r = ArrayList<String>()
                        for (i in 0 until a.length()) {
                            val tx = a.getJSONObject(i).optJSONObject("placePrediction")?.optJSONObject("text")?.optString("text")
                            if (!tx.isNullOrBlank()) r.add(tx)
                        }
                        if (r.isNotEmpty()) return@withContext r.take(5)
                    }
                } finally {
                    c.disconnect()
                }
            } catch (e: Exception) {
            }
        }
        val perto = photon(t, 5, true)
        if (perto.size >= 5) return@withContext perto
        val mais = photon(t, 10, false)
        (perto + mais.filter { it !in perto }).take(5)
    }

    /** Posição para afunilar a busca: última posição do aparelho, ou Brasília se ainda não houver. */
    private fun posicao(): DoubleArray =
        if (Store.posLat != 0.0 || Store.posLon != 0.0) doubleArrayOf(Store.posLat, Store.posLon)
        else doubleArrayOf(-15.79, -47.88)

    /** Busca no Photon; "perto" restringe a ~50 km ao redor de você, senão vale o Brasil inteiro com prioridade para perto. */
    private fun photon(q: String, limite: Int, perto: Boolean): List<String> {
        return try {
            val pos = posicao()
            val d = 0.45
            val dl = d / Math.cos(Math.toRadians(pos[0]))
            val caixa = if (perto) "&bbox=${pos[1] - dl},${pos[0] - d},${pos[1] + dl},${pos[0] + d}" else ""
            val u = "https://photon.komoot.io/api/?q=${enc(q)}&limit=$limite&lat=${pos[0]}&lon=${pos[1]}$caixa"
            val b = get(u) ?: return emptyList()
            val f = JSONObject(b.toString(Charsets.UTF_8)).optJSONArray("features") ?: return emptyList()
            val r = ArrayList<String>()
            for (i in 0 until f.length()) {
                val o = f.getJSONObject(i)
                val pr = o.optJSONObject("properties") ?: continue
                if (pr.optString("countrycode").isNotBlank() && !pr.optString("countrycode").equals("BR", true)) continue
                val rua = listOf(pr.optString("street"), pr.optString("housenumber")).filter { it.isNotBlank() }.joinToString(", ")
                val partes = listOf(pr.optString("name"), rua, pr.optString("district"), pr.optString("city"), pr.optString("state"))
                    .filter { it.isNotBlank() }.distinct()
                val rotulo = partes.joinToString(", ")
                if (rotulo.isNotBlank() && rotulo !in r) r.add(rotulo)
                val co = o.optJSONObject("geometry")?.optJSONArray("coordinates")
                if (co != null && co.length() >= 2) cacheCoord[rotulo] = doubleArrayOf(co.getDouble(1), co.getDouble(0))
            }
            r
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun coordenadas(end: String): DoubleArray? {
        cacheCoord[end]?.let { return it }
        Regex("^\\s*(-?\\d+\\.\\d+)\\s*,\\s*(-?\\d+\\.\\d+)\\s*$").find(end)?.let {
            return doubleArrayOf(it.groupValues[1].toDouble(), it.groupValues[2].toDouble())
        }
        photon(end, 5, true)
        cacheCoord[end]?.let { return it }
        photon(end, 10, false)
        cacheCoord[end]?.let { return it }
        // O rótulo pode não voltar idêntico: usa o primeiro resultado brasileiro mais próximo.
        return try {
            val pos = posicao()
            val b = get("https://photon.komoot.io/api/?q=${enc(end)}&limit=5&lat=${pos[0]}&lon=${pos[1]}") ?: return null
            val f = JSONObject(b.toString(Charsets.UTF_8)).optJSONArray("features") ?: return null
            for (i in 0 until f.length()) {
                val o = f.getJSONObject(i)
                val cc = o.optJSONObject("properties")?.optString("countrycode") ?: ""
                if (cc.isNotBlank() && !cc.equals("BR", true)) continue
                val co = o.getJSONObject("geometry").getJSONArray("coordinates")
                val r = doubleArrayOf(co.getDouble(1), co.getDouble(0))
                cacheCoord[end] = r
                return r
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    suspend fun mapa(end: String): Bitmap? = withContext(Dispatchers.IO) {
        val chave = end.trim()
        if (chave.isBlank()) return@withContext null
        cacheMapa[chave]?.let { return@withContext it }
        var bmp: Bitmap? = null
        if (Store.mapsKey.isNotBlank()) {
            try {
                val u = "https://maps.googleapis.com/maps/api/staticmap?center=${enc(chave)}&zoom=16&size=512x256&scale=2" +
                    "&markers=color:red%7C${enc(chave)}&key=${enc(Store.mapsKey)}"
                get(u)?.let { bmp = BitmapFactory.decodeByteArray(it, 0, it.size) }
            } catch (e: Exception) {
            }
        }
        if (bmp == null) bmp = try { osm(chave) } catch (e: Exception) { null }
        bmp?.let { cacheMapa[chave] = it }
        bmp
    }

    private fun osm(end: String): Bitmap? {
        val co = coordenadas(end) ?: return null
        val z = 16
        val n = 1 shl z
        val lat = Math.toRadians(co[0])
        val x = (co[1] + 180.0) / 360.0 * n
        val y = (1.0 - ln(tan(lat) + 1.0 / Math.cos(lat)) / PI) / 2.0 * n
        val tx = x.toInt()
        val ty = y.toInt()
        val grande = Bitmap.createBitmap(768, 768, Bitmap.Config.ARGB_8888)
        val cv = Canvas(grande)
        cv.drawColor(AColor.rgb(230, 230, 230))
        var ok = false
        for (dx in -1..1) for (dy in -1..1) {
            try {
                val b = get("https://tile.openstreetmap.org/$z/${tx + dx}/${ty + dy}.png") ?: continue
                val t = BitmapFactory.decodeByteArray(b, 0, b.size) ?: continue
                cv.drawBitmap(t, ((dx + 1) * 256).toFloat(), ((dy + 1) * 256).toFloat(), null)
                ok = true
            } catch (e: Exception) {
            }
        }
        if (!ok) return null
        val cx = ((x - (tx - 1)) * 256).toInt()
        val cy = ((y - (ty - 1)) * 256).toInt()
        val esq = (cx - 256).coerceIn(0, 768 - 512)
        val topo = (cy - 128).coerceIn(0, 768 - 256)
        val rec = Bitmap.createBitmap(grande, esq, topo, 512, 256)
        val c2 = Canvas(rec)
        val px = (cx - esq).toFloat()
        val py = (cy - topo).toFloat()
        val pr = Paint(Paint.ANTI_ALIAS_FLAG)
        pr.color = AColor.WHITE
        c2.drawCircle(px, py, 15f, pr)
        pr.color = AColor.rgb(229, 72, 77)
        c2.drawCircle(px, py, 11f, pr)
        pr.color = AColor.WHITE
        c2.drawCircle(px, py, 4f, pr)
        pr.textSize = 14f
        pr.color = AColor.rgb(70, 70, 70)
        c2.drawText("© OpenStreetMap", 340f, 248f, pr)
        return rec
    }

    fun temPermissaoLocal(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Atualiza a posição guardada (última conhecida e, no Android 11+, uma leitura nova). */
    fun atualizarPosicao(ctx: Context) {
        if (!temPermissaoLocal(ctx)) return
        try {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            var melhor: android.location.Location? = null
            for (prov in lm.getProviders(true)) {
                try {
                    val l = lm.getLastKnownLocation(prov)
                    if (l != null && (melhor == null || l.time > melhor.time)) melhor = l
                } catch (e: SecurityException) {
                }
            }
            melhor?.let { Store.guardarPos(it.latitude, it.longitude) }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                val prov = when {
                    lm.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER) -> android.location.LocationManager.NETWORK_PROVIDER
                    lm.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER) -> android.location.LocationManager.GPS_PROVIDER
                    else -> null
                }
                if (prov != null) {
                    lm.getCurrentLocation(prov, null, ctx.mainExecutor) { loc ->
                        if (loc != null) Store.guardarPos(loc.latitude, loc.longitude)
                    }
                }
            }
        } catch (e: Exception) {
        }
    }

    private fun abrir(ctx: Context, uri: String, pacote: String?): Boolean {
        fun tentar(comPacote: Boolean): Boolean = try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (comPacote && pacote != null) i.setPackage(pacote)
            ctx.startActivity(i)
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: Exception) {
            false
        }
        return tentar(true) || tentar(false)
    }

    private val rxLink = Regex(
        "(maps\\.app\\.goo\\.gl|goo\\.gl/maps|google\\.[a-z.]+/maps|waze\\.com/ul|waze\\.com/live-map)", RegexOption.IGNORE_CASE
    )

    fun pareceLocal(t: String): Boolean = rxLink.containsMatchIn(t)

    /** Transforma o que o Google Maps ou o Waze compartilham (ou o que foi copiado) num endereço. */
    suspend fun extrairLocal(texto: String): String = withContext(Dispatchers.IO) {
        val linhas = texto.lines()
            .map { it.replace(Regex("https?://\\S+"), "").trim() }
            .filter { it.isNotBlank() }
        val txt = linhas.joinToString(", ").replace(Regex("^Waze:?\\s*", RegexOption.IGNORE_CASE), "").trim()
        if (txt.isNotBlank()) return@withContext txt
        val url = Regex("https?://\\S+").find(texto)?.value ?: return@withContext ""
        try {
            var u = url
            for (k in 0 until 6) {
                val c = URL(u).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 6000
                c.readTimeout = 6000
                c.setRequestProperty("User-Agent", "Mozilla/5.0")
                val code = c.responseCode
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (code in 300..399 && loc != null) u = if (loc.startsWith("http")) loc else URL(URL(u), loc).toString() else break
            }
            val coord = Regex("@(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)").find(u)
                ?: Regex("[?&]ll=(-?\\d+\\.\\d+)%2C(-?\\d+\\.\\d+)").find(u)
                ?: Regex("[?&]ll=(-?\\d+\\.\\d+),(-?\\d+\\.\\d+)").find(u)
            val nome = Regex("/place/([^/@?]+)").find(u)?.groupValues?.get(1)
                ?: Regex("[?&]q=([^&]+)").find(u)?.groupValues?.get(1)
            val rotulo = nome?.let { java.net.URLDecoder.decode(it.replace("+", " "), "UTF-8") }
            if (!rotulo.isNullOrBlank()) {
                if (coord != null) cacheCoord[rotulo] = doubleArrayOf(coord.groupValues[1].toDouble(), coord.groupValues[2].toDouble())
                rotulo
            } else if (coord != null) "${coord.groupValues[1]}, ${coord.groupValues[2]}" else ""
        } catch (e: Exception) {
            ""
        }
    }

    /** Abre o app de mapas já pesquisando o que foi digitado; o usuário acha o lugar e compartilha de volta. */
    fun pesquisarNoApp(ctx: Context, consulta: String) {
        val q = consulta.trim()
        val ok = if (Store.mapaApp == "waze") {
            if (q.isBlank()) ctx.packageManager.getLaunchIntentForPackage("com.waze")?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } ?: false
            else abrir(ctx, "https://waze.com/ul?q=${enc(q)}", "com.waze")
        } else {
            abrir(ctx, if (q.isBlank()) "geo:0,0" else "geo:0,0?q=${enc(q)}", "com.google.android.apps.maps")
        }
        if (ok) Toast.makeText(
            ctx, "Ache o lugar, toque em Compartilhar e escolha Santo Pecado Tarefas (ou copie o endereço e use Colar)", Toast.LENGTH_LONG
        ).show()
        else Toast.makeText(ctx, "Não consegui abrir o mapa.", Toast.LENGTH_SHORT).show()
    }

    fun pacoteMapa(): String = if (Store.mapaApp == "waze") "com.waze" else "com.google.android.apps.maps"

    fun pacoteTransporte(t: String): String = if (t == "99") "com.taxis99" else "com.ubercab"

    fun nomeMapa(): String = if (Store.mapaApp == "waze") "Waze" else "Google Maps"

    fun abrirMapa(ctx: Context, end: String) {
        if (end.isBlank()) return
        val ok = if (Store.mapaApp == "waze") {
            abrir(ctx, "https://waze.com/ul?q=${enc(end)}&navigate=yes", "com.waze")
        } else {
            abrir(ctx, "geo:0,0?q=${enc(end)}", "com.google.android.apps.maps")
        }
        if (!ok) Toast.makeText(ctx, "Não consegui abrir o mapa.", Toast.LENGTH_SHORT).show()
    }

    fun nomeTransporte(t: String): String = if (t == "99") "99" else "Uber"

    fun abrirTransporte(ctx: Context, t: String, end: String) {
        if (end.isBlank() || t.isBlank()) return
        if (t == "uber") {
            val ok = abrir(ctx, "uber://?action=setPref&dropoff[formatted_address]=${enc(end)}", "com.ubercab") ||
                abrir(ctx, "https://m.uber.com/ul/?action=setPref&dropoff%5Bformatted_address%5D=${enc(end)}", null)
            if (!ok) Toast.makeText(ctx, "Não consegui abrir o Uber.", Toast.LENGTH_SHORT).show()
        } else {
            // O 99 não tem link público para destino: copia o endereço e abre o app.
            try {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Destino", end))
                Toast.makeText(ctx, "Endereço copiado: cole no destino do 99", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
            }
            val i = ctx.packageManager.getLaunchIntentForPackage("com.taxis99")
            if (i != null) ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else abrir(ctx, "market://details?id=com.taxis99", null)
        }
    }
}

// ------------------------------------------------------------------ campos e prévia

/** Ícone real do app, lido do próprio celular (se o app não estiver instalado, mostra a inicial). */
@Composable
fun IconeApp(pacote: String, nome: String, tam: androidx.compose.ui.unit.Dp = 20.dp) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val bmp = remember(pacote) {
        try {
            val d = ctx.packageManager.getApplicationIcon(pacote)
            val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            d.setBounds(0, 0, 96, 96)
            d.draw(c)
            b
        } catch (e: Exception) {
            null
        }
    }
    if (bmp != null) {
        Image(bmp.asImageBitmap(), nome, Modifier.size(tam).clip(RoundedCornerShape(tam / 4)))
    } else {
        Box(Modifier.size(tam).clip(RoundedCornerShape(tam / 4)).background(p.textoSuave.copy(alpha = 0.3f)), contentAlignment = Alignment.Center) {
            Text(nome.take(1), color = p.texto, fontSize = (tam.value * 0.55f).sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun PilulaApp(texto: String, pacote: String, selecionado: Boolean, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(50)
    Row(
        Modifier
            .clip(forma)
            .background(if (selecionado) p.destaque else Color.Transparent)
            .border(1.5.dp, if (selecionado) p.destaque else p.texto.copy(alpha = 0.3f), forma)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconeApp(pacote, texto, 22.dp)
        Spacer(Modifier.width(8.dp))
        Text(texto, color = if (selecionado) p.sobreDestaque else p.texto, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun CampoLocal(valor: String, onChange: (String) -> Unit) {
    val p = LocalPaleta.current
    var sugestoes by remember { mutableStateOf(listOf<String>()) }
    var ignorar by remember { mutableStateOf(valor) }
    val ctx = LocalContext.current
    val pedir = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) { Geo.atualizarPosicao(ctx) }
    LaunchedEffect(Unit) {
        if (Geo.temPermissaoLocal(ctx)) Geo.atualizarPosicao(ctx)
        else pedir.launch(
            arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
        )
    }
    LaunchedEffect(valor) {
        if (valor.trim().length < 3 || valor == ignorar) {
            sugestoes = emptyList()
        } else {
            delay(450)
            sugestoes = Geo.sugerir(valor)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = valor,
            onValueChange = { onChange(it) },
            placeholder = { Text("Local (opcional) — comece a digitar o endereço") },
            supportingText = { Text(if (Store.posLat != 0.0 || Store.posLon != 0.0) "Buscando perto de você" else "Buscando no Brasil, perto de Brasília") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(18.dp)
        )
        if (sugestoes.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.cartao)
                    .border(1.dp, p.borda, RoundedCornerShape(16.dp))
            ) {
                for (s in sugestoes) {
                    Text(
                        "📍 $s", color = p.texto, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable {
                            ignorar = s
                            onChange(s)
                            sugestoes = emptyList()
                        }.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun BotoesBuscaApp(local: String, onLocal: (String) -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val escopo = androidx.compose.runtime.rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.destaque, RoundedCornerShape(50))
                .clickable { Geo.pesquisarNoApp(ctx, local) }.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconeApp(Geo.pacoteMapa(), Geo.nomeMapa(), 18.dp)
            Spacer(Modifier.width(6.dp))
            Text("Pesquisar no " + Geo.nomeMapa(), color = p.destaque, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
        Text(
            "📋 Colar", color = p.destaque, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.destaque, RoundedCornerShape(50))
                .clickable {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
                    if (t.isBlank()) Toast.makeText(ctx, "Nada copiado ainda.", Toast.LENGTH_SHORT).show()
                    else escopo.launch {
                        val e = Geo.extrairLocal(t)
                        if (e.isNotBlank()) onLocal(e) else Toast.makeText(ctx, "Não achei um endereço no que foi copiado.", Toast.LENGTH_SHORT).show()
                    }
                }.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun PreviewMapa(endereco: String) {
    val p = LocalPaleta.current
    val ctx = LocalContext.current
    var bmp by remember(endereco) { mutableStateOf<Bitmap?>(null) }
    var estado by remember(endereco) { mutableIntStateOf(0) }
    LaunchedEffect(endereco, Store.mapsKey) {
        estado = 0
        delay(700)
        val b = Geo.mapa(endereco)
        bmp = b
        estado = if (b != null) 1 else 2
    }
    val waze = Store.mapaApp == "waze"
    val cor = if (waze) Color(0xFF33CCFF) else Color(0xFF4285F4)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, p.borda, RoundedCornerShape(18.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(p.cartao), contentAlignment = Alignment.Center) {
            val b = bmp
            if (estado == 1 && b != null) {
                Image(b.asImageBitmap(), "Mapa", Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Crop)
            } else {
                Text(if (estado == 0) "Carregando o mapa…" else "Sem prévia do mapa para este endereço", color = p.textoSuave, fontSize = 13.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(cor).clickable { Geo.abrirMapa(ctx, endereco) }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconeApp(Geo.pacoteMapa(), Geo.nomeMapa(), 26.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                "Abrir no " + Geo.nomeMapa(),
                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp
            )
        }
    }
}

@Composable
fun BotoesLocal(local: String, transporte: String) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    if (local.isBlank()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).border(1.dp, p.destaque, RoundedCornerShape(50))
                .clickable { Geo.abrirMapa(ctx, local) }.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconeApp(Geo.pacoteMapa(), Geo.nomeMapa(), 18.dp)
            Spacer(Modifier.width(6.dp))
            Text(Geo.nomeMapa(), color = p.destaque, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        if (transporte.isNotBlank()) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(p.destaque)
                    .clickable { Geo.abrirTransporte(ctx, transporte, local) }.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconeApp(Geo.pacoteTransporte(transporte), Geo.nomeTransporte(transporte), 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(Geo.nomeTransporte(transporte), color = p.sobreDestaque, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun AjustesMapa() {
    val p = LocalPaleta.current
    var chave by remember { mutableStateOf(Store.mapsKey) }
    Cartao {
        Text("Mapas e endereços", color = p.texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Mapa padrão", color = p.textoSuave, fontSize = 13.sp)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PilulaApp("Google Maps", "com.google.android.apps.maps", Store.mapaApp != "waze") { Store.guardarMapa("google", chave) }
            PilulaApp("Waze", "com.waze", Store.mapaApp == "waze") { Store.guardarMapa("waze", chave) }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Chave do Google Maps (opcional). Sem ela, o autocomplete e a prévia usam o OpenStreetMap, de graça. " +
                "Com ela, usam o Google (Places e Static Maps, exige conta com faturamento ativo no Google Cloud).",
            color = p.textoSuave, fontSize = 12.sp
        )
        OutlinedTextField(
            value = chave,
            onValueChange = { chave = it; Store.guardarMapa(Store.mapaApp, it) },
            placeholder = { Text("Chave da API (opcional)") },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true,
            shape = RoundedCornerShape(18.dp)
        )
    }
}

// ------------------------------------------------------------------ aviso de véspera de viagem

object ViagemAviso {
    private const val CANAL = "bsp_viagem"

    private fun codigo(id: Long): Int = (id % 900000).toInt() + 3_000_000

    private fun pi(ctx: Context, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, codigo(id), Intent(ctx, ViagemReceiver::class.java).putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun cancelar(ctx: Context, id: Long) {
        try {
            ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, id))
        } catch (e: Exception) {
        }
    }

    /** Agenda para as 20h da véspera de cada viagem com data, se ainda não passou. */
    fun agendar(ctx: Context) {
        for (l in Store.listas.toList()) {
            if (l.tipo != "V") continue
            cancelar(ctx, l.id)
            if (l.data < 0) continue
            try {
                val quando = java.time.LocalDate.ofEpochDay(l.data).minusDays(1).atTime(20, 0)
                if (!quando.isAfter(LocalDateTime.now())) continue
                val ms = quando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val am = ctx.getSystemService(AlarmManager::class.java)
                try {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(ctx, l.id))
                } catch (e: SecurityException) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi(ctx, l.id))
                }
            } catch (e: Exception) {
            }
        }
    }

    fun mostrar(ctx: Context, id: Long) {
        val l = Store.listas.firstOrNull { it.id == id } ?: return
        val faltam = l.itens.count { !it.feito }
        if (faltam == 0) return
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CANAL, "Viagens", NotificationManager.IMPORTANCE_HIGH))
            val abrir = PendingIntent.getActivity(
                ctx, codigo(id), Intent(ctx, MainActivity::class.java).putExtra("listas", true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = androidx.core.app.NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Viagem amanhã: " + l.nome)
                .setContentText("Faltam $faltam itens no check-up. Toque para conferir.")
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setCategory(androidx.core.app.NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .build()
            nm.notify(codigo(id), n)
        } catch (e: Exception) {
        }
    }
}

class ViagemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        ViagemAviso.mostrar(context, intent.getLongExtra("id", -1L))
    }
}

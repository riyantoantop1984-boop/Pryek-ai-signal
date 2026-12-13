package com.aibbma.prosignal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

private val Gold = Color(0xFFD6A84B)
private val Night = Color(0xFF090B10)
private val Panel = Color(0xFF171B24)
private val Green = Color(0xFF54D68B)
private val Red = Color(0xFFFF7777)

private data class Candle(val epoch: Long, val open: Double, val high: Double, val low: Double, val close: Double)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SignalScreen() }
    }
}

@Composable
private fun SignalScreen() {
    var market by remember { mutableStateOf("XAUUSD") }
    var connection by remember { mutableStateOf("BELUM TERHUBUNG") }
    var quote by remember { mutableStateOf("--") }
    var detail by remember { mutableStateOf("Tekan HUBUNGKAN DATA LIVE.") }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    var candles by remember { mutableStateOf(mapOf(5 to emptyList<Candle>(), 15 to emptyList<Candle>(), 60 to emptyList<Candle>(), 240 to emptyList<Candle>())) }
    var selectedTf by remember { mutableIntStateOf(15) }
    val client = remember { OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build() }

    fun connect(symbol: String) {
        socket?.close(1000, "switch market")
        connection = "MENGHUBUNGKAN..."
        quote = "--"
        candles = mapOf(5 to emptyList(), 15 to emptyList(), 60 to emptyList(), 240 to emptyList())
        detail = "Meminta daftar instrumen Deriv..."
        val request = Request.Builder().url("wss://api.derivws.com/trading/v1/options/ws/public").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                connection = "TERHUBUNG"
                webSocket.send(JSONObject().put("active_symbols", "full").put("req_id", 1).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)
                    val obj = root.optJSONObject("data") ?: root
                    val arr = obj.optJSONArray("active_symbols")
                    if (arr != null) {
                        var selected: String? = null
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val code = item.optString("symbol", item.optString("underlying_symbol", ""))
                            val name = item.optString("display_name", item.optString("underlying_symbol_name", "")).uppercase()
                            val match = if (symbol == "XAUUSD") {
                                code.uppercase().contains("XAU") || name.contains("GOLD")
                            } else {
                                code.uppercase().contains("BTC") || name.contains("BITCOIN") || name.contains("BTC/USD")
                            }
                            if (match && code.isNotBlank() && !name.contains("BASKET") && !name.contains("VOLATILITY")) {
                                selected = code
                                break
                            }
                        }
                        if (selected == null) {
                            connection = "INSTRUMEN TIDAK DITEMUKAN"
                            detail = "Deriv tidak mengirim simbol yang cocok untuk $symbol."
                        } else {
                            connection = "MEMUAT CANDLE"
                            detail = "Instrumen $selected ditemukan. Mengambil candle M5, M15, H1, H4..."
                            val intervals = listOf(5, 15, 60, 240)
                            intervals.forEachIndexed { index, minutes ->
                                webSocket.send(JSONObject()
                                    .put("ticks_history", selected)
                                    .put("count", 120)
                                    .put("end", "latest")
                                    .put("style", "candles")
                                    .put("granularity", minutes * 60)
                                    .put("req_id", 10 + index).toString())
                            }
                            webSocket.send(JSONObject().put("ticks", selected).put("subscribe", 1).put("req_id", 2).toString())
                        }
                    }

                    val candlesArray = obj.optJSONArray("candles")
                    if (candlesArray != null) {
                        val echo = obj.optJSONObject("echo_req") ?: root.optJSONObject("echo_req")
                        val granularity = echo?.optInt("granularity", 900) ?: 900
                        val minutes = (granularity / 60).coerceIn(1, 1440)
                        val parsed = mutableListOf<Candle>()
                        for (i in 0 until candlesArray.length()) {
                            val c = candlesArray.optJSONObject(i) ?: continue
                            val epoch = c.optLong("epoch", 0L)
                            val o = c.optDouble("open", Double.NaN)
                            val h = c.optDouble("high", Double.NaN)
                            val l = c.optDouble("low", Double.NaN)
                            val close = c.optDouble("close", Double.NaN)
                            if (epoch > 0 && o.isFinite() && h.isFinite() && l.isFinite() && close.isFinite()) {
                                parsed.add(Candle(epoch, o, h, l, close))
                            }
                        }
                        if (parsed.isNotEmpty()) {
                            candles = candles.toMutableMap().also { it[minutes] = parsed.sortedBy { c -> c.epoch } }
                            connection = "LIVE DATA"
                            detail = "Candle berhasil dimuat: " + candles.values.sumOf { it.size } + " data."
                        }
                    }

                    val tick = obj.optJSONObject("tick")
                    if (tick != null) {
                        quote = tick.optString("quote", "--")
                        connection = "LIVE DATA"
                    }
                    val error = root.optJSONObject("error") ?: obj.optJSONObject("error")
                    if (error != null) {
                        connection = "ERROR DERIV"
                        detail = error.optString("message", "Permintaan data gagal.")
                    }
                } catch (e: Exception) {
                    detail = "Gagal membaca data: " + (e.message ?: "format tidak dikenal")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connection = "KONEKSI GAGAL"
                detail = t.message ?: "Tidak dapat tersambung ke Deriv."
            }
        })
    }

    val chartData = candles[selectedTf] ?: emptyList()
    val m15 = candles[15] ?: emptyList()
    val support = m15.takeLast(80).dropLast(1).minOfOrNull { it.low }
    val resistance = m15.takeLast(80).dropLast(1).maxOfOrNull { it.high }
    val latest = m15.lastOrNull()
    val emaStatus: (Int) -> String = { tf ->
        val list = candles[tf] ?: emptyList()
        if (list.size < 50) "DATA KURANG"
        else {
            val ema = list.takeLast(50).map { it.close }.average()
            if (list.last().close > ema) "DI ATAS EMA50" else if (list.last().close < ema) "DI BAWAH EMA50" else "NETRAL"
        }
    }
    val priceFormat: (Double?) -> String = { v -> if (v == null || !v.isFinite()) "--" else String.format(java.util.Locale.US, "%.2f", v) }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        Column(
            Modifier.fillMaxSize().background(Night).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AI BBMA PRO", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("DERIV LIVE • MARKET DATA", color = Color.LightGray, fontSize = 10.sp)
                }
                Text("V0.3", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("XAUUSD", "BTCUSD").forEach { item ->
                    Button(onClick = { market = item; connect(item) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = if (market == item) Gold else Panel)) {
                        Text(item, color = if (market == item) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("HARGA PASAR • $market", color = Color.LightGray, fontSize = 11.sp)
                        Text(connection, color = if (connection == "LIVE DATA") Green else Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(quote, color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(detail, color = Color.LightGray, fontSize = 11.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("CHART CANDLE", color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("OHLC DERIV", color = Color.LightGray, fontSize = 10.sp)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 15, 60, 240).forEach { tf ->
                            val label = when (tf) { 5 -> "M5"; 15 -> "M15"; 60 -> "H1"; else -> "H4" }
                            Button(onClick = { selectedTf = tf }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (selectedTf == tf) Gold else Color(0xFF252B36))) {
                                Text(label, color = if (selectedTf == tf) Color.Black else Color.White, fontSize = 10.sp)
                            }
                        }
                    }
                    if (chartData.size >= 2) {
                        CandleChart(chartData.takeLast(55), Modifier.fillMaxWidth().height(190.dp))
                        Text("Candle tersedia: ${chartData.size}", color = Color.Gray, fontSize = 10.sp)
                    } else {
                        Box(Modifier.fillMaxWidth().height(190.dp).background(Color(0xFF10141C), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Text("MENUNGGU DATA CANDLE", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF211D15)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("KEPUTUSAN AI", color = Color.LightGray, fontSize = 11.sp)
                    Text("WAIT", color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text("Mesin validasi BBMA asli belum selesai; tidak membuat sinyal palsu.", color = Color.White, fontSize = 10.sp)
                }
            }
            Text("STATUS MULTI-TIMEFRAME", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            listOf(240, 60, 15, 5).forEach { tf ->
                val label = when (tf) { 240 -> "H4"; 60 -> "H1"; 15 -> "M15"; else -> "M5" }
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(10.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = Gold, fontWeight = FontWeight.Bold)
                    Text(emaStatus(tf), color = Color.White, fontSize = 11.sp)
                    Text("${(candles[tf] ?: emptyList()).size} candle", color = Color.Gray, fontSize = 10.sp)
                }
            }
            Text("LEVEL SNR • RANGE 80 CANDLE M15", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("HARGA TERAKHIR", color = Color.LightGray, fontSize = 11.sp); Text(priceFormat(latest?.close), color = Gold, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SUPPORT (LOW)", color = Color.LightGray, fontSize = 11.sp); Text(priceFormat(support), color = Green, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("RESISTANCE (HIGH)", color = Color.LightGray, fontSize = 11.sp); Text(priceFormat(resistance), color = Red, fontWeight = FontWeight.Bold)
                    }
                    Divider(color = Color.DarkGray)
                    Text("SNR di atas adalah batas high/low 80 candle, belum zona pivot SNR final.", color = Color.Gray, fontSize = 10.sp)
                }
            }
            Button(onClick = { connect(market) }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold), shape = RoundedCornerShape(12.dp)) {
                Text("HUBUNGKAN / MUAT ULANG DATA", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Text("Data candle dan level range dihitung dari feed Deriv. BUY/SELL tetap WAIT sampai aturan BBMA Reentry + SNR lengkap diuji.", color = Color.Gray, fontSize = 10.sp)
        }
    }
}

@Composable
private fun CandleChart(data: List<Candle>, modifier: Modifier = Modifier) {
    Canvas(modifier.background(Color(0xFF10141C), RoundedCornerShape(12.dp)).padding(8.dp)) {
        if (data.isEmpty()) return@Canvas
        val lo = data.minOf { it.low }
        val hi = data.maxOf { it.high }
        val span = (hi - lo).takeIf { it > 0.0 } ?: 1.0
        val step = size.width / data.size
        val bodyWidth = max(2f, step * 0.58f)
        data.forEachIndexed { i, c ->
            val x = step * i + step / 2f
            val yHigh = size.height - (((c.high - lo) / span).toFloat() * size.height)
            val yLow = size.height - (((c.low - lo) / span).toFloat() * size.height)
            val yOpen = size.height - (((c.open - lo) / span).toFloat() * size.height)
            val yClose = size.height - (((c.close - lo) / span).toFloat() * size.height)
            val color = if (c.close >= c.open) Green else Red
            drawLine(color, Offset(x, yHigh), Offset(x, yLow), strokeWidth = 1.5f)
            drawLine(color, Offset(x, yOpen), Offset(x, yClose), strokeWidth = bodyWidth)
        }
    }
}

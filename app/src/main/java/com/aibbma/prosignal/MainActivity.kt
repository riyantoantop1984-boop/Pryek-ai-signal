package com.aibbma.prosignal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit

// Prototype UI: trading decisions remain WAIT until the full BBMA/SNR engine is validated.
private val Gold = Color(0xFFD6A84B)
private val Night = Color(0xFF090B10)
private val Panel = Color(0xFF171B24)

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
    var detail by remember { mutableStateOf("Menunggu data pasar Deriv.") }
    var socket by remember { mutableStateOf<WebSocket?>(null) }
    val client = remember { OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build() }

    fun connect(symbol: String) {
        socket?.close(1000, "switch market")
        connection = "MENGHUBUNGKAN..."
        quote = "--"
        val request = Request.Builder().url("wss://api.derivws.com/trading/v1/options/ws/public").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                connection = "TERHUBUNG - MEMUAT INSTRUMEN"
                webSocket.send(JSONObject().put("active_symbols", "full").put("req_id", 1).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val obj = JSONObject(text)
                    val payload = obj.optJSONObject("data") ?: obj
                    val arr = payload.optJSONArray("active_symbols")
                    if (arr != null) {
                        var selected: String? = null
                        if (arr != null) for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            // Current Deriv active_symbols schema uses underlying_symbol/name.
                            // Keep legacy fields as fallback for older response formats.
                            val rawCode = item.optString("underlying_symbol",
                                item.optString("symbol"))
                            val rawName = item.optString("underlying_symbol_name",
                                item.optString("display_name"))
                            val display = rawName.uppercase()
                            val code = rawCode.uppercase()
                            val marketText = "$display $code"
                            val isTarget = if (symbol == "XAUUSD") {
                                code.contains("XAU") || display.contains("GOLD")
                            } else {
                                code.contains("BTC") || display.contains("BITCOIN") ||
                                    display.contains("BTC/USD") || display.contains("BTC")
                            }
                            if (isTarget && !marketText.contains("BASKET") &&
                                !marketText.contains("VOLATILITY") && rawCode.isNotBlank()) {
                                selected = rawCode
                                break
                            }
                        }
                        if (selected != null) {
                            connection = "INSTRUMEN DITEMUKAN"
                            webSocket.send(JSONObject().put("ticks", selected).put("subscribe", 1).put("req_id", 2).toString())
                        } else {
                            connection = "INSTRUMEN TIDAK DITEMUKAN"
                            detail = "Daftar instrumen diterima (${arr.length()}), tetapi simbol $symbol tidak cocok."
                        }
                    }
                    val tick = (obj.optJSONObject("data") ?: obj).optJSONObject("tick")
                    if (tick != null) {
                        quote = tick.optString("quote", "--")
                        connection = "LIVE"
                        detail = "Data tick diterima. Analisis candle historis BBMA belum aktif."
                    }
                    val error = obj.optJSONObject("error") ?: (obj.optJSONObject("data") ?: obj).optJSONObject("error")
                    if (error != null) { connection = "GAGAL"; detail = error.optString("message", "Kesalahan koneksi Deriv") }
                } catch (_: Exception) { connection = "DATA TIDAK VALID" }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connection = "KONEKSI GAGAL"
                detail = t.message ?: "Tidak dapat tersambung ke server."
            }
        })
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        Column(
            Modifier.fillMaxSize().background(Night).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AI BBMA PRO", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("DERIV LIVE • SMART SIGNAL", color = Color.LightGray, fontSize = 10.sp)
                }
                Text("V0.2", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("XAUUSD", "BTCUSD").forEach { item ->
                    Button(
                        onClick = { market = item; connect(item) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = if (market == item) Gold else Panel)
                    ) { Text(item, color = if (market == item) Color.Black else Color.White, fontWeight = FontWeight.Bold) }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("HARGA PASAR • $market", color = Color.LightGray, fontSize = 11.sp)
                        Text(connection, color = if (connection == "LIVE") Color(0xFF54D68B) else Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(quote, color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(detail, color = Color.LightGray, fontSize = 11.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("CHART ANALISIS", color = Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("M15 • LIVE", color = Color.LightGray, fontSize = 10.sp)
                    }
                    Box(
                        Modifier.fillMaxWidth().height(155.dp).background(Color(0xFF10141C), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("▥", color = Gold, fontSize = 30.sp)
                            Text("MENUNGGU DATA CANDLE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("Grafik akan aktif setelah data OHLC tersedia", color = Color.Gray, fontSize = 10.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("M5", "M15", "H1", "H4").forEach {
                            Text(it, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF211D15)), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("KEPUTUSAN AI", color = Color.LightGray, fontSize = 11.sp)
                    Text("WAIT", color = Gold, fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Text("Menunggu validasi BBMA + SNR", color = Color.White, fontSize = 11.sp)
                }
            }
            Text("VALIDASI MULTI-TIMEFRAME", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("H4", "H1", "M15", "M5").forEach { tf ->
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(tf, color = Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("--", color = Color.White, fontWeight = FontWeight.Bold)
                            Text("WAIT", color = Color.Gray, fontSize = 9.sp)
                        }
                    }
                }
            }
            Text("LEVEL & SNR", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("ENTRY", color = Color.LightGray, fontSize = 11.sp); Text("--", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("STOP LOSS", color = Color.LightGray, fontSize = 11.sp); Text("--", color = Color(0xFFFF7777), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("TP1 / TP2 / TP3", color = Color.LightGray, fontSize = 11.sp); Text("-- / -- / --", color = Color(0xFF54D68B), fontWeight = FontWeight.Bold)
                    }
                    Divider(color = Color.DarkGray)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("SUPPORT", color = Color.LightGray, fontSize = 11.sp); Text("--", color = Color.White)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("RESISTANCE", color = Color.LightGray, fontSize = 11.sp); Text("--", color = Color.White)
                    }
                }
            }
            Button(onClick = { connect(market) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold), shape = RoundedCornerShape(12.dp)) {
                Text("HUBUNGKAN DATA LIVE", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Text("Riwayat sinyal • Belum ada transaksi tervalidasi", color = Color.Gray, fontSize = 10.sp)
            Text("Catatan: grafik OHLC dan mesin BBMA PRO belum aktif. Sinyal tetap WAIT sampai validasi selesai.", color = Color.Gray, fontSize = 10.sp)
        }
    }
}

// Build trigger after enabling AndroidX in gradle.properties.

// Retry build after temporary Maven Central rate limit.

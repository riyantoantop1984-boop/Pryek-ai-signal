package com.aibbma.prosignal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
        Column(Modifier.fillMaxSize().background(Night).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("AI BBMA PRO", color = Gold, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("DERIV LIVE SIGNAL  •  BUILD 0.1.0", color = Color.LightGray, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("XAUUSD", "BTCUSD").forEach { item ->
                    Button(onClick = { market = item; connect(item) }, colors = ButtonDefaults.buttonColors(containerColor = if (market == item) Gold else Panel)) {
                        Text(item, color = if (market == item) Color.Black else Color.White)
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(market, color = Color.LightGray)
                    Text(quote, color = Gold, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text(connection, color = if (connection == "LIVE") Color(0xFF54D68B) else Gold, fontSize = 12.sp)
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("KEPUTUSAN AI", color = Color.LightGray)
                    Text("WAIT", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("Belum ada sinyal terkonfirmasi", color = Color.LightGray, fontSize = 12.sp)
                }
            }
            Text("STATUS ANALISIS", color = Gold, fontWeight = FontWeight.Bold)
            Text(detail, color = Color.White, fontSize = 13.sp)
            Button(onClick = { connect(market) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                Text("HUBUNGKAN DATA LIVE", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Text("Sinyal belum aktif sampai validasi BBMA + SNR selesai diuji.", color = Color.Gray, fontSize = 10.sp)
        }
    }
}

// Build trigger after enabling AndroidX in gradle.properties.

// Retry build after temporary Maven Central rate limit.

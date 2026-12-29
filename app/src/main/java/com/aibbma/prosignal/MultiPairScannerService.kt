package com.aibbma.prosignal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import okhttp3.*
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

class MultiPairScannerService : Service() {
    private data class Bar(val epoch: Long, val open: Double, val high: Double, val low: Double, val close: Double)
    private data class Trend(val direction: Int, val line: Double, val atr: Double)
    private data class Market(val label: String, val symbol: String)

    private val markets = listOf(
        Market("BTCUSD", "cryBTCUSD"), Market("XAUUSD", "frxXAUUSD"),
        Market("EURUSD", "frxEURUSD"), Market("GBPUSD", "frxGBPUSD"),
        Market("USDJPY", "frxUSDJPY")
    )
    private val frames = listOf(5 to 300, 15 to 900, 60 to 3600, 240 to 14400)
    private val candles = mutableMapOf<String, MutableList<Bar>>()
    private val alerted = mutableMapOf<String, Long>()
    private val subscriptionMap = mutableMapOf<String, Pair<Int, Int>>()
    private val handler = Handler(Looper.getMainLooper())
    private var socket: WebSocket? = null
    private var stopped = false
    private val client by lazy {
        OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS).build()
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForeground(7410, notification("Memindai 5 pair • M5/M15/H1/H4", false))
        connect()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("scanner", "Status scanner", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel("signals", "Sinyal trading", NotificationManager.IMPORTANCE_HIGH))
        }
    }
    private fun notification(message: String, signal: Boolean): Notification {
        val channel = if (signal) "signals" else "scanner"
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channel) else Notification.Builder(this)
        return b.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(if (signal) "AI Trading Signal PRO" else "AI Scanner berjalan")
            .setContentText(message).setOngoing(!signal).setAutoCancel(signal).build()
    }
    private fun status(message: String) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(7410, notification(message, false))
    }
    private fun connect() {
        if (stopped || socket != null) return
        val req = Request.Builder().url("wss://api.derivws.com/trading/v1/options/ws/public")
            .header("Origin", "https://analisa.local").build()
        socket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (socket !== ws) return
                status("LIVE • 5 pair • M5/M15/H1/H4")
                markets.forEachIndexed { mi, market ->
                    frames.forEachIndexed { fi, tf ->
                        val id = mi * 10 + fi + 1
                        ws.send(JSONObject().put("ticks_history", market.symbol).put("end", "latest")
                            .put("style", "candles").put("granularity", tf.second)
                            .put("count", 300).put("subscribe", 1).put("req_id", id).toString())
                    }
                }
            }
            override fun onMessage(ws: WebSocket, text: String) {
                if (socket !== ws) return
                try {
                    val root = JSONObject(text)
                    if (root.has("error")) {
                        status("Feed error: " + (root.optJSONObject("error")?.optString("message") ?: "ditolak"))
                        return
                    }
                    val echo = root.optJSONObject("echo_req")
                    val id = root.optInt("req_id", echo?.optInt("req_id", -1) ?: -1)
                    val subscriptionId = root.optJSONObject("subscription")?.optString("id")
                    val pairAndFrame = if (id > 0) {
                        val pair = Pair((id - 1) / 10, (id - 1) % 10)
                        if (!subscriptionId.isNullOrBlank()) subscriptionMap[subscriptionId] = pair
                        pair
                    } else if (!subscriptionId.isNullOrBlank()) {
                        subscriptionMap[subscriptionId]
                    } else null
                    if (pairAndFrame == null) return
                    val mi = pairAndFrame.first
                    val fi = pairAndFrame.second
                    if (mi !in markets.indices || fi !in frames.indices) return
                    val market = markets[mi]
                    val tf = frames[fi].first
                    val list = candles.getOrPut(market.symbol + "_" + tf) { mutableListOf() }
                    val array = root.optJSONArray("candles")
                    if (array != null) {
                        val parsed = mutableListOf<Bar>()
                        for (i in 0 until array.length()) {
                            val bar = parse(array.optJSONObject(i) ?: continue) ?: continue
                            parsed.add(bar)
                        }
                        if (parsed.isNotEmpty()) {
                            list.clear()
                            list.addAll(parsed.sortedBy { it.epoch }.takeLast(350))
                        }
                    } else {
                        val obj = root.optJSONObject("ohlc")
                        val bar = if (obj == null) null else parse(obj)
                        if (bar != null) {
                            val index = list.indexOfFirst { it.epoch == bar.epoch }
                            if (index >= 0) list[index] = bar else list.add(bar)
                            while (list.size > 350) list.removeAt(0)
                        }
                    }
                    if (tf == 5) evaluate(market)
                    val ready = markets.count { m -> frames.all { f -> (candles[m.symbol + "_" + f.first]?.size ?: 0) >= 60 } }
                    status("LIVE • " + ready + "/5 pair siap • M5/M15/H1/H4")
                } catch (_: Exception) { }
            }
            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (socket !== ws) return
                socket = null
                status("Koneksi putus • mencoba ulang")
                reconnect()
            }
            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (socket !== ws) return
                socket = null
                status("Feed tertutup • mencoba ulang")
                reconnect()
            }
        })
    }
    private fun parse(o: JSONObject): Bar? {
        val op = o.optDouble("open", Double.NaN); val hi = o.optDouble("high", Double.NaN)
        val lo = o.optDouble("low", Double.NaN); val cl = o.optDouble("close", Double.NaN)
        if (!op.isFinite() || !hi.isFinite() || !lo.isFinite() || !cl.isFinite()) return null
        return Bar(o.optLong("epoch"), op, hi, lo, cl)
    }
    private fun reconnect() { if (!stopped) handler.postDelayed({ connect() }, 8000) }

    private fun trend(source: List<Bar>): Trend? {
        val d = source.dropLast(1)
        val n = 10
        if (d.size < n + 3) return null
        val tr = mutableListOf<Double>()
        for (i in 1 until d.size) {
            val c = d[i]; val p = d[i - 1].close
            tr.add(max(c.high - c.low, max(abs(c.high - p), abs(c.low - p))))
        }
        var atr = tr.take(n).average()
        var upper = 0.0; var lower = 0.0; var dir = 1
        for (i in n until tr.size) {
            if (i > n) atr = (atr * (n - 1) + tr[i]) / n
            val c = d[i + 1]; val mid = (c.high + c.low) / 2.0
            val bu = mid + 3.0 * atr; val bl = mid - 3.0 * atr
            val fu = if (i == n || bu < upper || d[i].close > upper) bu else upper
            val fl = if (i == n || bl > lower || d[i].close < lower) bl else lower
            if (dir < 0 && c.close > upper) dir = 1 else if (dir > 0 && c.close < lower) dir = -1
            upper = fu; lower = fl
        }
        return Trend(dir, if (dir > 0) lower else upper, atr)
    }
    private fun evaluate(m: Market) {
        val m5 = candles[m.symbol + "_5"] ?: return
        val m15 = candles[m.symbol + "_15"] ?: return
        val h1 = candles[m.symbol + "_60"] ?: return
        val h4 = candles[m.symbol + "_240"] ?: return
        if (listOf(m5, m15, h1, h4).any { it.size < 60 }) return
        val s5 = trend(m5) ?: return; val s15 = trend(m15) ?: return
        val s1 = trend(h1) ?: return; val s4 = trend(h4) ?: return
        val c5 = m5[m5.size - 2]; val prev5 = m5[m5.size - 3]; val c15 = m15[m15.size - 2]
        val tol = s15.atr * 0.25
        val pb = c15.low <= s15.line + tol && c15.close > s15.line
        val ps = c15.high >= s15.line - tol && c15.close < s15.line
        val range = (c5.high - c5.low).coerceAtLeast(1e-10)
        val body = abs(c5.close - c5.open) / range
        val pos = (c5.close - c5.low) / range
        val buy = s15.direction > 0 && s1.direction > 0 && s4.direction > 0 && pb &&
            c5.close > c5.open && c5.close > prev5.high && c5.close > s5.line && body >= .30 && pos >= .70
        val sell = s15.direction < 0 && s1.direction < 0 && s4.direction < 0 && ps &&
            c5.close < c5.open && c5.close < prev5.low && c5.close < s5.line && body >= .30 && pos <= .30
        if (!buy && !sell) return
        val side = if (buy) "BUY" else "SELL"
        val key = m.symbol + "_" + side
        if (c5.epoch <= (alerted[key] ?: 0L)) return
        alerted[key] = c5.epoch
        val msg = "ST M15/H1/H4 searah • candle M5 close • harga " + c5.close
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify((m.symbol + side).hashCode(), notification(side + " " + m.label + " • " + msg, true))
    }
    override fun onDestroy() {
        stopped = true; handler.removeCallbacksAndMessages(null)
        socket?.close(1000, "service stopped"); socket = null
        super.onDestroy()
    }
}
package com.aibbma.prosignal

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.*

private val Gold = Color(0xFFFFC857)
private val Night = Color(0xFF080D16)
private val Panel = Color(0xFF151F2E)
private val Green = Color(0xFF39D98A)
private val Red = Color(0xFFFF657A)
private data class Candle(val epoch: Long,val open:Double,val high:Double,val low:Double,val close:Double)
private data class SuperTrend(val direction:Int,val line:Double,val atr:Double)
private data class Analysis(val score:Int,val confidence:Int,val trend:String,val rsi:Double,val macd:Double,val adx:Double,val atr:Double,val support:Double,val resistance:Double,val signal:String,val reason:String,val st5:SuperTrend,val st15:SuperTrend,val st1h:SuperTrend,val st4h:SuperTrend,val cascadeStatus:String,val noiseStatus:String)

class MainActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
   requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),7411)
  }
  val scanner=android.content.Intent(this,MultiPairScannerService::class.java)
  if(android.os.Build.VERSION.SDK_INT>=android.os.Build.VERSION_CODES.O) startForegroundService(scanner) else startService(scanner)
  setContent{ SignalScreen() }
 }
}

private fun ema(values:List<Double>,period:Int):Double?{
 if(values.size<period)return null
 val k=2.0/(period+1); var e=values.take(period).average()
 for(v in values.drop(period))e=v*k+e*(1-k)
 return e
}
private fun rsi(v:List<Double>):Double{
 if(v.size<15)return 50.0
 val d=v.zipWithNext{a,b->b-a}.takeLast(14)
 val gain=d.filter{it>0}.sum()/14.0; val loss=-d.filter{it<0}.sum()/14.0
 return if(loss==0.0)100.0 else 100.0-100.0/(1+gain/loss)
}
private fun superTrend(data:List<Candle>,period:Int=10,multiplier:Double=3.0):SuperTrend?{
 if(data.size<period+2)return null
 val trs=mutableListOf<Double>()
 for(i in 1 until data.size){
  val c=data[i];val prev=data[i-1].close
  trs.add(max(c.high-c.low,max(abs(c.high-prev),abs(c.low-prev))))
 }
 var atr=trs.take(period).average()
 var upper=0.0;var lower=0.0;var direction=1;var line=0.0
 for(i in period until trs.size){
  if(i>period)atr=(atr*(period-1)+trs[i])/period
  val candle=data[i+1]
  val mid=(candle.high+candle.low)/2.0
  val basicUpper=mid+multiplier*atr
  val basicLower=mid-multiplier*atr
  val finalUpper=if(i==period)basicUpper else if(basicUpper<upper||data[i].close>upper)basicUpper else upper
  val finalLower=if(i==period)basicLower else if(basicLower>lower||data[i].close<lower)basicLower else lower
  direction=when{
   direction<0&&candle.close>upper->1
   direction>0&&candle.close<lower->-1
   else->direction
  }
  upper=finalUpper;lower=finalLower
  line=if(direction>0)lower else upper
 }
 return SuperTrend(direction,line,atr)
}
private fun analyze(data:List<Candle>,m5:List<Candle>,h1:List<Candle>,h4:List<Candle>):Analysis?{
 if(data.size<60||m5.size<12||h1.size<12||h4.size<12)return null
 val c=data.map{it.close}; val last=c.last()
 val e9=ema(c,9)?:return null; val e21=ema(c,21)?:return null; val e50=ema(c,50)?:return null
 val fast=ema(c,12)?:return null; val slow=ema(c,26)?:return null
 val macdLine=fast-slow
 val r=rsi(c)
 val slice=c.takeLast(20); val mid=slice.average()
 val sd=sqrt(slice.map{(it-mid).pow(2)}.average()); val upper=mid+2*sd; val lower=mid-2*sd
 val tr=data.takeLast(14).mapIndexed{idx,x->
   val prev=if(idx==0)data[data.size-15].close else data[data.size-14+idx-1].close
   max(x.high-x.low,max(abs(x.high-prev),abs(x.low-prev)))
 }
 val atr=tr.average()
 val dm=data.takeLast(15).zipWithNext().map{(a,b)->
   val up=b.high-a.high; val down=a.low-b.low
   Pair(if(up>down&&up>0)up else 0.0,if(down>up&&down>0)down else 0.0)
 }
 val plus=dm.sumOf{it.first}; val minus=dm.sumOf{it.second}
 val adx=if(plus+minus==0.0)0.0 else abs(plus-minus)/(plus+minus)*100
 val recent=data.takeLast(80)
 val sup=recent.minOf{it.low}; val res=recent.maxOf{it.high}
 var score=0
 if(last>e9)score+=8 else score-=8
 if(e9>e21)score+=14 else score-=14
 if(last>e50)score+=12 else score-=12
 if(macdLine>0)score+=12 else score-=12
 if(r>55)score+=12 else if(r<45)score-=12
 if(last>mid)score+=8 else score-=8
 if(adx>=20){if(score>0)score+=8 else if(score<0)score-=8}
 val h1up=h1.size>=50 && (h1.last().close>(ema(h1.map{it.close},50)?:h1.last().close))
 val h4up=h4.size>=50 && (h4.last().close>(ema(h4.map{it.close},50)?:h4.last().close))
 if(h1.size>=50){if(h1up)score+=10 else score-=10}
 if(h4.size>=50){if(h4up)score+=10 else score-=10}
 score=score.coerceIn(-100,100)
 val alignedUp=(h1.size<50||h1up)&&(h4.size<50||h4up)
 val alignedDown=(h1.size<50||!h1up)&&(h4.size<50||!h4up)
 // Entry berdasarkan pullback ke garis SuperTrend M15, lalu konfirmasi candle M5 yang SUDAH close.
 val st15=superTrend(data.dropLast(1)) ?: return null
 val st15Now=st15
 val st1h=superTrend(h1.dropLast(1)) ?: return null
 val st4h=superTrend(h4.dropLast(1)) ?: return null
 val st5=superTrend(m5.dropLast(1)) ?: return null
 val m15Closed=data[data.size-2]
 val m5Closed=m5[m5.size-2]
 val m5Previous=m5[m5.size-3]
 val pullbackTolerance=st15.atr*0.25
 val pullbackBuy=m15Closed.low<=st15.line+pullbackTolerance && m15Closed.close>st15.line
 val pullbackSell=m15Closed.high>=st15.line-pullbackTolerance && m15Closed.close<st15.line
 val confirmBuy=m5Closed.close>m5Closed.open && m5Closed.close>m5Previous.high && m5Closed.close>st5.line
 val confirmSell=m5Closed.close<m5Closed.open && m5Closed.close<m5Previous.low && m5Closed.close<st5.line
 val allUp=st15Now.direction>0 && st1h.direction>0 && st4h.direction>0
 val allDown=st15Now.direction<0 && st1h.direction<0 && st4h.direction<0

 // Cascade: candle M5 berada di sisi arah garis ST M15,
 // candle M15 di sisi arah garis ST H1, dan candle H1 di sisi arah ST H4.
 // Semua pembacaan memakai candle yang sudah ditutup.
 val h1Closed=h1[h1.size-2]
 val cascadeM5Up=m5Closed.close>st15.line && st15.direction>0
 val cascadeM15Up=m15Closed.close>st1h.line && st1h.direction>0
 val cascadeH1Up=h1Closed.close>st4h.line && st4h.direction>0
 val cascadeM5Down=m5Closed.close<st15.line && st15.direction<0
 val cascadeM15Down=m15Closed.close<st1h.line && st1h.direction<0
 val cascadeH1Down=h1Closed.close<st4h.line && st4h.direction<0
 val cascadeBuy=allUp&&cascadeM5Up&&cascadeM15Up&&cascadeH1Up
 val cascadeSell=allDown&&cascadeM5Down&&cascadeM15Down&&cascadeH1Down

 // Filter noise M5: body minimal 30% dari range dan close dekat ujung candle.
 val m5Range=(m5Closed.high-m5Closed.low).coerceAtLeast(1e-10)
 val m5BodyRatio=abs(m5Closed.close-m5Closed.open)/m5Range
 val m5ClosePosition=(m5Closed.close-m5Closed.low)/m5Range
 val cleanBuy=m5BodyRatio>=0.30&&m5ClosePosition>=0.70
 val cleanSell=m5BodyRatio>=0.30&&m5ClosePosition<=0.30
 val cascadeStatus="M5→M15: "+(if(cascadeM5Up||cascadeM5Down)"OK" else "WAIT")+
   " • M15→H1: "+(if(cascadeM15Up||cascadeM15Down)"OK" else "WAIT")+
   " • H1→H4: "+(if(cascadeH1Up||cascadeH1Down)"OK" else "WAIT")
 val noiseStatus=if(m5BodyRatio<0.30)"NOISE: body candle M5 terlalu kecil"
   else if(!(cleanBuy||cleanSell))"NOISE: close candle M5 belum dekat ujung"
   else "FILTER M5: LOLOS"

 val sig=when{
   score>=58&&cascadeBuy&&pullbackBuy&&confirmBuy&&cleanBuy&&r<75->"BUY"
   score<=-58&&cascadeSell&&pullbackSell&&confirmSell&&cleanSell&&r>25->"SELL"
   else->"WAIT"
 }
 val reason=when(sig){
  "BUY"->"BUY: pullback menyentuh SuperTrend M15, lalu candle M5 bullish close di atas high candle sebelumnya; M15/H1/H4 searah."
  "SELL"->"SELL: pullback menyentuh SuperTrend M15, lalu candle M5 bearish close di bawah low candle sebelumnya; M15/H1/H4 searah."
  else->"WAIT: cari pullback ke garis SuperTrend M15; entry hanya setelah candle M5 close mengonfirmasi pantulan dan M15/H1/H4 searah."
 }
 return Analysis(score,if(sig=="WAIT")0 else (abs(score)*0.7+30).roundToInt().coerceIn(0,99),if(last>e50)"BULLISH" else "BEARISH",r,macdLine,adx,atr,sup,res,sig,reason,st5,st15Now,st1h,st4h,cascadeStatus,noiseStatus)
}

@Composable private fun SignalScreen(){
 var symbol by remember{mutableStateOf("cryBTCUSD")}
 var pairLabel by remember{mutableStateOf("BTCUSD")}
 var connection by remember{mutableStateOf("BELUM TERHUBUNG")}
 var quote by remember{mutableStateOf("--")}
 var info by remember{mutableStateOf("Tekan HUBUNGKAN DATA LIVE untuk mengambil candle Deriv.")}
 var frames by remember{mutableStateOf<Map<Int,List<Candle>>>(emptyMap())}
 
 var socket by remember{mutableStateOf<WebSocket?>(null)}
 val client= remember{OkHttpClient.Builder().readTimeout(0,TimeUnit.MILLISECONDS).build()}
 fun connect(){
  socket?.close(1000,"reconnect")
  socket=null
  frames=emptyMap()
  quote="--"
  connection="MENGHUBUNGKAN"
  info="Menghubungkan ke Deriv Public WebSocket..."
  // Mengikuti koneksi APK contoh: endpoint publik, tanpa app_id dan tanpa token.
  val endpoint="wss://api.derivws.com/trading/v1/options/ws/public"
  val req=Request.Builder()
   .url(endpoint)
   // APK contoh memuat dashboard pada origin lokal ini di WebView.
   .header("Origin","https://analisa.local")
   .build()
  socket=client.newWebSocket(req,object:WebSocketListener(){
   override fun onOpen(ws:WebSocket,response:Response){
    android.os.Handler(android.os.Looper.getMainLooper()).post {
     if(socket !== ws)return@post
     connection="TERHUBUNG"
     info="Terhubung ke Deriv. Meminta 300 candle untuk M5, M15, H1, dan H4..."
     // Req ID dipakai untuk memasangkan jawaban ke timeframe, sama seperti APK contoh.
     val requests=listOf(5 to 300,15 to 900,60 to 3600,240 to 14400)
     requests.forEach{(reqId,granularity)->
      ws.send(JSONObject()
       .put("ticks_history",symbol)
       .put("end","latest")
       .put("style","candles")
       .put("granularity",granularity)
       .put("count",300)
       .put("req_id",reqId)
       .toString())
     }
     ws.send(JSONObject()
      .put("ticks",symbol)
      .put("subscribe",1)
      .put("req_id",2)
      .toString())
    }
   }
   override fun onMessage(ws:WebSocket,text:String){
    android.os.Handler(android.os.Looper.getMainLooper()).post {
     if(socket !== ws)return@post
     try{
      val root=JSONObject(text)
      val err=root.optJSONObject("error")
      val errors=root.optJSONArray("errors")
      if(err!=null||errors!=null){
       val message=err?.optString("message")
        ?:errors?.optJSONObject(0)?.optString("message")
        ?: "Permintaan data Deriv ditolak."
       connection="ERROR DATA"
       info=message
       return@post
      }
      val arr=root.optJSONArray("candles")
      if(arr!=null){
       val echo=root.optJSONObject("echo_req")
       val reqId=root.optInt("req_id",echo?.optInt("req_id",-1)?:-1)
       val granularity=echo?.optInt("granularity",0)?:0
       val timeframe=when(reqId){
        5->5
        15->15
        60->60
        240->240
        else->when(granularity){
         300->5
         900->15
         3600->60
         14400->240
         else->0
        }
       }
       if(timeframe>0){
        val parsed=mutableListOf<Candle>()
        for(i in 0 until arr.length()){
         val x=arr.optJSONObject(i)?:continue
         val o=x.optDouble("open",Double.NaN)
         val h=x.optDouble("high",Double.NaN)
         val l=x.optDouble("low",Double.NaN)
         val c=x.optDouble("close",Double.NaN)
         if(o.isFinite()&&h.isFinite()&&l.isFinite()&&c.isFinite()){
          parsed.add(Candle(x.optLong("epoch"),o,h,l,c))
         }
        }
        if(parsed.isNotEmpty()){
         frames=frames.toMutableMap().also{it[timeframe]=parsed.sortedBy{c->c.epoch}}
         connection="LIVE DATA"
         info="Candle timeframe ${timeframe} menit diterima (${parsed.size} data)."
        }
       }
      }
      val tick=root.optJSONObject("tick")
      if(tick!=null){
       quote=tick.optString("quote","--")
       connection="LIVE DATA"
      }
     }catch(e:Exception){
      connection="ERROR DATA"
      info="Gagal membaca jawaban Deriv: "+(e.message?:"format data tidak dikenal")
     }
    }
   }
   override fun onFailure(ws:WebSocket,t:Throwable,response:Response?){
    android.os.Handler(android.os.Looper.getMainLooper()).post {
     if(socket !== ws)return@post
     socket=null
     connection="KONEKSI GAGAL"
     val detail=response?.let{"HTTP "+it.code}?: (t.message?:"koneksi terputus")
     info="Deriv Public WebSocket gagal: "+detail+". Periksa jaringan lalu tekan HUBUNGKAN DATA LIVE."
    }
   }
   override fun onClosed(ws:WebSocket,code:Int,reason:String){
    android.os.Handler(android.os.Looper.getMainLooper()).post {
     if(socket === ws){
      socket=null
      connection="TERPUTUS"
      info="Koneksi Deriv terputus. Tekan HUBUNGKAN DATA LIVE untuk menyambung kembali."
     }
    }
   }
  })
 }
 val m5=frames[5]?:emptyList(); val m15=frames[15]?:emptyList(); val h1=frames[60]?:emptyList();val h4=frames[240]?:emptyList()
 val a=analyze(m15,m5,h1,h4)
 val fmt:(Double)->String={String.format(Locale.US,"%.2f",it)}
 MaterialTheme(colorScheme=darkColorScheme(primary=Gold,background=Night,surface=Panel)){
  Column(Modifier.fillMaxSize().background(Night).verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
    Column{Text("AI BBMA PRO V2",color=Gold,fontSize=21.sp,fontWeight=FontWeight.Black);Text("SMART PULLBACK • MULTI-PAIR",color=Color.LightGray,fontSize=10.sp)}
    Text("V2.0",color=Gold,fontWeight=FontWeight.Bold)
   }
   Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(16.dp)){
    Column(Modifier.fillMaxWidth().padding(15.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(pairLabel,color=Color.White,fontWeight=FontWeight.Bold);Text(connection,color=if(connection=="LIVE DATA")Green else Gold,fontSize=10.sp)}
     Text(quote,color=Gold,fontSize=32.sp,fontWeight=FontWeight.Bold);Text(info,color=Color.LightGray,fontSize=11.sp)
     Button(onClick={connect()},modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Gold)){Text("HUBUNGKAN DATA LIVE",color=Color.Black,fontWeight=FontWeight.Bold)}
    }
   }
   Card(colors=CardDefaults.cardColors(containerColor=if(a?.signal=="BUY")Color(0xFF103728) else if(a?.signal=="SELL")Color(0xFF3A1822) else Panel),shape=RoundedCornerShape(18.dp)){
    Column(Modifier.fillMaxWidth().padding(16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
     Text("KEPUTUSAN AI • M5",color=Color.LightGray,fontSize=11.sp)
     Text(a?.signal?:"WAIT",color=if(a?.signal=="BUY")Green else if(a?.signal=="SELL")Red else Gold,fontSize=36.sp,fontWeight=FontWeight.Black)
     Text(if(a==null)"Menunggu minimal 60 candle M15." else if(a.signal=="WAIT")"Skor arah ${a.score} • Setup belum lengkap" else "Skor arah ${a.score} • Confidence ${a.confidence}%",color=Color.White,fontSize=12.sp)
     Text(a?.reason?:"Belum ada data yang cukup untuk keputusan.",color=Color.LightGray,fontSize=11.sp)
    }
   }
   Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
    listOf("BTCUSD" to "cryBTCUSD","XAUUSD" to "frxXAUUSD","USDJPY" to "frxUSDJPY","EURUSD" to "frxEURUSD","GBPUSD" to "frxGBPUSD").forEach{(label,code)->
     Button(onClick={if(symbol!=code){symbol=code;pairLabel=label;connect()}},modifier=Modifier.width(82.dp).height(42.dp),shape=RoundedCornerShape(40.dp),contentPadding=PaddingValues(horizontal=3.dp),colors=ButtonDefaults.buttonColors(containerColor=if(pairLabel==label)Gold else Panel)){
      Text(label,color=if(pairLabel==label)Color.Black else Color.White,fontSize=10.sp,fontWeight=FontWeight.Bold)
     }
    }
   }
   Text("CHART CANDLE + SUPER TREND",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
    MiniTfChart("M15",m15,Modifier.weight(1f))
    MiniTfChart("H1",h1,Modifier.weight(1f))
    MiniTfChart("H4",h4,Modifier.weight(1f))
   }
   Text("INDIKATOR UTAMA",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   listOf("RSI(14)" to (a?.let{String.format(Locale.US,"%.1f",it.rsi)}?:"--"),"MACD" to (a?.let{String.format(Locale.US,"%.2f",it.macd)}?:"--"),"ADX (estimasi)" to (a?.let{String.format(Locale.US,"%.1f",it.adx)}?:"--"),"ATR(14)" to (a?.let{fmt(it.atr)}?:"--"),"TREND EMA50" to (a?.trend?:"DATA KURANG")).forEach{(k,v)->Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(9.dp)).padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(k,color=Color.LightGray,fontSize=12.sp);Text(v,color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)}}
   Text("SUPERTREND CASCADE • M5 → M15 → H1 → H4",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   Column(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(10.dp)).padding(12.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
    Text(a?.cascadeStatus?:"Menunggu data candle tertutup.",color=Color.White,fontSize=11.sp,fontWeight=FontWeight.Bold)
    Text(a?.noiseStatus?:"FILTER NOISE: MENUNGGU",color=if(a?.noiseStatus?.contains("LOLOS")==true)Green else Gold,fontSize=11.sp)
    Text("Entry hanya setelah pullback M15 dan konfirmasi M5 close. Body M5 minimal 30% dan close di 30% ujung candle.",color=Color.LightGray,fontSize=10.sp)
   }
   Text("SUPER TREND PRO • ATR 10 • MULTIPLIER 3.0",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   listOf("M5 ENTRY" to a?.st5,"M15" to a?.st15,"H1" to a?.st1h,"H4" to a?.st4h).forEach{(tf,st)->Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(9.dp)).padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(tf,color=Gold,fontWeight=FontWeight.Bold);Text(if(st==null)"MENUNGGU DATA" else if(st.direction>0)"UPTREND / BUY" else "DOWNTREND / SELL",color=if(st?.direction==1)Green else if(st?.direction == -1)Red else Color.LightGray,fontWeight=FontWeight.Bold,fontSize=11.sp);Text(st?.let{fmt(it.line)}?:"--",color=Color.White,fontSize=11.sp)}}
   Text("SMART PULLBACK V2: M15 mencari sentuhan dan pantulan garis SuperTrend. M5 menunggu candle tertutup mengonfirmasi arah. M15, H1, H4 wajib searah; jika belum lengkap, AI tetap WAIT.",color=Color.LightGray,fontSize=10.sp)
   Text("MULTI TIMEFRAME EMA",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   listOf("M15" to m15,"H1" to h1,"H4" to h4).forEach{(label,list)->Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(9.dp)).padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(label,color=Gold,fontWeight=FontWeight.Bold);Text("${list.size} candle",color=Color.White);Text(if(list.size>=50){if(list.last().close>(ema(list.map{c->c.close},50)?:list.last().close))"BULLISH" else "BEARISH"}else"DATA KURANG",color=Color.LightGray,fontSize=11.sp)}}
   Text("SUPPORT • RESISTANCE • RISK PLAN (REFERENSI)",color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
   val entry=m15.lastOrNull()?.close
   listOf("Entry referensi" to (entry?.let{fmt(it)}?:"--"),"Support" to (a?.let{fmt(it.support)}?:"--"),"Resistance" to (a?.let{fmt(it.resistance)}?:"--"),"Stop Loss (1.5 ATR)" to (if(a!=null&&entry!=null&&a.signal!="WAIT")fmt(if(a.signal=="BUY")entry-1.5*a.atr else entry+1.5*a.atr) else "--"),"Take Profit (2R)" to (if(a!=null&&entry!=null&&a.signal!="WAIT")fmt(if(a.signal=="BUY")entry+3*a.atr else entry-3*a.atr) else "--")).forEach{(k,v)->Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(9.dp)).padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(k,color=Color.LightGray,fontSize=11.sp);Text(v,color=Color.White,fontWeight=FontWeight.Bold,fontSize=11.sp)}}
   Text("SuperTrend dihitung dari candle tertutup. Jika satu timeframe berbeda arah, keputusan menjadi WAIT. Catatan: sinyal berbasis aturan indikator, bukan jaminan profit. Feed candle Deriv tidak menyediakan volume candle pada data ini; volume tidak dipakai. Uji di akun demo sebelum trading riil.",color=Color.Gray,fontSize=10.sp)
  }
 }
}

@Composable private fun MiniTfChart(label:String,data:List<Candle>,modifier:Modifier=Modifier){
 Column(modifier.background(Color(0xFF101722),RoundedCornerShape(10.dp)).padding(4.dp),horizontalAlignment=Alignment.CenterHorizontally){
  Text(label,color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
  if(data.size>2) CandleChart(data.takeLast(35),Modifier.fillMaxWidth().height(135.dp),superTrend(data)) else Box(Modifier.fillMaxWidth().height(135.dp),contentAlignment=Alignment.Center){Text("WAIT",color=Gold,fontSize=10.sp)}
  val st=superTrend(data); Text(if(st==null)"WAIT" else if(st.direction>0)"ST ↑" else "ST ↓",color=if(st?.direction==1)Green else Red,fontSize=10.sp,fontWeight=FontWeight.Bold)
 }
}

@Composable private fun CandleChart(data:List<Candle>,modifier:Modifier=Modifier,st:SuperTrend?=null){
 Canvas(modifier.background(Color(0xFF101722),RoundedCornerShape(12.dp)).padding(8.dp)){
  if(data.isEmpty())return@Canvas
  val lo=data.minOf{it.low};val hi=data.maxOf{it.high};val span=(hi-lo).takeIf{it>0}?:1.0
  val step=size.width/data.size;val body=max(2f,step*.55f)
  data.forEachIndexed{i,c->
   val x=step*i+step/2
   fun y(v:Double)=size.height-(((v-lo)/span).toFloat()*size.height)
   val color=if(c.close>=c.open)Green else Red
   drawLine(color,Offset(x,y(c.high)),Offset(x,y(c.low)),1.5f)
   drawLine(color,Offset(x,y(c.open)),Offset(x,y(c.close)),body)
  }
  if(st!=null){
   val sy=size.height-(((st.line-lo)/span).toFloat()*size.height)
   drawLine(if(st.direction>0)Green else Red,Offset(0f,sy),Offset(size.width,sy),3f)
  }
 }
}

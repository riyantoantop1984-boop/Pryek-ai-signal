package com.iphone.soundbooster

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.net.Uri
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private var player: MediaPlayer? = null
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var status: TextView? = null
    private val pickCode = 91

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = 1; setPadding(28, 32, 28, 24); setBackgroundColor(0xFF101116.toInt()) }
        fun text(s: String, size: Float = 17f): TextView = TextView(this).apply { text=s; textSize=size; setTextColor(0xFFF4F4F4.toInt()); setPadding(0,12,0,12) }
        layout.addView(text("iPHONE SOUND BOOSTER PRO", 23f))
        layout.addView(text("Suara lebih penuh • Bass • Treble • Stereo"))
        status = text("Pilih lagu untuk mulai")
        layout.addView(status)
        val choose = Button(this).apply { text="PILIH FILE MUSIK"; setOnClickListener { val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="audio/*"; addCategory(Intent.CATEGORY_OPENABLE) }; startActivityForResult(i,pickCode) } }
        layout.addView(choose)
        val play = Button(this).apply { text="PUTAR / JEDA"; setOnClickListener { player?.let { if(it.isPlaying) it.pause() else it.start() } } }
        layout.addView(play)
        layout.addView(text("BASS BOOST"))
        val bassBar = SeekBar(this).apply { max=100; progress=35; setOnSeekBarChangeListener(listener { v -> bass?.let { it.setStrength((v*1000).toShort()) } }) }
        layout.addView(bassBar)
        layout.addView(text("RUANG STEREO"))
        val wideBar = SeekBar(this).apply { max=100; progress=25; setOnSeekBarChangeListener(listener { v -> virtualizer?.let { it.setStrength((v*1000).toShort()) } }) }
        layout.addView(wideBar)
        layout.addView(text("EQUALIZER PRESET"))
        val presets = Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Normal","Bass kuat","Vokal jernih","Treble terang")); onItemSelectedListener=object: android.widget.AdapterView.OnItemSelectedListener { override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}; override fun onItemSelected(p: android.widget.AdapterView<*>?,v: android.view.View?,pos:Int,id:Long) { applyPreset(pos) } } }
        layout.addView(presets)
        layout.addView(text("Catatan: efek hanya untuk musik yang diputar di aplikasi ini. Atur volume secara aman.", 13f))
        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun listener(change:(Int)->Unit)=object: SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(s:SeekBar?,v:Int,u:Boolean){ change(v) }; override fun onStartTrackingTouch(s:SeekBar?){}; override fun onStopTrackingTouch(s:SeekBar?){} }

    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) { super.onActivityResult(requestCode,resultCode,data); if(requestCode==pickCode && resultCode==RESULT_OK) data?.data?.let { startTrack(it) } }

    private fun startTrack(uri:Uri) {
        try {
            player?.release(); releaseFx()
            player=MediaPlayer().apply { setDataSource(this@MainActivity,uri); setOnPreparedListener { mp -> attachFx(mp.audioSessionId); mp.start(); status?.text="Sedang memutar musik" }; setOnErrorListener { _,_,_-> status?.text="File tidak dapat diputar"; true }; prepareAsync() }
            status?.text="Memuat musik..."
        } catch(e:Exception) { status?.text="Gagal membuka file musik" }
    }
    private fun attachFx(session:Int) { try { eq=Equalizer(0,session).apply { enabled=true }; bass=BassBoost(0,session).apply { enabled=true; setStrength(350.toShort()) }; virtualizer=Virtualizer(0,session).apply { enabled=true; setStrength(250.toShort()) } } catch(_:Exception) { status?.text="Efek audio tidak didukung perangkat" } }
    private fun applyPreset(p:Int) { val e=eq ?: return; try { val bands=e.numberOfBands.toInt(); for(i in 0 until bands) { val range=e.getBandLevelRange(); val level=when(p) { 1 -> if(i<bands/2) 500 else 0; 2 -> if(i in (bands/3)..(2*bands/3)) 350 else 0; 3 -> if(i>bands/2) 350 else 0; else -> 0 }; val safe=level.coerceIn(range[0].toInt(),range[1].toInt()); e.setBandLevel(i.toShort(),safe.toShort()) } } catch(_:Exception){} }
    private fun releaseFx() { try { eq?.release(); bass?.release(); virtualizer?.release() } catch(_:Exception){}; eq=null; bass=null; virtualizer=null }
    override fun onDestroy() { player?.release(); player=null; releaseFx(); super.onDestroy() }
}

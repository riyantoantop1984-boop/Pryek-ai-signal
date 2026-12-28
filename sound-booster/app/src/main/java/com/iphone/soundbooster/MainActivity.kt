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
    private lateinit var status: TextView
    private val pickCode = 91
    private var globalAvailable = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = 1
            setPadding(28, 28, 28, 24)
            setBackgroundColor(0xFF101116.toInt())
        }
        fun text(s: String, size: Float = 17f) = TextView(this).apply {
            text = s; textSize = size; setTextColor(0xFFF4F4F4.toInt())
            setPadding(0, 10, 0, 10)
        }
        layout.addView(text("iPHONE SOUND BOOSTER PRO", 23f))
        layout.addView(text("Bass berisi • vokal jelas • treble terang", 14f))
        status = text("Memeriksa dukungan efek audio HP...")
        layout.addView(status)
        layout.addView(text("MODE SUARA"))
        val presets = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Seimbang seperti iPhone", "Bass kuat", "Vokal jernih", "Treble terang"))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) { applyPreset(position) }
            }
        }
        layout.addView(presets)
        layout.addView(text("KEKUATAN BASS"))
        layout.addView(SeekBar(this).apply {
            max = 100; progress = 38
            setOnSeekBarChangeListener(listener { setBass(it) })
        })
        layout.addView(text("LEBAR SUARA STEREO"))
        layout.addView(SeekBar(this).apply {
            max = 100; progress = 25
            setOnSeekBarChangeListener(listener { setWide(it) })
        })
        layout.addView(text("PEMUTAR MUSIK (opsional)"))
        layout.addView(Button(this).apply {
            text = "PILIH FILE MUSIK"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "audio/*"; addCategory(Intent.CATEGORY_OPENABLE) }
                startActivityForResult(intent, pickCode)
            }
        })
        layout.addView(Button(this).apply {
            text = "PUTAR / JEDA"
            setOnClickListener { player?.let { if (it.isPlaying) it.pause() else it.start() } }
        })
        layout.addView(text("Aplikasi mencoba efek keluaran Android (session 0) untuk aplikasi lain. Hasilnya bergantung firmware Samsung. Uji dengan YouTube/TikTok. Jika tidak berubah, sistem HP tidak menyediakan efek global untuk aplikasi biasa. Jaga volume tetap aman.", 13f))
        setContentView(ScrollView(this).apply { addView(layout) })
        initGlobalEffects()
    }

    private fun listener(change: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, value: Int, fromUser: Boolean) { change(value) }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }

    // Session 0 requests an output-mix effect; routing depends on device firmware.
    private fun initGlobalEffects() {
        try {
            eq = Equalizer(0, 0).apply { enabled = true }
            bass = BassBoost(0, 0).apply { enabled = true; setStrength(380.toShort()) }
            virtualizer = Virtualizer(0, 0).apply { enabled = true; setStrength(220.toShort()) }
            globalAvailable = true
            status.text = "Efek output berhasil dibuat. Sekarang uji apakah YouTube/TikTok ikut berubah."
            applyPreset(0)
        } catch (e: Exception) {
            releaseFx()
            globalAvailable = false
            status.text = "Efek audio global ditolak oleh sistem HP."
        }
    }

    private fun setBass(value: Int) { try { bass?.setStrength((value * 10).toShort()) } catch (_: Exception) {} }
    private fun setWide(value: Int) { try { virtualizer?.setStrength((value * 10).toShort()) } catch (_: Exception) {} }

    private fun applyPreset(preset: Int) {
        val effect = eq ?: return
        try {
            val bands = effect.numberOfBands.toInt()
            val range = effect.bandLevelRange
            for (i in 0 until bands) {
                val raw = when (preset) {
                    1 -> if (i < bands / 2) 450 else 0
                    2 -> if (i in (bands / 3)..(2 * bands / 3)) 300 else 0
                    3 -> if (i > bands / 2) 300 else 0
                    else -> if (i == 0 || i == bands - 1) 100 else 0
                }
                effect.setBandLevel(i.toShort(), raw.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            }
        } catch (_: Exception) {}
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickCode && resultCode == RESULT_OK) data?.data?.let { startTrack(it) }
    }

    private fun startTrack(uri: Uri) {
        try {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnPreparedListener { it.start() }
                setOnErrorListener { _, _, _ -> status.text = "File musik tidak dapat diputar"; true }
                prepareAsync()
            }
            status.text = "Memuat musik..."
        } catch (_: Exception) { status.text = "Gagal membuka file musik." }
    }

    private fun releaseFx() {
        try { eq?.release() } catch (_: Exception) {}
        try { bass?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        eq = null; bass = null; virtualizer = null
    }

    override fun onDestroy() {
        player?.release(); player = null
        releaseFx()
        super.onDestroy()
    }
}
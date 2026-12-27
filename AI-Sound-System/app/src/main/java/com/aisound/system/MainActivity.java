package com.aisound.system;

import android.app.Activity;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    private Equalizer eq;
    private BassBoost bass;
    private TextView status, info;
    private short[] range;
    private short count;
    private boolean active = false;

    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private TextView txt(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(Color.WHITE); return t;
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(1); root.setPadding(dp(18),dp(24),dp(18),dp(24));
        root.setBackgroundColor(Color.rgb(16,21,34));

        TextView title = txt("AI SOUND SYSTEM",24); title.setGravity(Gravity.CENTER); root.addView(title);
        TextView sub = txt("Equalizer Android • J7 Pro compatible build",13); sub.setGravity(Gravity.CENTER); root.addView(sub);
        status = txt("Memeriksa dukungan audio…",14); status.setPadding(0,dp(18),0,dp(12)); root.addView(status);

        Button on = new Button(this); on.setText("AKTIFKAN EQUALIZER"); root.addView(on);
        on.setOnClickListener(v -> enable());
        Button off = new Button(this); off.setText("MATIKAN EFEK"); root.addView(off);
        off.setOnClickListener(v -> disable());

        TextView modes = txt("PILIH MODE SUARA",18); modes.setPadding(0,dp(18),0,dp(5)); root.addView(modes);
        addMode(root,"BALANCED",0); addMode(root,"BASS",1); addMode(root,"VOCAL",2); addMode(root,"FILM",3);
        info = txt("Status band equalizer akan tampil di sini.",13); info.setPadding(0,dp(16),0,dp(8)); root.addView(info);
        TextView note = txt("PENTING: Android dapat membatasi efek global pada audio YouTube/aplikasi lain. Jika perangkat menolak output global, aplikasi tidak dapat memaksanya tanpa dukungan sistem. Gunakan volume sedang untuk mencegah distorsi.",12);
        note.setTextColor(Color.LTGRAY); note.setPadding(0,dp(20),0,0); root.addView(note);
        ScrollView scroll = new ScrollView(this); scroll.addView(root); setContentView(scroll);
        connect();
    }

    private void addMode(LinearLayout root, String name, int mode) {
        Button b = new Button(this); b.setText(name); root.addView(b);
        b.setOnClickListener(v -> preset(mode));
    }

    // Audio session 0 requests a global output mix. Android vendors may reject or ignore it.
    private void connect() {
        try {
            eq = new Equalizer(0, 0);
            range = eq.getBandLevelRange();
            count = eq.getNumberOfBands();
            info.setText("Equalizer ditemukan: " + count + " band. Rentang " + range[0] + " sampai " + range[1] + " millibel.");
            status.setText("Efek audio tersedia. Tekan AKTIFKAN lalu uji dengan musik.");
        } catch (Exception e) {
            eq = null;
            status.setText("Efek global tidak tersedia pada ROM ini: " + e.getClass().getSimpleName());
        }
    }

    private void enable() {
        try {
            if (eq == null) connect();
            if (eq == null) return;
            eq.setEnabled(true);
            try {
                if (bass == null) bass = new BassBoost(0, 0);
                bass.setStrength((short)250);
                bass.setEnabled(true);
            } catch (Exception ignored) {}
            active = true;
            status.setText("Efek diaktifkan. Coba putar musik atau YouTube untuk menguji apakah output berubah.");
        } catch (Exception e) {
            status.setText("Tidak dapat mengaktifkan efek: " + e.getClass().getSimpleName());
        }
    }

    private void disable() {
        try { if (eq != null) eq.setEnabled(false); } catch (Exception ignored) {}
        try { if (bass != null) bass.setEnabled(false); } catch (Exception ignored) {}
        active = false; status.setText("Efek dimatikan.");
    }

    private void preset(int mode) {
        if (!active || eq == null) { status.setText("Aktifkan equalizer dahulu."); return; }
        try {
            for (short b=0; b<count; b++) {
                int hz = eq.getCenterFreq(b) / 1000;
                float db;
                if (mode == 0) db = 0f;
                else if (mode == 1) db = hz < 150 ? 2f : hz < 500 ? 1f : hz > 5000 ? .5f : 0f;
                else if (mode == 2) db = hz >= 700 && hz <= 5000 ? 1.8f : hz < 250 ? -.8f : 0f;
                else db = hz < 180 ? 1.2f : hz >= 2000 && hz <= 8000 ? 1f : 0f;
                int mb = Math.max(range[0], Math.min(range[1], Math.round(db * 100f)));
                eq.setBandLevel(b, (short)mb);
            }
            if (bass != null) bass.setStrength((short)(mode == 1 ? 450 : 200));
            String[] names = {"Balanced aktif","Bass aktif","Vocal aktif","Film aktif"};
            status.setText(names[mode] + ". Dengarkan dengan volume sedang.");
        } catch (Exception e) {
            status.setText("Preset gagal: " + e.getClass().getSimpleName());
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        try { if (eq != null) eq.release(); } catch(Exception ignored) {}
        try { if (bass != null) bass.release(); } catch(Exception ignored) {}
    }
}

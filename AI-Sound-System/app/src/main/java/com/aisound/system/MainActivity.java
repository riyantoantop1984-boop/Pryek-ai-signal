package com.aisound.system;

import android.app.Activity;
import android.media.audiofx.Equalizer;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    private Equalizer eq;
    private TextView status, info;
    private short[] range;
    private short count;
    private boolean active=false;
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView txt(String s,int z){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(Color.WHITE);return t;}

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(24),dp(18),dp(24));root.setBackgroundColor(Color.rgb(16,21,34));
        TextView title=txt("AI SOUND SYSTEM",24);title.setGravity(Gravity.CENTER);root.addView(title);
        TextView sub=txt("CLEAR & BALANCED • ANDROID 9+",13);sub.setGravity(Gravity.CENTER);root.addView(sub);
        status=txt("Memeriksa dukungan audio…",14);status.setPadding(0,dp(18),0,dp(12));root.addView(status);
        Button on=new Button(this);on.setText("AKTIFKAN EQUALIZER");root.addView(on);on.setOnClickListener(v->enable());
        Button off=new Button(this);off.setText("MATIKAN EFEK");root.addView(off);off.setOnClickListener(v->disable());
        TextView h=txt("KARAKTER SUARA",18);h.setPadding(0,dp(18),0,dp(5));root.addView(h);
        mode(root,"BALANCED",0);mode(root,"BASS LEMBUT",1);mode(root,"VOCAL CLEAR",2);mode(root,"FILM",3);mode(root,"IPHONE-STYLE CLEAR",4);
        info=txt("Status equalizer tampil di sini.",13);info.setPadding(0,dp(16),0,dp(8));root.addView(info);
        TextView note=txt("Preset iPhone-Style menjaga bass rendah agar speaker kecil tidak dipaksa, sedikit memperjelas area vokal, dan menghindari treble tajam. Ini bukan salinan speaker iPhone. Efek untuk YouTube/aplikasi lain hanya berlaku jika firmware Samsung mendukung output-mix effect (audio session 0).",12);note.setTextColor(Color.LTGRAY);note.setPadding(0,dp(20),0,0);root.addView(note);
        ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);connect();
    }
    private void mode(LinearLayout root,String name,int m){Button b=new Button(this);b.setText(name);root.addView(b);b.setOnClickListener(v->preset(m));}
    private void connect(){
        try{if(eq!=null)eq.release();eq=new Equalizer(0,0);range=eq.getBandLevelRange();count=eq.getNumberOfBands();info.setText("Equalizer ditemukan: "+count+" band; rentang "+range[0]+"…"+range[1]+" millibel.");status.setText("Output effect tersedia. Tekan AKTIFKAN lalu uji.");}
        catch(Exception e){eq=null;status.setText("Output global tidak didukung/diizinkan: "+e.getClass().getSimpleName());}
    }
    private void enable(){try{if(eq==null)connect();if(eq==null)return;eq.setEnabled(true);active=true;status.setText("Efek aktif. Pilih IPHONE-STYLE CLEAR.");}catch(Exception e){status.setText("Gagal aktifkan: "+e.getClass().getSimpleName());}}
    private void disable(){try{if(eq!=null)eq.setEnabled(false);}catch(Exception ignored){}active=false;status.setText("Efek dimatikan.");}
    private void preset(int mode){
        if(!active||eq==null){status.setText("Aktifkan equalizer dahulu.");return;}
        try{
            for(short b=0;b<count;b++){
                int hz=eq.getCenterFreq(b)/1000;float db;
                if(mode==0)db=0f;
                else if(mode==1)db=hz<90?-.5f:hz<180?1f:hz<350?.5f:hz>6500?.2f:0f;
                else if(mode==2)db=hz>=1000&&hz<=3500?1.2f:hz<180?-.6f:0f;
                else if(mode==3)db=hz<100?-.3f:hz>=1800&&hz<=5000?.8f:0f;
                else if(hz<90)db=-.8f;else if(hz<180)db=.3f;else if(hz>=1000&&hz<=3200)db=1.2f;else if(hz>=3200&&hz<=6000)db=.4f;else if(hz>8000)db=.1f;else db=0f;
                int mb=Math.max(range[0],Math.min(range[1],Math.round(db*100f)));eq.setBandLevel(b,(short)mb);
            }
            String[] names={"Balanced aktif","Bass lembut aktif","Vocal Clear aktif","Film aktif","iPhone-Style Clear aktif"};
            status.setText(names[mode]+". Uji pada volume sedang; turunkan volume jika terdengar pecah.");
        }catch(Exception e){status.setText("Preset gagal: "+e.getClass().getSimpleName());}
    }
    @Override protected void onDestroy(){super.onDestroy();try{if(eq!=null)eq.release();}catch(Exception ignored){}}
}
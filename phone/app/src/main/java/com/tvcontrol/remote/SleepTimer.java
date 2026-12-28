package com.tvcontrol.remote;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import java.io.*;
import javax.net.ssl.SSLSocket;

/** A one-shot sleep request. Never toggle power or send a stale request after the phone returns to Wi-Fi. */
public final class SleepTimer extends BroadcastReceiver {
    private static PendingIntent sender(Context c){
        return PendingIntent.getBroadcast(c,223,new Intent(c,SleepTimer.class),
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    static long time(Context c){return c.getSharedPreferences("native_google_tv",0).getLong("timer",0);}
    static void schedule(Context c,int minutes){
        SharedPreferences p=c.getSharedPreferences("native_google_tv",0);
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent action=sender(c);
        alarms.cancel(action);p.edit().remove("timer").apply();
        if(minutes>0 && minutes<=120 && p.contains("alias")){
            long when=System.currentTimeMillis()+60000L*minutes;
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,when,action);
            p.edit().putLong("timer",when).apply();
        }
    }
    @Override public void onReceive(Context c,Intent intent){
        SharedPreferences p=c.getSharedPreferences("native_google_tv",0);
        long age=System.currentTimeMillis()-time(c);
        if(age<0 || age>300000)return;
        p.edit().remove("timer").apply();
        String alias=p.getString("alias","");
        if(alias.isEmpty())return;
        if(TvRemote.sleepIfConnected())return;
        PendingResult pending=goAsync();
        new Thread(()->{
            long end=SystemClock.elapsedRealtime()+7500;
            try{
                Identity client=new Identity(alias,p.getString("pin",""),false);
                try(SSLSocket s=HomeRoute.open(p,client,p.getString("host",""),6466,2300,p.getBoolean("viaHome",false))){
                    InputStream in=new BufferedInputStream(s.getInputStream());
                    int mask=35;
                    while(SystemClock.elapsedRealtime()<end){
                        s.setSoTimeout((int)Math.max(1,end-SystemClock.elapsedRealtime()));
                        Wire packet=Wire.read(in);
                        if(packet.has(1)){
                            mask&=packet.child(1).num(1);
                            TvRemote.configure(s,mask);
                        }
                        if(packet.has(2))new Wire().put(2,new Wire().put(1,mask)).send(s.getOutputStream());
                        if(packet.has(8))new Wire().put(9,new Wire().put(1,packet.child(8).num(1))).send(s.getOutputStream());
                        if(packet.has(40)){
                            if(packet.child(40).num(1)==1 && alias.equals(p.getString("alias","")))
                                new Wire().put(10,new Wire().put(1,223).put(2,3)).send(s.getOutputStream());
                            break;
                        }
                    }
                }
            }catch(Exception e){android.util.Log.i("BraviaTimer","TV unavailable at sleep time");}
            finally{pending.finish();}
        },"TV sleep").start();
    }
}

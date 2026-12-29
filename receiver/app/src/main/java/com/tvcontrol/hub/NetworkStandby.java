package com.tvcontrol.hub;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.PowerManager;
import android.util.Log;

/** Opt-in network availability for an approved phone while the TV display is off. */
final class NetworkStandby implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String OWNER="networkStandbyOwner";
    private static final String DEEP="deepStandbyOwner";
    private static final long LEASE_MS=15*60_000L;
    private final Context app;
    private final SharedPreferences prefs;
    private final PowerManager power;
    private final Handler handler;
    private final Runnable renew=this::refresh;
    private final Runnable cancelArm=()->{synchronized(this){armed=false;}};
    private boolean armed;
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;
    private boolean closed;

    NetworkStandby(Context context,Handler main){
        app=context.getApplicationContext();
        prefs=HubPrefs.prefs(app);
        power=app.getSystemService(PowerManager.class);
        handler=main;
        prefs.registerOnSharedPreferenceChangeListener(this);
        refresh();
    }
    boolean enabled(){
        return Approval.valid(app,prefs.getString(OWNER,""));
    }
    boolean restricted(){
        if(android.os.Build.VERSION.SDK_INT>=34)return !power.isExemptFromLowPowerStandby();
        return android.os.Build.VERSION.SDK_INT>=33&&power.isLowPowerStandbyEnabled();
    }
    synchronized boolean armDeepSleep(String owner){
        if(closed||!power.isInteractive()||!Approval.valid(app,owner))return false;
        handler.removeCallbacks(cancelArm);
        armed=true;
        // A failed or delayed sleep command must not affect an unrelated future standby.
        handler.postDelayed(cancelArm,15000);
        return true;
    }
    synchronized void screenChanged(boolean on){
        handler.removeCallbacks(cancelArm);
        if(!on&&armed)prefs.edit().putString(DEEP,Approval.saved(app)).apply();
        armed=false;
        refresh();
    }
    synchronized boolean set(String owner,boolean enable){
        if(closed||!Approval.valid(app,owner))return false;
        SharedPreferences.Editor change=prefs.edit();
        if(enable)change.putString(OWNER,owner);else change.remove(OWNER);
        boolean saved=change.commit();
        refresh();
        return saved&&enabled()==enable;
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences ignored,String key){
        if("owner3".equals(key)||OWNER.equals(key)||key==null)refresh();
    }
    synchronized void refresh(){
        handler.removeCallbacks(renew);
        boolean awake=power.isInteractive();
        if(awake&&prefs.contains(DEEP))prefs.edit().remove(DEEP).apply();
        if(closed||!enabled()||awake||Approval.valid(app,prefs.getString(DEEP,""))){release();return;}
        try{
            if(cpu==null){
                cpu=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"BRAVIA:NetworkStandby");
                cpu.setReferenceCounted(false);
            }
            cpu.acquire(LEASE_MS);
            ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
                if(wifi==null){
                    WifiManager manager=app.getSystemService(WifiManager.class);
                    wifi=manager.createWifiLock(WifiManager.WIFI_MODE_FULL,"BRAVIA:NetworkStandby");
                    wifi.setReferenceCounted(false);
                }
                if(!wifi.isHeld())wifi.acquire();
            }else if(wifi!=null&&wifi.isHeld())wifi.release();
            handler.postDelayed(renew,LEASE_MS*2/3);
        }catch(RuntimeException e){
            Log.w("BraviaLink","Standby network unavailable: "+e.getClass().getSimpleName());
            handler.postDelayed(renew,60_000L);
        }
    }
    private void release(){
        try{if(wifi!=null&&wifi.isHeld())wifi.release();}
        finally{if(cpu!=null&&cpu.isHeld())cpu.release();}
    }
    synchronized void close(){
        closed=true;
        handler.removeCallbacks(cancelArm);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        handler.removeCallbacks(renew);
        release();
    }
}

package com.tvcontrol.remote;

import android.content.*;
import android.app.*;
import android.app.job.*;
import android.content.pm.PackageManager;
import android.os.Build;

public class WatchJob extends JobService {
    static void schedule(Context c,boolean enabled){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(!enabled){js.cancel(8765);return;}
        if(js.schedule(new JobInfo.Builder(8765,new ComponentName(c,WatchJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(900000L).setPersisted(true).build())!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException();
    }
    @Override public boolean onStartJob(JobParameters p){
        if(getSharedPreferences("native_google_tv",0).getBoolean("disconnected",false))return false;
        new Thread(()->{
            try(Link.Channel c=new Link.Channel(getSharedPreferences("native_google_tv",0),true)){
                events(this,c.json(new org.json.JSONObject().put("op","state"),null));
            }
            catch(Exception ignored){}
            finally{jobFinished(p,false);}
        }).start();return true;
    }
    @Override public boolean onStopJob(JobParameters p){return false;}
    static synchronized void events(Context c,org.json.JSONObject state){
        if(!state.optBoolean("connected"))return;
        SharedPreferences p=c.getSharedPreferences("remote",0);
        for(String key:new String[]{"wake","locked","timer","limit"}){
            long event=state.optLong(key),seen=p.getLong("last_"+key,-1);
            if(seen>=0&&event>seen&&System.currentTimeMillis()-event<86400000L)notice(c,p,key);
            if(event!=seen)p.edit().putLong("last_"+key,event).apply();
        }
    }
    static void test(Context c){
        notice(c,c.getSharedPreferences("remote",0),"test");
    }
    static void notice(Context c,SharedPreferences prefs,String key){
        if(!prefs.getBoolean(key,"test".equals(key)) || (Build.VERSION.SDK_INT>=33 && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED))return;
        String text;
        switch(key){
            case "test":text="BRAVIA Remote notifications are enabled";break;
            case "timer":text="Sleep timer finished";break;
            case "locked":text="A locked app was opened";break;
            case "limit":text="Daily TV limit reached";break;
            default:text="TV is reachable and awake";
        }
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("tv","BRAVIA activity",NotificationManager.IMPORTANCE_DEFAULT));
        nm.notify(key.hashCode(),new Notification.Builder(c,"tv").setContentTitle("BRAVIA Remote")
            .setContentText(text).setSmallIcon(android.R.drawable.ic_menu_view).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE)).build());
    }
}


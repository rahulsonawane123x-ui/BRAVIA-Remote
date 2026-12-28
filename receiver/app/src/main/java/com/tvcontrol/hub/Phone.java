package com.tvcontrol.hub;

import android.content.*;
import android.content.pm.*;
import android.media.AudioManager;
import android.os.*;
import java.net.InetAddress;
import java.util.*;
import org.json.*;

final class Phone {
    static synchronized JSONObject state(Context c,String key) throws Exception {
        JSONObject o=new JSONObject().put("preview",Preview.status(key)).put("audio",Preview.audioReady(key));
        o.put("guard",CursorGuardService.running!=null).put("overlay",android.provider.Settings.canDrawOverlays(c));
        SonyControl.refresh(c);
        o.put("sony",SonyControl.status()).put("channelKeys",SonyControl.supportsKeys());
        o.put("panel",SonyControl.supportsPanel()).put("pictureOff",SonyControl.off());
        o.put("blank",Preview.blank(key)).put("reviewing",Approval.waiting());
        o.put("awake",c.getSystemService(PowerManager.class).isInteractive());
        AudioManager am=c.getSystemService(AudioManager.class);
        o.put("volume",Math.round(100f*am.getStreamVolume(3)/Math.max(1,am.getStreamMaxVolume(3))));
        o.put("muted",am.isStreamMute(3));
        for(String k:new String[]{"locked","limit","timer","wake"}) o.put(k,HubPrefs.prefs(c).getLong("event_"+k,0));
        Playback.describe(c,o);
        if(apps==null || SystemClock.elapsedRealtime()>refresh) {
            JSONArray list=new JSONArray();
            PackageManager pm=c.getPackageManager();
            Set<String> seen=new HashSet<>();
            for(String category:new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER,Intent.CATEGORY_LAUNCHER}){
                List<ResolveInfo> all=pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category),0);
                all.sort(new ResolveInfo.DisplayNameComparator(pm));
                for(ResolveInfo r:all){
                    String id=r.activityInfo.packageName;
                    if(!id.equals(c.getPackageName()) && seen.add(id)) list.put(new JSONObject().put("pkg",id).put("name",r.loadLabel(pm).toString()));
                }
            }
            apps=list; refresh=SystemClock.elapsedRealtime()+60000;
        }
        return o.put("apps",apps);
    }
    private static JSONArray apps;
    private static long refresh;
    static void event(Context c,String k){ HubPrefs.prefs(c).edit().putLong("event_"+k,System.currentTimeMillis()).apply(); }
    static void limit(Context c){
        Calendar a=Calendar.getInstance(), b=Calendar.getInstance();
        b.setTimeInMillis(HubPrefs.prefs(c).getLong("event_limit",0));
        if(a.get(Calendar.YEAR)!=b.get(Calendar.YEAR)||a.get(Calendar.DAY_OF_YEAR)!=b.get(Calendar.DAY_OF_YEAR)) event(c,"limit");
    }
}

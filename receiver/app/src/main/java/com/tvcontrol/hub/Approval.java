package com.tvcontrol.hub;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.WindowManager;
import java.util.Locale;

/** No launcher entry or controls. This prompt appears only for a new phone. */
public final class Approval extends Activity {
    private static volatile String pending="";
    private static long expires, lastRequest;
    static String saved(Context c){return HubPrefs.prefs(c).getString("owner3","");}
    static boolean valid(Context c,String id){return !id.isEmpty() && saved(c).equals(id);}
    static boolean waiting(){return !pending.isEmpty() && SystemClock.elapsedRealtime()<expires;}
    static synchronized boolean request(Context c,String id,String name){
        long now=SystemClock.elapsedRealtime();
        if(waiting())return id.equals(pending);
        if(lastRequest>0 && now-lastRequest<15000)return false;
        lastRequest=now;pending=id;expires=now+85000;
        try{
            c.startActivity(new Intent(c,Approval.class).putExtra("name",name).putExtra("client",id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
            return true;
        }catch(Exception ex){pending="";return false;}
    }
    private final Handler handler=new Handler(Looper.getMainLooper());
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        String id=getIntent().getStringExtra("client");
        if(!waiting()||!pending.equals(id)){finish();return;}
        String name=getIntent().getStringExtra("name");
        boolean initial=saved(this).isEmpty()&&!HubPrefs.prefs(this).getBoolean("accessOffered",false);
        String note=saved(this).isEmpty()?"":" This replaces the previously linked phone.";
        if(initial)note+="\n\nAndroid may ask about TV photos, preview audio and notifications. You can skip these prompts.";
        AlertDialog box=new AlertDialog.Builder(this).setTitle("Allow "+name+" to connect?")
            .setMessage("Match "+id.substring(0,6)+" on your phone. BRAVIA Remote can manage apps, screen time, wallpapers and family settings."+note+" Change access later in phone Settings → Permissions. Screen sharing needs approval each time.")
            .setNegativeButton("Cancel",(d,w)->finish())
            .setPositiveButton("Allow",(d,w)->{
                if(waiting() && pending.equals(id)){
                    Preview.cancel(this);
                    HubPrefs.prefs(this).edit().putString("owner3",id).putBoolean("accessOffered",true).apply();
                    if(initial)try{startActivity(AccessSetup.request(this,"initial"));}catch(RuntimeException ignored){}
                }
                finish();
            }).setOnCancelListener(d->finish()).create();
        box.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        box.show();box.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
        handler.postDelayed(this::finish,Math.max(500,expires-SystemClock.elapsedRealtime()));
    }
    @Override public void onDestroy(){
        handler.removeCallbacksAndMessages(null);
        if(!isChangingConfigurations() && pending.equals(getIntent().getStringExtra("client")))pending="";
        super.onDestroy();
    }
}
